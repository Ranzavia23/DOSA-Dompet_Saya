package id.dosa.app.ui.wallet

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dosa.app.domain.logic.RupiahFormatter
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.model.WalletType
import id.dosa.app.ui.components.ConfirmActionDialog
import id.dosa.app.ui.components.filterRupiahDigitsInput

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletListScreen(
    viewModel: WalletViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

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
        topBar = {
            TopAppBar(title = { Text("Dompet") })
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    viewModel.clearFormError()
                    showCreateDialog = true
                },
            ) {
                Icon(Icons.Default.Add, contentDescription = "Tambah dompet")
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "active_header") {
                Text(
                    text = "Dompet Aktif",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (state.activeWallets.isEmpty()) {
                item(key = "no_active") {
                    Text(
                        text = "Belum ada dompet aktif. Tekan tombol + untuk menambah dompet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(state.activeWallets, key = { it.wallet.id }) { item ->
                    WalletManageCard(
                        item = item,
                        onEdit = {
                            viewModel.clearFormError()
                            editingWallet = item.wallet
                        },
                        onToggleArchive = { pendingArchiveItem = item },
                        onDelete = { pendingDeleteItem = item },
                    )
                }
            }

            if (state.archivedWallets.isNotEmpty()) {
                item(key = "archived_header") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Diarsipkan",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                items(state.archivedWallets, key = { it.wallet.id }) { item ->
                    WalletManageCard(
                        item = item,
                        onEdit = {
                            viewModel.clearFormError()
                            editingWallet = item.wallet
                        },
                        onToggleArchive = { viewModel.setArchived(item.wallet.id, archived = false) },
                        onDelete = { pendingDeleteItem = item },
                    )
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
private fun WalletManageCard(
    item: WalletItemUi,
    onEdit: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.wallet.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = item.wallet.type.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = RupiahFormatter.format(item.balance),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (item.isUsed) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Sudah dipakai transaksi (hanya bisa diarsipkan)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onEdit) {
                    Text("Edit")
                }
                TextButton(onClick = onToggleArchive) {
                    Text(if (item.wallet.archived) "Aktifkan" else "Arsipkan")
                }
                if (!item.isUsed) {
                    TextButton(onClick = onDelete) {
                        Text("Hapus", color = MaterialTheme.colorScheme.error)
                    }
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
                        singleLine = true,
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
