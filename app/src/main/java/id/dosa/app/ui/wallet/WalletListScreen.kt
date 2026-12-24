package id.dosa.app.ui.wallet

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dosa.app.R
import id.dosa.app.domain.logic.RupiahFormatter
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.model.WalletType
import id.dosa.app.ui.components.ConfirmActionDialog
import id.dosa.app.ui.components.EmptyStateSection
import id.dosa.app.ui.components.LedgerSurfaceGroup
import id.dosa.app.ui.components.RupiahVisualTransformation
import id.dosa.app.ui.components.filterRupiahDigitsInput
import id.dosa.app.ui.components.walletTypeIconRes
import id.dosa.app.ui.theme.LocalDosaColors
import id.dosa.app.ui.theme.tabularNumbers

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletListScreen(
    viewModel: WalletViewModel,
    onOpenScheduledTransfers: () -> Unit,
    onQuickScheduleWallet: (Wallet) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val extended = LocalDosaColors.current

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingWallet by remember { mutableStateOf<Wallet?>(null) }
    var pendingArchiveItem by remember { mutableStateOf<WalletItemUi?>(null) }
    var pendingDeleteItem by remember { mutableStateOf<WalletItemUi?>(null) }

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
                        text = "Dompet",
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    viewModel.clearFormError()
                    showCreateDialog = true
                },
                shape = RoundedCornerShape(14.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Default.Add, contentDescription = "Tambah dompet")
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "scheduled_transfers_entry") {
                ScheduledTransferEntryCard(
                    activeCount = state.activeScheduleCount,
                    totalCount = state.totalScheduleCount,
                    onClick = onOpenScheduledTransfers,
                )
            }

            item(key = "active_wallets") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Dompet Aktif",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    if (state.activeWallets.isEmpty()) {
                        EmptyStateSection(
                            title = "Belum ada dompet aktif",
                            description = "Tambahkan dompet tunai, rekening bank, e-wallet, atau tabungan untuk mulai melacak saldo.",
                            actionLabel = "Tambah Dompet",
                            onAction = {
                                viewModel.clearFormError()
                                showCreateDialog = true
                            },
                        )
                    } else {
                        val canQuickSchedule = state.activeWallets.size >= 2
                        LedgerSurfaceGroup {
                            state.activeWallets.forEachIndexed { index, item ->
                                WalletManageRow(
                                    item = item,
                                    canQuickSchedule = canQuickSchedule,
                                    onQuickSchedule = { onQuickScheduleWallet(item.wallet) },
                                    onEdit = {
                                        viewModel.clearFormError()
                                        editingWallet = item.wallet
                                    },
                                    onToggleArchive = {
                                        if (item.hasActiveSchedule) {
                                            viewModel.setArchived(item.wallet.id, archived = true)
                                        } else {
                                            pendingArchiveItem = item
                                        }
                                    },
                                    onDelete = { pendingDeleteItem = item },
                                )
                                if (index < state.activeWallets.lastIndex) {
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

            if (state.archivedWallets.isNotEmpty()) {
                item(key = "archived_wallets") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Diarsipkan",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        LedgerSurfaceGroup {
                            state.archivedWallets.forEachIndexed { index, item ->
                                WalletManageRow(
                                    item = item,
                                    canQuickSchedule = false,
                                    onQuickSchedule = {},
                                    onEdit = {
                                        viewModel.clearFormError()
                                        editingWallet = item.wallet
                                    },
                                    onToggleArchive = {
                                        viewModel.setArchived(item.wallet.id, archived = false)
                                    },
                                    onDelete = { pendingDeleteItem = item },
                                )
                                if (index < state.archivedWallets.lastIndex) {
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

    if (showCreateDialog) {
        WalletEditorDialog(
            title = "Tambah Dompet",
            initialName = "",
            initialType = WalletType.CASH,
            showOpeningBalanceField = true,
            errorMessage = state.formError,
            onDismiss = {
                viewModel.clearFormError()
                showCreateDialog = false
            },
            onConfirm = { name, type, openingRaw ->
                viewModel.createWallet(
                    name = name,
                    type = type,
                    openingBalanceRaw = openingRaw,
                    onSuccess = { showCreateDialog = false },
                )
            },
        )
    }

    val walletToEdit = editingWallet
    if (walletToEdit != null) {
        WalletEditorDialog(
            title = "Edit Dompet",
            initialName = walletToEdit.name,
            initialType = walletToEdit.type,
            showOpeningBalanceField = false,
            errorMessage = state.formError,
            onDismiss = {
                viewModel.clearFormError()
                editingWallet = null
            },
            onConfirm = { name, type, _ ->
                viewModel.updateWallet(
                    id = walletToEdit.id,
                    name = name,
                    type = type,
                    onSuccess = { editingWallet = null },
                )
            },
        )
    }

    val toArchive = pendingArchiveItem
    if (toArchive != null) {
        val message = if (toArchive.balance != 0L) {
            "Dompet \"${toArchive.wallet.name}\" masih memiliki saldo ${RupiahFormatter.format(toArchive.balance)}. " +
                "Saldo dompet yang diarsipkan tetap dihitung dalam Total Saldo, tetapi tidak akan muncul saat menambah transaksi baru."
        } else {
            "Arsipkan dompet \"${toArchive.wallet.name}\"? Dompet ini tidak akan muncul saat menambah transaksi baru, tetapi riwayat lama tetap tersimpan."
        }
        ConfirmActionDialog(
            title = "Arsipkan dompet?",
            message = message,
            confirmText = "Arsipkan",
            onConfirm = {
                viewModel.setArchived(toArchive.wallet.id, archived = true)
                pendingArchiveItem = null
            },
            onDismiss = { pendingArchiveItem = null },
        )
    }

    val toDelete = pendingDeleteItem
    if (toDelete != null) {
        ConfirmActionDialog(
            title = "Hapus dompet?",
            message = "Dompet \"${toDelete.wallet.name}\" belum pernah dipakai transaksi dan akan dihapus permanen.",
            confirmText = "Hapus",
            isDestructive = true,
            onConfirm = {
                viewModel.deleteWallet(toDelete.wallet.id)
                pendingDeleteItem = null
            },
            onDismiss = { pendingDeleteItem = null },
        )
    }
}

@Composable
private fun ScheduledTransferEntryCard(
    activeCount: Int,
    totalCount: Int,
    onClick: () -> Unit,
) {
    val subtitle = when {
        activeCount > 0 -> "$activeCount jadwal aktif"
        totalCount > 0 -> "$totalCount jadwal tersimpan (dijeda)"
        else -> "Atur transfer rutin atau tabungan otomatis"
    }

    LedgerSurfaceGroup {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 60.dp)
                .clickable(
                    role = Role.Button,
                    onClickLabel = "Buka daftar transfer terjadwal",
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_schedule),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Transfer Terjadwal",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "Kelola",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WalletManageRow(
    item: WalletItemUi,
    canQuickSchedule: Boolean,
    onQuickSchedule: () -> Unit,
    onEdit: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    val statusNote = when {
        item.hasActiveSchedule ->
            "Terikat jadwal transfer aktif (nonaktifkan jadwal dulu untuk mengarsipkan)"
        item.isUsed && item.hasAnySchedule ->
            "Dipakai transaksi dan jadwal transfer"
        item.hasAnySchedule ->
            "Dipakai jadwal transfer nonaktif (hapus jadwal dulu untuk menghapus dompet)"
        item.isUsed ->
            "Sudah dipakai transaksi (hanya bisa diarsipkan)"
        else -> null
    }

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
            Icon(
                painter = painterResource(walletTypeIconRes(item.wallet.type)),
                contentDescription = item.wallet.type.label,
                tint = if (item.wallet.archived) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.wallet.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = item.wallet.type.label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = RupiahFormatter.format(item.balance),
                style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        if (statusNote != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = statusNote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            if (!item.wallet.archived && canQuickSchedule) {
                TextButton(onClick = onQuickSchedule) {
                    Text("Jadwalkan")
                }
            }
            TextButton(onClick = onEdit) {
                Text("Edit")
            }
            TextButton(onClick = onToggleArchive) {
                Text(if (item.wallet.archived) "Aktifkan" else "Arsipkan")
            }
            if (!item.isUsed && !item.hasAnySchedule) {
                TextButton(onClick = onDelete) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WalletEditorDialog(
    title: String,
    initialName: String,
    initialType: WalletType,
    showOpeningBalanceField: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirm: (name: String, type: WalletType, openingBalanceRaw: String) -> Unit,
) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var openingBalanceRaw by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Dompet") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                Text(
                    text = "Jenis Dompet",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    WalletType.entries.forEach { walletType ->
                        FilterChip(
                            selected = selectedType == walletType,
                            onClick = { selectedType = walletType },
                            shape = RoundedCornerShape(10.dp),
                            leadingIcon = {
                                Icon(
                                    painter = painterResource(walletTypeIconRes(walletType)),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                            label = { Text(walletType.label) },
                        )
                    }
                }

                if (showOpeningBalanceField) {
                    OutlinedTextField(
                        value = openingBalanceRaw,
                        onValueChange = { openingBalanceRaw = filterRupiahDigitsInput(it) },
                        label = { Text("Saldo Awal (opsional)") },
                        placeholder = { Text("Kosongkan jika tanpa saldo awal") },
                        prefix = { Text("Rp ") },
                        textStyle = MaterialTheme.typography.bodyLarge.tabularNumbers(),
                        visualTransformation = remember { RupiahVisualTransformation() },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, selectedType, openingBalanceRaw) }) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        },
    )
}
