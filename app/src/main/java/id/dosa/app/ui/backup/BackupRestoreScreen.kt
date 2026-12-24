package id.dosa.app.ui.backup

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import id.dosa.app.backup.BackupCrypto
import id.dosa.app.backup.BackupUiState
import id.dosa.app.ui.components.ConfirmActionDialog
import id.dosa.app.ui.components.LedgerSurfaceGroup
import id.dosa.app.ui.theme.LocalDosaColors
import id.dosa.app.ui.theme.tabularNumbers

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
    uiState: BackupUiState,
    onBack: () -> Unit,
    onRequestExport: (password: String, confirmPassword: String) -> Unit,
    onPickRestoreFile: () -> Unit,
    onConfirmRestore: (password: String) -> Unit,
) {
    var exportPassword by remember { mutableStateOf("") }
    var exportConfirmPassword by remember { mutableStateOf("") }
    var showExportPassword by remember { mutableStateOf(false) }
    var showExportConfirmPassword by remember { mutableStateOf(false) }

    var restorePassword by remember { mutableStateOf("") }
    var showRestorePassword by remember { mutableStateOf(false) }
    var showRestoreConfirmDialog by remember { mutableStateOf(false) }

    val extended = LocalDosaColors.current

    BackHandler(enabled = true) {
        if (!uiState.isBusy) {
            onBack()
        }
    }

    LaunchedEffect(uiState.exportSuccessTick) {
        if (uiState.exportSuccessTick > 0) {
            exportPassword = ""
            exportConfirmPassword = ""
        }
    }

    LaunchedEffect(uiState.restoreSuccessTick) {
        if (uiState.restoreSuccessTick > 0) {
            restorePassword = ""
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Backup & Restore",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        enabled = !uiState.isBusy,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Kembali",
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (uiState.isBusy) {
                LedgerSurfaceGroup {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = uiState.busyMessage ?: "Sedang memproses backup...",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            if (uiState.statusMessage != null && !uiState.isBusy) {
                val isError = uiState.isErrorStatus
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isError) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (isError) MaterialTheme.colorScheme.error else extended.hairline,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = if (isError) "Gagal" else "Berhasil",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                        )
                        Text(
                            text = uiState.statusMessage,
                            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                            color = if (isError) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                        )
                    }
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Simpan Backup",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(8.dp))
                LedgerSurfaceGroup {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Simpan semua dompet, kategori, riwayat transaksi, dan jadwal transfer ke satu file .dosa yang dikunci pakai password pilihanmu. File ini aman dipindah ke HP lain.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        StepGuideBlock(
                            steps = listOf(
                                "1. Buat password minimal ${BackupCrypto.MIN_PASSWORD_LENGTH} karakter.",
                                "2. Pilih folder untuk menyimpan file .dosa.",
                                "3. Simpan file-nya dan ingat password-nya (kalau lupa, file tidak bisa dibuka lagi).",
                            ),
                        )

                        PasswordField(
                            value = exportPassword,
                            onValueChange = { exportPassword = it },
                            label = "Password Backup (minimal ${BackupCrypto.MIN_PASSWORD_LENGTH} karakter)",
                            visible = showExportPassword,
                            onToggleVisible = { showExportPassword = !showExportPassword },
                            enabled = !uiState.isBusy,
                        )

                        PasswordField(
                            value = exportConfirmPassword,
                            onValueChange = { exportConfirmPassword = it },
                            label = "Ulangi Password Backup",
                            visible = showExportConfirmPassword,
                            onToggleVisible = { showExportConfirmPassword = !showExportConfirmPassword },
                            enabled = !uiState.isBusy,
                        )

                        Text(
                            text = "Password tidak disimpan di aplikasi ini. Pastikan kamu mengingatnya sebelum menyimpan file.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )

                        Button(
                            onClick = { onRequestExport(exportPassword, exportConfirmPassword) },
                            enabled = !uiState.isBusy &&
                                exportPassword.isNotEmpty() &&
                                exportConfirmPassword.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text("Simpan File Backup")
                        }
                    }
                }
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Pulihkan Data",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(8.dp))
                LedgerSurfaceGroup {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Perhatian: memulihkan backup akan mengganti semua data di HP ini dengan isi file backup. Kalau password salah atau file rusak, data kamu sekarang tidak akan berubah.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp),
                            )
                        }

                        StepGuideBlock(
                            steps = listOf(
                                "1. Pilih file .dosa kamu dari penyimpanan HP.",
                                "2. Masukkan password yang dulu dipakai saat backup.",
                                "3. Konfirmasi untuk mengganti data di HP dengan isi backup.",
                            ),
                        )

                        OutlinedButton(
                            onClick = onPickRestoreFile,
                            enabled = !uiState.isBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text(
                                if (uiState.hasSelectedRestoreFile) {
                                    "Ganti File Backup"
                                } else {
                                    "Pilih File Backup"
                                },
                            )
                        }

                        if (uiState.hasSelectedRestoreFile) {
                            Text(
                                text = "File dipilih: ${uiState.selectedRestoreFileName.orEmpty()}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        PasswordField(
                            value = restorePassword,
                            onValueChange = { restorePassword = it },
                            label = "Password File Backup",
                            visible = showRestorePassword,
                            onToggleVisible = { showRestorePassword = !showRestorePassword },
                            enabled = !uiState.isBusy,
                        )

                        Button(
                            onClick = { showRestoreConfirmDialog = true },
                            enabled = !uiState.isBusy &&
                                uiState.hasSelectedRestoreFile &&
                                restorePassword.isNotEmpty(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp),
                        ) {
                            Text("Pulihkan Data")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showRestoreConfirmDialog) {
        val fileName = uiState.selectedRestoreFileName ?: "file pilihanmu"
        ConfirmActionDialog(
            title = "Ganti semua data sekarang?",
            message = "Semua dompet, kategori, riwayat transaksi, dan jadwal transfer di HP ini akan diganti dengan isi file \"$fileName\". Kalau password salah atau file rusak, data kamu sekarang tetap aman.",
            confirmText = "Ya, Pulihkan",
            isDestructive = true,
            onConfirm = {
                showRestoreConfirmDialog = false
                onConfirmRestore(restorePassword)
            },
            onDismiss = { showRestoreConfirmDialog = false },
        )
    }
}

@Composable
private fun StepGuideBlock(steps: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = "Langkah singkat",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        steps.forEach { step ->
            Text(
                text = step,
                style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    visible: Boolean,
    onToggleVisible: () -> Unit,
    enabled: Boolean,
) {
    val toggleLabel = if (visible) "Sembunyi" else "Tampil"
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(12.dp),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            autoCorrectEnabled = false,
        ),
        trailingIcon = {
            TextButton(
                onClick = onToggleVisible,
                enabled = enabled,
                modifier = Modifier.semantics {
                    contentDescription = "$toggleLabel $label"
                },
            ) {
                Text(toggleLabel)
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
}
