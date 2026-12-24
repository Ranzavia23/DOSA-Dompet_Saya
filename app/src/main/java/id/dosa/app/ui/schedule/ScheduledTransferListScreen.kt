package id.dosa.app.ui.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dosa.app.domain.logic.RupiahFormatter
import id.dosa.app.ui.components.ConfirmActionDialog
import id.dosa.app.ui.components.EmptyStateSection
import id.dosa.app.ui.components.LedgerSurfaceGroup
import id.dosa.app.ui.theme.LocalDosaColors
import id.dosa.app.ui.theme.tabularNumbers

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScheduledTransferListScreen(
    viewModel: ScheduledTransferViewModel,
    onBack: () -> Unit,
    onAddSchedule: () -> Unit,
    onEditSchedule: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val extended = LocalDosaColors.current
    var pendingDeleteItem by remember { mutableStateOf<ScheduledTransferItemUi?>(null) }

    LaunchedEffect(state.actionMessage) {
        val msg = state.actionMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Transfer Terjadwal",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (!state.isLoading && state.activeWalletCount >= 2) {
                FloatingActionButton(
                    onClick = onAddSchedule,
                    shape = RoundedCornerShape(14.dp),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Buat jadwal transfer",
                    )
                }
            }
        },
    ) { innerPadding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator()
                    Text(
                        text = "Memuat daftar transfer terjadwal...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            return@Scaffold
        }

        val hasAnySchedule = state.activeItems.isNotEmpty() || state.pausedItems.isNotEmpty()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!hasAnySchedule) {
                item(key = "empty_schedules") {
                    if (state.activeWalletCount < 2) {
                        EmptyStateSection(
                            title = "Butuh minimal 2 dompet aktif",
                            description = "Transfer terjadwal memindahkan saldo antar dua dompet aktif. Tambahkan atau aktifkan dompet terlebih dahulu sebelum membuat jadwal.",
                            actionLabel = "Kembali ke Dompet",
                            onAction = onBack,
                        )
                    } else {
                        EmptyStateSection(
                            title = "Belum ada jadwal transfer",
                            description = "Atur transfer rutin harian, mingguan, atau bulanan untuk memindahkan dana atau mengisi tabungan secara otomatis.",
                            actionLabel = "Buat Jadwal",
                            onAction = onAddSchedule,
                        )
                    }
                }
            } else {
                item(key = "schedule_info_note") {
                    Text(
                        text = "Jadwal diproses otomatis setiap hari (target sekitar 00:10) dan saat aplikasi dibuka. Jika saldo dompet asal kurang, transfer dilewati dan notifikasi peringatan dikirim.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (state.activeItems.isNotEmpty()) {
                    item(key = "active_schedules") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Jadwal Aktif",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LedgerSurfaceGroup {
                                state.activeItems.forEachIndexed { index, item ->
                                    ScheduledTransferRow(
                                        item = item,
                                        onToggleActive = { enabled ->
                                            viewModel.setActive(item.schedule.id, enabled)
                                        },
                                        onEdit = { onEditSchedule(item.schedule.id) },
                                        onDelete = { pendingDeleteItem = item },
                                    )
                                    if (index < state.activeItems.lastIndex) {
                                        HorizontalDivider(
                                            color = extended.hairline,
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.pausedItems.isNotEmpty()) {
                    item(key = "paused_schedules") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Dijeda",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            LedgerSurfaceGroup {
                                state.pausedItems.forEachIndexed { index, item ->
                                    ScheduledTransferRow(
                                        item = item,
                                        onToggleActive = { enabled ->
                                            viewModel.setActive(item.schedule.id, enabled)
                                        },
                                        onEdit = { onEditSchedule(item.schedule.id) },
                                        onDelete = { pendingDeleteItem = item },
                                    )
                                    if (index < state.pausedItems.lastIndex) {
                                        HorizontalDivider(
                                            color = extended.hairline,
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val toDelete = pendingDeleteItem
    if (toDelete != null) {
        val label = toDelete.schedule.name?.takeIf { it.isNotBlank() }
            ?: "${toDelete.fromWalletName} ke ${toDelete.toWalletName}"
        ConfirmActionDialog(
            title = "Hapus jadwal transfer?",
            message = "Jadwal \"$label\" akan dihapus permanen. Transaksi transfer yang sudah pernah tercipta sebelumnya tetap tersimpan di riwayat.",
            confirmText = "Hapus",
            isDestructive = true,
            onConfirm = {
                viewModel.deleteSchedule(toDelete.schedule.id)
                pendingDeleteItem = null
            },
            onDismiss = { pendingDeleteItem = null },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduledTransferRow(
    item: ScheduledTransferItemUi,
    onToggleActive: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val schedule = item.schedule
    val routeText = "${item.fromWalletName} ke ${item.toWalletName}"
    val titleText = schedule.name?.takeIf { it.isNotBlank() } ?: routeText
    val statusLabel = if (schedule.active) "Aktif" else "Dijeda"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 14.dp, bottom = 6.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (!schedule.name.isNullOrBlank()) {
                    Text(
                        text = routeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = schedule.active,
                onCheckedChange = onToggleActive,
                modifier = Modifier.semantics {
                    contentDescription = "Status jadwal $titleText: $statusLabel"
                },
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = RupiahFormatter.format(schedule.amount),
            style = MaterialTheme.typography.titleMedium.tabularNumbers(),
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )

        if (schedule.fee > 0L) {
            Text(
                text = "Biaya admin: ${RupiahFormatter.format(schedule.fee)}",
                style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
            text = "$statusLabel | ${schedule.frequency.label} | Berikutnya: ${schedule.nextRunDate}",
            style = MaterialTheme.typography.bodySmall.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (schedule.lastExecutedDate != null) {
            Text(
                text = "Terakhir diproses: ${schedule.lastExecutedDate}",
                style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (item.hasArchivedWallet) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Salah satu dompet sedang diarsipkan. Aktifkan dompet dulu untuk menyalakan jadwal.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onEdit) {
                Text("Edit")
            }
            TextButton(onClick = onDelete) {
                Text("Hapus", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
