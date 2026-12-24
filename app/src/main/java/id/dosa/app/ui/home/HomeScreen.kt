package id.dosa.app.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dosa.app.domain.logic.RupiahFormatter
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.WalletBalance
import id.dosa.app.ui.components.ConfirmActionDialog
import id.dosa.app.ui.components.SelectorDropdown
import id.dosa.app.ui.components.filterRupiahDigitsInput
import id.dosa.app.ui.theme.LocalDosaColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onOpenFullTransactionForm: () -> Unit,
    onEditTransaction: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showQuickAdd by remember { mutableStateOf(false) }
    var showArchivedWallets by remember { mutableStateOf(false) }
    var pendingDeleteTx by remember { mutableStateOf<TransactionListItem?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshTodayDate()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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
            TopAppBar(
                title = { Text("DOSA") },
                actions = {
                    TextButton(onClick = onOpenFullTransactionForm) {
                        Text("+ Lengkap")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    viewModel.clearQuickAddError()
                    showQuickAdd = true
                },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Catat Cepat") },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 96.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "summary_card") {
                TotalAndTodayCard(
                    totalBalance = state.totalBalance,
                    archivedNonZeroBalance = state.archivedNonZeroBalanceTotal,
                    todayDate = state.todayDate,
                    todayIncome = state.todaySummary.income,
                    todayExpense = state.todaySummary.expense,
                )
            }

            item(key = "wallets_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Saldo Dompet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (state.archivedWalletBalances.isNotEmpty()) {
                        TextButton(onClick = { showArchivedWallets = !showArchivedWallets }) {
                            Text(if (showArchivedWallets) "Sembunyikan arsip" else "Lihat arsip (${state.archivedWalletBalances.size})")
                        }
                    }
                }
            }

            if (state.activeWalletBalances.isEmpty()) {
                item(key = "no_active_wallets") {
                    Text(
                        text = "Belum ada dompet aktif. Tambah dompet melalui tab Dompet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(state.activeWalletBalances, key = { "wallet_${it.wallet.id}" }) { item ->
                    WalletBalanceRowCard(item)
                }
            }

            if (showArchivedWallets) {
                items(state.archivedWalletBalances, key = { "archived_wallet_${it.wallet.id}" }) { item ->
                    WalletBalanceRowCard(item)
                }
            }

            item(key = "history_header") {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Riwayat Transaksi",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (state.history.isEmpty()) {
                item(key = "empty_history") {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        ),
                    ) {
                        Text(
                            text = "Belum ada transaksi. Tekan \"Catat Cepat\" untuk mulai mencatat.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                val grouped = state.history.groupBy { it.transaction.date }
                grouped.forEach { (date, txs) ->
                    item(key = "date_$date") {
                        Text(
                            text = date,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    items(txs, key = { "tx_${it.transaction.id}" }) { item ->
                        TransactionHistoryRow(
                            item = item,
                            onClick = { onEditTransaction(item.transaction.id) },
                            onDeleteClick = { pendingDeleteTx = item },
                        )
                    }
                }
            }
        }
    }

    if (showQuickAdd) {
        QuickAddSheet(
            state = state,
            onDismiss = {
                viewModel.clearQuickAddError()
                showQuickAdd = false
            },
            onOpenFullForm = {
                viewModel.clearQuickAddError()
                showQuickAdd = false
                onOpenFullTransactionForm()
            },
            onSubmit = { type, amountRaw, walletId, categoryId ->
                viewModel.submitQuickAdd(
                    type = type,
                    amountRaw = amountRaw,
                    walletId = walletId,
                    categoryId = categoryId,
                    onSuccess = { showQuickAdd = false },
                )
            },
        )
    }

    val toDelete = pendingDeleteTx
    if (toDelete != null) {
        ConfirmActionDialog(
            title = "Hapus transaksi?",
            message = "Transaksi ini akan dihapus dan saldo dompet akan dihitung ulang.",
            confirmText = "Hapus",
            isDestructive = true,
            onConfirm = {
                viewModel.deleteTransaction(toDelete.transaction.id)
                pendingDeleteTx = null
            },
            onDismiss = { pendingDeleteTx = null },
        )
    }
}

@Composable
private fun TotalAndTodayCard(
    totalBalance: Long,
    archivedNonZeroBalance: Long,
    todayDate: String,
    todayIncome: Long,
    todayExpense: Long,
) {
    val semantic = LocalDosaColors.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Total Saldo",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = RupiahFormatter.format(totalBalance),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            if (archivedNonZeroBalance != 0L) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Termasuk dompet arsip: ${RupiahFormatter.format(archivedNonZeroBalance)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f),
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "Hari ini ($todayDate)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pemasukan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                    Text(
                        text = RupiahFormatter.format(todayIncome),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = semantic.income,
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pengeluaran",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                    Text(
                        text = RupiahFormatter.format(todayExpense),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = semantic.expense,
                    )
                }
            }
        }
    }
}

@Composable
private fun WalletBalanceRowCard(item: WalletBalance) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (item.wallet.archived) "${item.wallet.name} (Arsip)" else item.wallet.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun TransactionHistoryRow(
    item: TransactionListItem,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val tx = item.transaction
    val semantic = LocalDosaColors.current
    val title = when (tx.type) {
        TransactionType.INCOME, TransactionType.EXPENSE -> item.categoryName ?: tx.type.label
        TransactionType.TRANSFER -> "Transfer"
        TransactionType.OPENING -> "Saldo Awal"
        TransactionType.ADJUSTMENT -> "Penyesuaian"
    }
    val walletDetail = if (tx.type == TransactionType.TRANSFER) {
        "${item.walletName} → ${item.toWalletName ?: "Dompet"}"
    } else {
        item.walletName
    }
    val amountText = formatTransactionAmount(tx)
    val amountColor = when (tx.type) {
        TransactionType.INCOME -> semantic.income
        TransactionType.EXPENSE -> semantic.expense
        TransactionType.TRANSFER -> semantic.transfer
        TransactionType.OPENING -> semantic.neutral
        TransactionType.ADJUSTMENT -> if (tx.amount >= 0L) semantic.income else semantic.expense
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = walletDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (tx.type == TransactionType.TRANSFER && tx.fee > 0L) {
                    Text(
                        text = "Biaya admin: ${RupiahFormatter.format(tx.fee)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.expense,
                    )
                }
                if (!tx.note.isNullOrBlank()) {
                    Text(
                        text = tx.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = amountText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = amountColor,
            )
            IconButton(onClick = onDeleteClick) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Hapus transaksi",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun formatTransactionAmount(tx: Transaction): String = when (tx.type) {
    TransactionType.INCOME -> "+${RupiahFormatter.format(tx.amount)}"
    TransactionType.EXPENSE -> "-${RupiahFormatter.format(tx.amount)}"
    TransactionType.TRANSFER -> RupiahFormatter.format(tx.amount)
    TransactionType.OPENING -> RupiahFormatter.format(tx.amount)
    TransactionType.ADJUSTMENT -> RupiahFormatter.formatSigned(tx.amount)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickAddSheet(
    state: HomeUiState,
    onDismiss: () -> Unit,
    onOpenFullForm: () -> Unit,
    onSubmit: (TransactionType, String, String?, String?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var amountInput by remember { mutableStateOf("") }
    var selectedWalletId by remember(state.activeWallets) {
        mutableStateOf(state.activeWallets.firstOrNull()?.id)
    }

    val availableCategories = if (selectedType == TransactionType.INCOME) {
        state.activeIncomeCategories
    } else {
        state.activeExpenseCategories
    }
    var selectedCategoryId by remember(selectedType, availableCategories) {
        mutableStateOf(availableCategories.firstOrNull()?.id)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Catat Cepat",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(onClick = onOpenFullForm) {
                    Text("Form lengkap")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedType == TransactionType.EXPENSE,
                    onClick = { selectedType = TransactionType.EXPENSE },
                    label = { Text("Pengeluaran") },
                )
                FilterChip(
                    selected = selectedType == TransactionType.INCOME,
                    onClick = { selectedType = TransactionType.INCOME },
                    label = { Text("Pemasukan") },
                )
            }

            OutlinedTextField(
                value = amountInput,
                onValueChange = { amountInput = filterRupiahDigitsInput(it) },
                label = { Text("Nominal (Rp)") },
                placeholder = { Text("Contoh: 25000") },
                prefix = { Text("Rp ") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )

            SelectorDropdown(
                label = "Dompet",
                items = state.activeWallets,
                selectedItem = state.activeWallets.find { it.id == selectedWalletId },
                itemLabel = { "${it.name} (${it.type.label})" },
                onSelect = { selectedWalletId = it.id },
                placeholder = "Belum ada dompet aktif",
            )

            SelectorDropdown(
                label = "Kategori",
                items = availableCategories,
                selectedItem = availableCategories.find { it.id == selectedCategoryId },
                itemLabel = { it.name },
                onSelect = { selectedCategoryId = it.id },
                placeholder = "Belum ada kategori aktif",
            )

            if (state.quickAddError != null) {
                Text(
                    text = state.quickAddError,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Button(
                onClick = {
                    onSubmit(selectedType, amountInput, selectedWalletId, selectedCategoryId)
                },
                enabled = state.activeWallets.isNotEmpty() && availableCategories.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Simpan")
            }
        }
    }
}
