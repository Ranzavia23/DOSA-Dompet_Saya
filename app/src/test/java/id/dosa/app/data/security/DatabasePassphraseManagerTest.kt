package id.dosa.app.data.security

import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DatabasePassphraseManagerTest {

    private class InMemoryAesGcmCipher : KeyWrappingCipher {
        private val secretKey: SecretKey = KeyGenerator.getInstance("AES").apply {
            init(256, SecureRandom())
        }.generateKey()

        override fun encrypt(plaintext: ByteArray): EncryptedPayload {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv.copyOf()
            val ciphertext = cipher.doFinal(plaintext)
            return EncryptedPayload(iv = iv, ciphertext = ciphertext)
        }

        override fun decrypt(payload: EncryptedPayload): ByteArray {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, payload.iv))
            return cipher.doFinal(payload.ciphertext)
        }
    }

    private class InMemoryBlobStore : EncryptedBlobStore {
        var stored: EncryptedPayload? = null
        var writeCount: Int = 0

        override fun read(): EncryptedPayload? = stored?.let {
            EncryptedPayload(iv = it.iv.copyOf(), ciphertext = it.ciphertext.copyOf())
        }

        override fun write(payload: EncryptedPayload) {
            stored = EncryptedPayload(iv = payload.iv.copyOf(), ciphertext = payload.ciphertext.copyOf())
            writeCount += 1
        }
    }

    @Test
    fun firstCall_generates32ByteRandomPassphraseAndStoresEncryptedBlob() {
        val cipher = InMemoryAesGcmCipher()
        val store = InMemoryBlobStore()
        val manager = DatabasePassphraseManager(cipher = cipher, blobStore = store)

        val passphrase = manager.withPassphrase { it.copyOf() }

        assertEquals(32, passphrase.size)
        assertNotNull(store.stored)
        assertEquals(1, store.writeCount)
        assertEquals(12, store.stored!!.iv.size)
        assertFalse(store.stored!!.ciphertext.contentEquals(passphrase))
    }

    @Test
    fun subsequentCalls_returnIdenticalPassphraseWithoutRewritingStore() {
        val cipher = InMemoryAesGcmCipher()
        val store = InMemoryBlobStore()
        val manager = DatabasePassphraseManager(cipher = cipher, blobStore = store)

        val first = manager.withPassphrase { it.copyOf() }
        val second = manager.withPassphrase { it.copyOf() }

        assertArrayEquals(first, second)
        assertEquals(1, store.writeCount)
    }

    @Test
    fun separateFreshManagers_generateDistinctPassphrasesAndIvs() {
        val managerA = DatabasePassphraseManager(InMemoryAesGcmCipher(), InMemoryBlobStore())
        val managerB = DatabasePassphraseManager(InMemoryAesGcmCipher(), InMemoryBlobStore())

        val passA = managerA.withPassphrase { it.copyOf() }
        val passB = managerB.withPassphrase { it.copyOf() }

        assertFalse(passA.contentEquals(passB))
    }

    @Test
    fun tamperedCiphertext_failsDecryptionAndDoesNotOverwriteStoredBlob() {
        val cipher = InMemoryAesGcmCipher()
        val store = InMemoryBlobStore()
        val manager = DatabasePassphraseManager(cipher = cipher, blobStore = store)

        manager.withPassphrase { /* initialize */ }
        val original = store.stored!!
        val tampered = original.ciphertext.copyOf()
        tampered[0] = (tampered[0].toInt() xor 0xFF).toByte()
        store.stored = EncryptedPayload(iv = original.iv.copyOf(), ciphertext = tampered)

        assertThrows(AEADBadTagException::class.java) {
            manager.withPassphrase { /* must fail */ }
        }
        assertEquals(1, store.writeCount)
    }

    @Test
    fun withPassphrase_zeroFillsTemporaryBufferOnSuccessAndOnException() {
        val cipher = InMemoryAesGcmCipher()
        val store = InMemoryBlobStore()
        val manager = DatabasePassphraseManager(cipher = cipher, blobStore = store)

        var capturedRef: ByteArray? = null
        manager.withPassphrase { raw ->
            capturedRef = raw
            assertTrue(raw.any { it != 0.toByte() })
        }
        assertNotNull(capturedRef)
        assertTrue(capturedRef!!.all { it == 0.toByte() })

        var capturedOnError: ByteArray? = null
        assertThrows(IllegalStateException::class.java) {
            manager.withPassphrase { raw ->
                capturedOnError = raw
                throw IllegalStateException("Simulasi kegagalan")
            }
        }
        assertNotNull(capturedOnError)
        assertTrue(capturedOnError!!.all { it == 0.toByte() })
    }
}
