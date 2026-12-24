package id.dosa.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.repository.LedgerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HistoryFilter(val label: String) {
    ALL("Semua"),
    EXPENSE("Pengeluaran"),
    INCOME("Pemasukan"),
    TRANSFER("Transfer"),
    OTHER("Lainnya"),
}

data class HistoryTransactionItem(
    val transaction: Transaction,
    val walletName: String,
    val toWalletName: String?,
    val categoryName: String?,
)

data class HistoryUiState(
    val selectedFilter: HistoryFilter = HistoryFilter.ALL,
    val totalTransactionCount: Int = 0,
    val items: List<HistoryTransactionItem> = emptyList(),
    val actionMessage: String? = null,
)

class HistoryViewModel(
    private val repository: LedgerRepository,
) : ViewModel() {

    private val selectedFilter = MutableStateFlow(HistoryFilter.ALL)
    private val actionMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HistoryUiState> = combine(
        repository.observeWallets(),
        repository.observeCategories(),
        repository.observeTransactions(),
        selectedFilter,
        actionMessage,
    ) { wallets, categories, transactions, filter, message ->
        val walletMap = wallets.associateBy { it.id }
        val categoryMap = categories.associateBy { it.id }

        val filtered = transactions.filter { tx ->
            when (filter) {
                HistoryFilter.ALL -> true
                HistoryFilter.EXPENSE -> tx.type == TransactionType.EXPENSE
                HistoryFilter.INCOME -> tx.type == TransactionType.INCOME
                HistoryFilter.TRANSFER -> tx.type == TransactionType.TRANSFER
                HistoryFilter.OTHER ->
                    tx.type == TransactionType.OPENING || tx.type == TransactionType.ADJUSTMENT
            }
        }

        val items = filtered.map { tx ->
            HistoryTransactionItem(
                transaction = tx,
                walletName = walletMap[tx.walletId]?.name ?: "Dompet",
                toWalletName = tx.toWalletId?.let { walletMap[it]?.name ?: "Dompet" },
                categoryName = tx.categoryId?.let { categoryMap[it]?.name },
            )
        }

        HistoryUiState(
            selectedFilter = filter,
            totalTransactionCount = transactions.size,
            items = items,
            actionMessage = message,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HistoryUiState(),
    )

    fun selectFilter(filter: HistoryFilter) {
        selectedFilter.value = filter
    }

    fun clearActionMessage() {
        actionMessage.value = null
    }

    fun deleteTransaction(id: String) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
            actionMessage.value = "Transaksi dihapus"
        }
    }

    companion object {
        fun factory(repository: LedgerRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    HistoryViewModel(repository) as T
            }
    }
}
