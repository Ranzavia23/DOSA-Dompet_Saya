package id.dosa.app.data.security

import java.security.SecureRandom

class EncryptedPayload(
    val iv: ByteArray,
    val ciphertext: ByteArray,
)

interface KeyWrappingCipher {
    fun encrypt(plaintext: ByteArray): EncryptedPayload
    fun decrypt(payload: EncryptedPayload): ByteArray
}

interface EncryptedBlobStore {
    fun read(): EncryptedPayload?
    fun write(payload: EncryptedPayload)
}

class DatabasePassphraseManager(
    private val cipher: KeyWrappingCipher,
    private val blobStore: EncryptedBlobStore,
    private val secureRandom: SecureRandom = SecureRandom(),
) {
    private val lock = Any()

    fun <R> withPassphrase(block: (ByteArray) -> R): R {
        val rawPassphrase = synchronized(lock) {
            val existing = blobStore.read()
            if (existing != null) {
                val decrypted = cipher.decrypt(existing)
                if (decrypted.size != PASSPHRASE_LENGTH_BYTES) {
                    decrypted.fill(0)
                    throw IllegalStateException("Kunci database tidak valid")
                }
                decrypted
            } else {
                val generated = ByteArray(PASSPHRASE_LENGTH_BYTES)
                secureRandom.nextBytes(generated)
                try {
                    val encrypted = cipher.encrypt(generated)
                    blobStore.write(encrypted)
                    generated
                } catch (e: Exception) {
                    generated.fill(0)
                    throw e
                }
            }
        }

        return try {
            block(rawPassphrase)
        } finally {
            rawPassphrase.fill(0)
        }
    }

    companion object {
        const val PASSPHRASE_LENGTH_BYTES = 32
    }
}
