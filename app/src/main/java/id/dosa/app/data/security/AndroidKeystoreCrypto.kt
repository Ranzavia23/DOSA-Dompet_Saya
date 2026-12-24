package id.dosa.app.data.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.core.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AndroidKeystoreAesGcmCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS,
) : KeyWrappingCipher {

    override fun encrypt(plaintext: ByteArray): EncryptedPayload {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv.copyOf()
        val ciphertext = cipher.doFinal(plaintext)
        return EncryptedPayload(iv = iv, ciphertext = ciphertext)
    }

    override fun decrypt(payload: EncryptedPayload): ByteArray {
        val key = getExistingSecretKey()
            ?: throw IllegalStateException("Kunci enkripsi perangkat tidak ditemukan")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_LENGTH_BITS, payload.iv))
        return cipher.doFinal(payload.ciphertext)
    }

    private fun getExistingSecretKey(): SecretKey? {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val entry = keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry
        return entry?.secretKey
    }

    private fun getOrCreateSecretKey(): SecretKey {
        getExistingSecretKey()?.let { return it }
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_SIZE_BITS)
            .setRandomizedEncryptionRequired(true)
            // Opsi A sesuai SPEC.md: tidak mengikat biometrik ke kunci Keystore agar WorkManager latar belakang tetap dapat membaca data
            .setUserAuthenticationRequired(false)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "dosa_db_master_key_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_SIZE_BITS = 256
        private const val GCM_TAG_LENGTH_BITS = 128
    }
}

class FileEncryptedBlobStore(
    context: Context,
    fileName: String = DEFAULT_FILE_NAME,
) : EncryptedBlobStore {

    private val targetFile = File(context.applicationContext.noBackupFilesDir, fileName)

    override fun read(): EncryptedPayload? {
        if (!targetFile.exists()) return null
        val bytes = AtomicFile(targetFile).readFully()
        if (bytes.size < 3) {
            throw IllegalStateException("Format file kunci tidak valid")
        }
        val version = bytes[0].toInt() and 0xFF
        if (version != FORMAT_VERSION) {
            throw IllegalStateException("Versi file kunci tidak didukung")
        }
        val ivLength = bytes[1].toInt() and 0xFF
        if (ivLength <= 0 || bytes.size <= 2 + ivLength) {
            throw IllegalStateException("Data kunci terenkripsi rusak")
        }
        val iv = bytes.copyOfRange(2, 2 + ivLength)
        val ciphertext = bytes.copyOfRange(2 + ivLength, bytes.size)
        return EncryptedPayload(iv = iv, ciphertext = ciphertext)
    }

    override fun write(payload: EncryptedPayload) {
        require(payload.iv.size in 1..255) { "Panjang IV tidak valid" }
        val encoded = ByteArrayOutputStream(2 + payload.iv.size + payload.ciphertext.size).apply {
            write(FORMAT_VERSION)
            write(payload.iv.size)
            write(payload.iv)
            write(payload.ciphertext)
        }.toByteArray()

        val atomicFile = AtomicFile(targetFile)
        val output = atomicFile.startWrite()
        try {
            output.write(encoded)
            output.flush()
            atomicFile.finishWrite(output)
        } catch (e: Exception) {
            atomicFile.failWrite(output)
            throw e
        }
    }

    companion object {
        private const val DEFAULT_FILE_NAME = "dosa_db_key.bin"
        private const val FORMAT_VERSION = 1
    }
}
