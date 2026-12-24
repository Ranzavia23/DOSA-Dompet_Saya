package id.dosa.app.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.dosa.app.domain.logic.RupiahFormatter
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.ui.components.ConfirmActionDialog
import id.dosa.app.ui.components.EmptyStateSection
import id.dosa.app.ui.components.LedgerSurfaceGroup
import id.dosa.app.ui.theme.LocalDosaColors
import id.dosa.app.ui.theme.tabularNumbers

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    onAddTransaction: () -> Unit,
    onEditTransaction: (String) -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingDeleteTx by remember { mutableStateOf<HistoryTransactionItem?>(null) }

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
                        text = "Riwayat",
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
                onClick = onAddTransaction,
                shape = RoundedCornerShape(14.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(Icons.Default.Add, contentDescription = "Tambah transaksi")
            }
        },
    ) { innerPadding ->
        val groupedByDate = remember(state.items) {
            state.items.groupBy { it.transaction.date }.entries.toList()
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "filter_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HistoryFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = state.selectedFilter == filter,
                            onClick = { viewModel.selectFilter(filter) },
                            shape = RoundedCornerShape(10.dp),
                            label = { Text(filter.label) },
                        )
                    }
                }
            }

            if (state.items.isEmpty()) {
                item(key = "empty_history") {
                    if (state.totalTransactionCount == 0) {
                        EmptyStateSection(
                            title = "Belum ada riwayat transaksi",
                            description = "Setiap pemasukan, pengeluaran, transfer, atau penyesuaian yang kamu catat akan tersusun kronologis di sini.",
                            actionLabel = "Catat Transaksi",
                            onAction = onAddTransaction,
                        )
                    } else {
                        EmptyStateSection(
                            title = "Tidak ada transaksi di filter ini",
                            description = "Belum ada transaksi bertipe ${state.selectedFilter.label.lowercase()}.",
                            actionLabel = "Tampilkan Semua",
                            onAction = { viewModel.selectFilter(HistoryFilter.ALL) },
                        )
                    }
                }
            } else {
                groupedByDate.forEach { (date, txs) ->
                    item(key = "date_group_$date") {
                        DateTransactionGroup(
                            date = date,
                            items = txs,
                            onEditTransaction = onEditTransaction,
                            onDeleteRequest = { pendingDeleteTx = it },
                        )
                    }
                }
            }
        }
    }

    val toDelete = pendingDeleteTx
    if (toDelete != null) {
        ConfirmActionDialog(
            title = "Hapus transaksi?",
            message = "Transaksi ini akan dihapus permanen dan saldo dompet akan dihitung ulang.",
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
private fun DateTransactionGroup(
    date: String,
    items: List<HistoryTransactionItem>,
    onEditTransaction: (String) -> Unit,
    onDeleteRequest: (HistoryTransactionItem) -> Unit,
) {
    val extended = LocalDosaColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = date,
            style = MaterialTheme.typography.labelLarge.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(6.dp))
        LedgerSurfaceGroup {
            items.forEachIndexed { index, item ->
                HistoryTransactionRow(
                    item = item,
                    onClick = { onEditTransaction(item.transaction.id) },
                    onDeleteClick = { onDeleteRequest(item) },
                )
                if (index < items.lastIndex) {
                    HorizontalDivider(
                        color = extended.hairline,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryTransactionRow(
    item: HistoryTransactionItem,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val tx = item.transaction
    val extended = LocalDosaColors.current
    val title = when (tx.type) {
        TransactionType.INCOME, TransactionType.EXPENSE -> item.categoryName ?: tx.type.label
        TransactionType.TRANSFER -> "Transfer"
        TransactionType.OPENING -> "Saldo Awal"
        TransactionType.ADJUSTMENT -> "Penyesuaian"
    }
    val walletDetail = if (tx.type == TransactionType.TRANSFER) {
        "${item.walletName} ke ${item.toWalletName ?: "Dompet"}"
    } else {
        item.walletName
    }
    val amountText = formatTransactionAmount(tx)
    val amountColor = when (tx.type) {
        TransactionType.INCOME -> extended.income
        TransactionType.EXPENSE -> extended.expense
        TransactionType.TRANSFER -> extended.transfer
        TransactionType.OPENING -> extended.neutral
        TransactionType.ADJUSTMENT -> if (tx.amount >= 0L) extended.income else extended.expense
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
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
                    style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                    color = extended.expense,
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
            style = MaterialTheme.typography.titleSmall.tabularNumbers(),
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

private fun formatTransactionAmount(tx: Transaction): String = when (tx.type) {
    TransactionType.INCOME -> "+${RupiahFormatter.format(tx.amount)}"
    TransactionType.EXPENSE -> "-${RupiahFormatter.format(tx.amount)}"
    TransactionType.TRANSFER -> RupiahFormatter.format(tx.amount)
    TransactionType.OPENING -> RupiahFormatter.format(tx.amount)
    TransactionType.ADJUSTMENT -> RupiahFormatter.formatSigned(tx.amount)
}
