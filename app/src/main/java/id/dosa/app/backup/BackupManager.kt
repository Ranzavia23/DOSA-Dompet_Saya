package id.dosa.app.backup

import id.dosa.app.domain.repository.LedgerRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class BackupExportResult(
    val bytes: ByteArray,
    val summary: BackupSummary,
)

class BackupManager(
    private val repository: LedgerRepository,
    private val crypto: BackupCrypto = BackupCrypto(),
    private val mutationMutex: Mutex = Mutex(),
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) {
    suspend fun exportToBytes(password: CharArray): BackupExportResult {
        var plaintextBytes: ByteArray? = null
        try {
            crypto.validateExportPassword(password)
            val snapshot = mutationMutex.withLock {
                repository.exportBackupSnapshot()
            }
            val json = BackupCodec.encode(snapshot = snapshot, exportedAt = nowProvider())
            plaintextBytes = json.toByteArray(Charsets.UTF_8)
            val encrypted = crypto.encrypt(plaintextBytes, password.copyOf())
            return BackupExportResult(
                bytes = encrypted,
                summary = BackupSummary.fromSnapshot(snapshot),
            )
        } finally {
            password.fill('\u0000')
            plaintextBytes?.fill(0)
        }
    }

    suspend fun restoreFromBytes(bytes: ByteArray, password: CharArray): BackupSummary {
        var plaintextBytes: ByteArray? = null
        try {
            plaintextBytes = crypto.decrypt(bytes, password.copyOf())
            val json = BackupCodec.decodeUtf8Strict(plaintextBytes)
            val snapshot = BackupCodec.decodeAndValidate(json)
            mutationMutex.withLock {
                repository.restoreBackupSnapshot(snapshot)
            }
            return BackupSummary.fromSnapshot(snapshot)
        } finally {
            password.fill('\u0000')
            plaintextBytes?.fill(0)
        }
    }
}
