package id.dosa.app.backup

import java.nio.ByteBuffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCryptoTest {

    private val crypto = BackupCrypto()

    @Test
    fun encryptAndDecrypt_roundTripWith600kIterations_returnsIdenticalPayloadAndValidHeader() {
        val plaintext = """{"hello":"dosa","amount":9000000000000}""".toByteArray(Charsets.UTF_8)
        val password = "kopi susu pagi ini"

        val encrypted = crypto.encrypt(plaintext, password.toCharArray())

        // Verifikasi header biner: magic(8) + ver(2) + iter(4) + saltLen(1) + ivLen(1) + salt(16) + iv(12) + ct+tag
        assertTrue(encrypted.size >= 44 + 16)
        assertEquals("DOSABKP1", String(encrypted.copyOfRange(0, 8), Charsets.US_ASCII))
        val buffer = ByteBuffer.wrap(encrypted, 8, 8)
        assertEquals(1, buffer.short.toInt() and 0xFFFF)
        assertEquals(600_000, buffer.int)
        assertEquals(16, buffer.get().toInt() and 0xFF)
        assertEquals(12, buffer.get().toInt() and 0xFF)

        val decrypted = crypto.decrypt(encrypted, password.toCharArray())
        assertArrayEquals(plaintext, decrypted)
    }

    @Test
    fun encryptTwice_withSameInputs_usesFreshRandomSaltAndIvEveryTime() {
        val plaintext = "payload identik".toByteArray(Charsets.UTF_8)
        val first = crypto.encrypt(plaintext, "rahasia123".toCharArray())
        val second = crypto.encrypt(plaintext, "rahasia123".toCharArray())

        val salt1 = first.copyOfRange(16, 32)
        val salt2 = second.copyOfRange(16, 32)
        val iv1 = first.copyOfRange(32, 44)
        val iv2 = second.copyOfRange(32, 44)

        assertFalse(salt1.contentEquals(salt2))
        assertFalse(iv1.contentEquals(iv2))
        assertFalse(first.contentEquals(second))
    }

    @Test
    fun decrypt_withWrongPassword_throwsAuthFailed() {
        val encrypted = crypto.encrypt("data penting".toByteArray(Charsets.UTF_8), "passwordBenar".toCharArray())

        var thrown: BackupException? = null
        try {
            crypto.decrypt(encrypted, "passwordSalah".toCharArray())
        } catch (e: BackupException) {
            thrown = e
        }

        assertEquals(BackupErrorCode.AUTH_FAILED, thrown?.code)
    }

    @Test
    fun decrypt_withSingleByteTamperedInHeaderSaltIvCiphertextOrTag_isRejected() {
        val encrypted = crypto.encrypt("integritas penuh".toByteArray(Charsets.UTF_8), "sandiAman99".toCharArray())

        // Mutasi pada magic, versi, salt, iv, ciphertext, dan tag autentikasi
        val positionsToFlip = listOf(
            0,                  // magic byte
            9,                  // format version
            18,                 // salt (terikat AAD + KDF)
            35,                 // IV (terikat AAD + GCM)
            44,                 // byte pertama ciphertext
            encrypted.lastIndex // byte terakhir GCM auth tag
        )

        for (pos in positionsToFlip) {
            val corrupted = encrypted.copyOf()
            corrupted[pos] = (corrupted[pos].toInt() xor 0x01).toByte()
            var rejected = false
            try {
                crypto.decrypt(corrupted, "sandiAman99".toCharArray())
            } catch (_: BackupException) {
                rejected = true
            }
            assertTrue("Mutasi pada offset $pos wajib ditolak", rejected)
        }
    }

    @Test
    fun decrypt_rejectsNonBackupTruncatedAndLowIterationsHeader() {
        val nonBackup = "Bukan file backup DOSA sama sekali".toByteArray(Charsets.UTF_8)
        assertBackupError(BackupErrorCode.INVALID_FORMAT) {
            crypto.decrypt(nonBackup, "sandiAman99".toCharArray())
        }

        val truncated = "DOSABKP1".toByteArray(Charsets.US_ASCII)
        assertBackupError(BackupErrorCode.INVALID_FORMAT) {
            crypto.decrypt(truncated, "sandiAman99".toCharArray())
        }

        // Header palsu dengan iterasi di bawah ambang 600.000 wajib ditolak cepat
        val lowIterHeader = ByteBuffer.allocate(64).apply {
            put("DOSABKP1".toByteArray(Charsets.US_ASCII))
            putShort(1)
            putInt(100_000)
            put(16.toByte())
            put(12.toByte())
        }.array()
        assertBackupError(BackupErrorCode.INVALID_FORMAT) {
            crypto.decrypt(lowIterHeader, "sandiAman99".toCharArray())
        }
    }

    @Test
    fun encrypt_rejectsPasswordShorterThanMinimumOrBlank() {
        assertBackupError(BackupErrorCode.WEAK_PASSWORD) {
            crypto.encrypt("abc".toByteArray(), "1234567".toCharArray())
        }
        assertBackupError(BackupErrorCode.WEAK_PASSWORD) {
            crypto.encrypt("abc".toByteArray(), "        ".toCharArray())
        }
    }

    private fun assertBackupError(expected: BackupErrorCode, block: () -> Unit) {
        var actual: BackupErrorCode? = null
        try {
            block()
        } catch (e: BackupException) {
            actual = e.code
        }
        assertEquals(expected, actual)
    }
}
