package id.dosa.app.backup

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class BackupUiState(
    val isBusy: Boolean = false,
    val busyMessage: String? = null,
    val selectedRestoreFileName: String? = null,
    val hasSelectedRestoreFile: Boolean = false,
    val statusMessage: String? = null,
    val isErrorStatus: Boolean = false,
    val exportSuccessTick: Int = 0,
    val restoreSuccessTick: Int = 0,
)

class BackupCoordinator(
    context: Context,
    private val backupManager: BackupManager,
    private val scope: CoroutineScope,
    private val onRestoreCompleted: suspend () -> Unit,
) {
    private val appContext = context.applicationContext
    private val stateLock = Any()

    private var pendingExportPassword: CharArray? = null
    private var selectedRestoreUri: Uri? = null

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    fun prepareExport(password: String, confirmPassword: String): String? {
        if (_uiState.value.isBusy) return null
        if (password.length < BackupCrypto.MIN_PASSWORD_LENGTH || password.all { it.isWhitespace() }) {
            _uiState.update {
                it.copy(
                    statusMessage = "Password backup minimal ${BackupCrypto.MIN_PASSWORD_LENGTH} karakter dan tidak boleh hanya spasi.",
                    isErrorStatus = true,
                )
            }
            return null
        }
        if (password != confirmPassword) {
            _uiState.update {
                it.copy(
                    statusMessage = "Konfirmasi password tidak cocok.",
                    isErrorStatus = true,
                )
            }
            return null
        }

        synchronized(stateLock) {
            pendingExportPassword?.fill('\u0000')
            pendingExportPassword = password.toCharArray()
        }
        _uiState.update { it.copy(statusMessage = null, isErrorStatus = false) }
        return "dosa-backup-${LocalDate.now()}.dosa"
    }

    fun onExportDocumentPicked(uri: Uri?) {
        val passwordChars = synchronized(stateLock) {
            val current = pendingExportPassword
            pendingExportPassword = null
            current
        }
        if (uri == null) {
            passwordChars?.fill('\u0000')
            _uiState.update {
                it.copy(
                    statusMessage = "Ekspor backup dibatalkan.",
                    isErrorStatus = false,
                )
            }
            return
        }
        if (passwordChars == null) return

        _uiState.update {
            it.copy(
                isBusy = true,
                busyMessage = "Mengenkripsi backup (PBKDF2 600.000 iterasi)...",
                statusMessage = null,
                isErrorStatus = false,
            )
        }

        scope.launch {
            try {
                // Selesaikan snapshot DB, serialisasi JSON, dan enkripsi AES-256-GCM utuh di memori dulu.
                val exportResult = withContext(Dispatchers.Default) {
                    backupManager.exportToBytes(passwordChars)
                }
                // Baru buka OutputStream SAF dan tulis byte utuh + flush setelah enkripsi sukses.
                val displayName = withContext(Dispatchers.IO) {
                    writeBytesToUri(uri, exportResult.bytes)
                    resolveDisplayName(uri) ?: "file backup"
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        statusMessage = "Backup tersimpan ke \"$displayName\" (${formatSummary(exportResult.summary)}).",
                        isErrorStatus = false,
                        exportSuccessTick = it.exportSuccessTick + 1,
                    )
                }
            } catch (e: BackupException) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        statusMessage = e.message ?: "Gagal membuat file backup terenkripsi.",
                        isErrorStatus = true,
                    )
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        statusMessage = "Gagal menulis file backup ke lokasi yang dipilih.",
                        isErrorStatus = true,
                    )
                }
            } finally {
                passwordChars.fill('\u0000')
            }
        }
    }

    fun onRestoreDocumentPicked(uri: Uri?) {
        if (uri == null) return
        val displayName = resolveDisplayName(uri) ?: "File backup terpilih"
        synchronized(stateLock) {
            selectedRestoreUri = uri
        }
        _uiState.update {
            it.copy(
                selectedRestoreFileName = displayName,
                hasSelectedRestoreFile = true,
                statusMessage = null,
                isErrorStatus = false,
            )
        }
    }

    fun startRestore(password: String) {
        if (_uiState.value.isBusy) return
        val targetUri = synchronized(stateLock) { selectedRestoreUri }
        if (targetUri == null) {
            _uiState.update {
                it.copy(
                    statusMessage = "Pilih file backup terlebih dahulu.",
                    isErrorStatus = true,
                )
            }
            return
        }
        if (password.isEmpty()) {
            _uiState.update {
                it.copy(
                    statusMessage = "Masukkan password file backup terlebih dahulu.",
                    isErrorStatus = true,
                )
            }
            return
        }

        val passwordChars = password.toCharArray()
        _uiState.update {
            it.copy(
                isBusy = true,
                busyMessage = "Memvalidasi dan memulihkan backup (PBKDF2 600.000 iterasi)...",
                statusMessage = null,
                isErrorStatus = false,
            )
        }

        scope.launch {
            try {
                val encryptedBytes = withContext(Dispatchers.IO) {
                    readBytesWithLimit(targetUri, BackupCrypto.MAX_BACKUP_FILE_BYTES)
                }
                val summary = withContext(Dispatchers.Default) {
                    backupManager.restoreFromBytes(encryptedBytes, passwordChars)
                }
                withContext(Dispatchers.IO) {
                    onRestoreCompleted()
                }
                synchronized(stateLock) {
                    selectedRestoreUri = null
                }
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        selectedRestoreFileName = null,
                        hasSelectedRestoreFile = false,
                        statusMessage = "Data berhasil dipulihkan (${formatSummary(summary)}).",
                        isErrorStatus = false,
                        restoreSuccessTick = it.restoreSuccessTick + 1,
                    )
                }
            } catch (e: BackupException) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        statusMessage = e.message ?: "Gagal memulihkan backup. Data lokal tidak diubah.",
                        isErrorStatus = true,
                    )
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        busyMessage = null,
                        statusMessage = "Gagal membaca file backup yang dipilih. Data lokal tidak diubah.",
                        isErrorStatus = true,
                    )
                }
            } finally {
                passwordChars.fill('\u0000')
            }
        }
    }

    fun clearPendingExportPassword() {
        synchronized(stateLock) {
            pendingExportPassword?.fill('\u0000')
            pendingExportPassword = null
        }
    }

    fun onScreenClosed() {
        clearPendingExportPassword()
        if (!_uiState.value.isBusy) {
            synchronized(stateLock) {
                selectedRestoreUri = null
            }
            _uiState.update {
                it.copy(
                    selectedRestoreFileName = null,
                    hasSelectedRestoreFile = false,
                    statusMessage = null,
                    isErrorStatus = false,
                )
            }
        }
    }

    private fun writeBytesToUri(uri: Uri, bytes: ByteArray) {
        val outputStream = appContext.contentResolver.openOutputStream(uri, "wt")
            ?: throw BackupException(
                code = BackupErrorCode.IO_ERROR,
                message = "Tidak dapat membuka lokasi tujuan file backup.",
            )
        outputStream.use { stream ->
            stream.write(bytes)
            stream.flush()
        }
    }

    private fun readBytesWithLimit(uri: Uri, maxBytes: Int): ByteArray {
        val inputStream = appContext.contentResolver.openInputStream(uri)
            ?: throw BackupException(
                code = BackupErrorCode.IO_ERROR,
                message = "Tidak dapat membuka file backup yang dipilih.",
            )
        inputStream.use { stream ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var totalRead = 0
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                totalRead += read
                if (totalRead > maxBytes) {
                    throw BackupException(
                        code = BackupErrorCode.FILE_TOO_LARGE,
                        message = "Ukuran file melebihi batas maksimum 20 MB. Pastikan file yang dipilih adalah backup DOSA.",
                    )
                }
                output.write(buffer, 0, read)
            }
            return output.toByteArray()
        }
    }

    private fun resolveDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx) else null
            } else {
                null
            }
        }
    }.getOrNull()

    private fun formatSummary(summary: BackupSummary): String =
        "${summary.walletCount} dompet, ${summary.categoryCount} kategori, " +
            "${summary.transactionCount} transaksi, ${summary.scheduledTransferCount} jadwal"
}
