package id.dosa.app.backup

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

class BackupCrypto(
    private val secureRandom: SecureRandom = SecureRandom(),
    private val iterations: Int = DEFAULT_ITERATIONS,
) {
    init {
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) {
            "Jumlah iterasi PBKDF2 harus berada pada rentang $MIN_ITERATIONS..$MAX_ITERATIONS"
        }
    }

    fun validateExportPassword(password: CharArray) {
        if (password.size < MIN_PASSWORD_LENGTH || password.all { it.isWhitespace() }) {
            throw BackupException(
                code = BackupErrorCode.WEAK_PASSWORD,
                message = "Password backup minimal $MIN_PASSWORD_LENGTH karakter dan tidak boleh hanya spasi.",
            )
        }
    }

    fun encrypt(plaintext: ByteArray, password: CharArray): ByteArray {
        val salt = ByteArray(SALT_LENGTH)
        val iv = ByteArray(IV_LENGTH)
        var derivedKeyBytes: ByteArray? = null
        try {
            validateExportPassword(password)
            secureRandom.nextBytes(salt)
            secureRandom.nextBytes(iv)

            val headerBytes = buildHeader(
                formatVersion = FORMAT_VERSION,
                iterationCount = iterations,
                salt = salt,
                iv = iv,
            )

            derivedKeyBytes = deriveKey(password, salt, iterations)
            val secretKey = SecretKeySpec(derivedKeyBytes, KEY_ALGORITHM)
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(headerBytes)
            val ciphertextAndTag = cipher.doFinal(plaintext)

            return ByteArray(headerBytes.size + ciphertextAndTag.size).apply {
                System.arraycopy(headerBytes, 0, this, 0, headerBytes.size)
                System.arraycopy(ciphertextAndTag, 0, this, headerBytes.size, ciphertextAndTag.size)
            }
        } catch (e: BackupException) {
            throw e
        } catch (e: GeneralSecurityException) {
            throw BackupException(
                code = BackupErrorCode.IO_ERROR,
                message = "Gagal mengunci file backup. Coba lagi.",
                cause = e,
            )
        } finally {
            password.fill('\u0000')
            derivedKeyBytes?.fill(0)
        }
    }

    fun decrypt(envelope: ByteArray, password: CharArray): ByteArray {
        var derivedKeyBytes: ByteArray? = null
        try {
            if (envelope.size > MAX_BACKUP_FILE_BYTES) {
                throw BackupException(
                    code = BackupErrorCode.FILE_TOO_LARGE,
                    message = "Ukuran file terlalu besar (maksimal 20 MB). Pastikan kamu memilih file .dosa dari DOSA.",
                )
            }
            if (envelope.size < FIXED_HEADER_LENGTH + MIN_SALT_LENGTH + IV_LENGTH + GCM_TAG_BYTES) {
                throw BackupException(
                    code = BackupErrorCode.INVALID_FORMAT,
                    message = "File yang dipilih bukan file backup DOSA yang valid atau file-nya rusak.",
                )
            }

            val magic = envelope.copyOfRange(0, MAGIC_BYTES.size)
            if (!magic.contentEquals(MAGIC_BYTES)) {
                throw BackupException(
                    code = BackupErrorCode.INVALID_FORMAT,
                    message = "File yang dipilih bukan file backup DOSA.",
                )
            }

            val metaBuffer = ByteBuffer.wrap(envelope, MAGIC_BYTES.size, FIXED_HEADER_LENGTH - MAGIC_BYTES.size)
            val formatVersion = metaBuffer.short.toInt() and 0xFFFF
            val fileIterations = metaBuffer.int
            val saltLen = metaBuffer.get().toInt() and 0xFF
            val ivLen = metaBuffer.get().toInt() and 0xFF

            if (formatVersion != FORMAT_VERSION) {
                throw BackupException(
                    code = BackupErrorCode.INVALID_FORMAT,
                    message = "File backup ini dibuat dengan versi aplikasi yang lebih baru. Perbarui aplikasi dulu untuk membukanya.",
                )
            }
            if (fileIterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
                throw BackupException(
                    code = BackupErrorCode.INVALID_FORMAT,
                    message = "File backup rusak atau tidak valid. Data kamu tidak berubah.",
                )
            }
            if (saltLen !in MIN_SALT_LENGTH..MAX_SALT_LENGTH || ivLen != IV_LENGTH) {
                throw BackupException(
                    code = BackupErrorCode.INVALID_FORMAT,
                    message = "File backup rusak atau tidak valid. Data kamu tidak berubah.",
                )
            }

            val headerEnd = FIXED_HEADER_LENGTH + saltLen + ivLen
            if (envelope.size < headerEnd + GCM_TAG_BYTES) {
                throw BackupException(
                    code = BackupErrorCode.INVALID_FORMAT,
                    message = "File backup rusak atau tidak lengkap. Data kamu tidak berubah.",
                )
            }

            if (password.isEmpty()) {
                throw BackupException(
                    code = BackupErrorCode.AUTH_FAILED,
                    message = "Masukkan password file backup dulu.",
                )
            }

            val headerBytes = envelope.copyOfRange(0, headerEnd)
            val salt = envelope.copyOfRange(FIXED_HEADER_LENGTH, FIXED_HEADER_LENGTH + saltLen)
            val iv = envelope.copyOfRange(FIXED_HEADER_LENGTH + saltLen, headerEnd)
            val ciphertextAndTag = envelope.copyOfRange(headerEnd, envelope.size)

            derivedKeyBytes = deriveKey(password, salt, fileIterations)
            val secretKey = SecretKeySpec(derivedKeyBytes, KEY_ALGORITHM)
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(headerBytes)
            return cipher.doFinal(ciphertextAndTag)
        } catch (e: BackupException) {
            throw e
        } catch (e: AEADBadTagException) {
            throw BackupException(
                code = BackupErrorCode.AUTH_FAILED,
                message = "Password salah atau file backup rusak. Data kamu tidak berubah.",
                cause = e,
            )
        } catch (e: GeneralSecurityException) {
            throw BackupException(
                code = BackupErrorCode.AUTH_FAILED,
                message = "File backup gagal dibuka. Cek lagi password atau file-nya, data kamu tidak berubah.",
                cause = e,
            )
        } finally {
            password.fill('\u0000')
            derivedKeyBytes?.fill(0)
        }
    }

    private fun buildHeader(
        formatVersion: Int,
        iterationCount: Int,
        salt: ByteArray,
        iv: ByteArray,
    ): ByteArray {
        val totalSize = FIXED_HEADER_LENGTH + salt.size + iv.size
        return ByteBuffer.allocate(totalSize).apply {
            put(MAGIC_BYTES)
            putShort(formatVersion.toShort())
            putInt(iterationCount)
            put(salt.size.toByte())
            put(iv.size.toByte())
            put(salt)
            put(iv)
        }.array()
    }

    private fun deriveKey(password: CharArray, salt: ByteArray, iterationCount: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterationCount, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    companion object {
        private val MAGIC_BYTES: ByteArray = "DOSABKP1".toByteArray(Charsets.US_ASCII)
        private const val FIXED_HEADER_LENGTH = 16 // magic(8) + ver(2) + iter(4) + saltLen(1) + ivLen(1)
        const val FORMAT_VERSION = 1
        const val MIN_ITERATIONS = 600_000
        const val DEFAULT_ITERATIONS = 600_000
        const val MAX_ITERATIONS = 5_000_000
        const val MIN_SALT_LENGTH = 16
        const val SALT_LENGTH = 16
        const val MAX_SALT_LENGTH = 64
        const val IV_LENGTH = 12
        const val GCM_TAG_BITS = 128
        const val GCM_TAG_BYTES = 16
        const val KEY_BITS = 256
        const val MIN_PASSWORD_LENGTH = 8
        const val MAX_BACKUP_FILE_BYTES = 20 * 1024 * 1024

        private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val KEY_ALGORITHM = "AES"
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
