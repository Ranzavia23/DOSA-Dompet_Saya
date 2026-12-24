package id.dosa.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dosa.app.domain.logic.LedgerCalculator
import id.dosa.app.domain.logic.RupiahFormatter
import id.dosa.app.domain.model.Category
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.DailySummary
import id.dosa.app.domain.model.DomainValidationException
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.model.WalletBalance
import id.dosa.app.domain.repository.LedgerRepository
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TransactionListItem(
    val transaction: Transaction,
    val walletName: String,
    val toWalletName: String?,
    val categoryName: String?,
)

data class HomeUiState(
    val todayDate: String = LocalDate.now().toString(),
    val totalBalance: Long = 0L,
    val archivedNonZeroBalanceTotal: Long = 0L,
    val activeWalletBalances: List<WalletBalance> = emptyList(),
    val archivedWalletBalances: List<WalletBalance> = emptyList(),
    val activeWallets: List<Wallet> = emptyList(),
    val activeIncomeCategories: List<Category> = emptyList(),
    val activeExpenseCategories: List<Category> = emptyList(),
    val todaySummary: DailySummary = DailySummary(LocalDate.now().toString(), 0L, 0L),
    val history: List<TransactionListItem> = emptyList(),
    val quickAddError: String? = null,
    val actionMessage: String? = null,
)

class HomeViewModel(
    private val repository: LedgerRepository,
) : ViewModel() {

    private val todayDate = MutableStateFlow(LocalDate.now().toString())
    private val quickAddError = MutableStateFlow<String?>(null)
    private val actionMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observeWalletBalances(),
        repository.observeCategories(),
        repository.observeTransactions(),
        todayDate,
        combine(quickAddError, actionMessage) { err, msg -> err to msg },
    ) { walletBalances, categories, transactions, today, feedback ->
        val walletMap = walletBalances.associateBy { it.wallet.id }
        val categoryMap = categories.associateBy { it.id }

        val activeBalances = walletBalances.filter { !it.wallet.archived }
        val archivedBalances = walletBalances.filter { it.wallet.archived }
        val archivedNonZero = archivedBalances.filter { it.balance != 0L }.sumOf { it.balance }

        val historyItems = transactions.map { tx ->
            TransactionListItem(
                transaction = tx,
                walletName = walletMap[tx.walletId]?.wallet?.name ?: "Dompet",
                toWalletName = tx.toWalletId?.let { walletMap[it]?.wallet?.name ?: "Dompet" },
                categoryName = tx.categoryId?.let { categoryMap[it]?.name },
            )
        }

        HomeUiState(
            todayDate = today,
            totalBalance = LedgerCalculator.calculateTotalBalance(walletBalances),
            archivedNonZeroBalanceTotal = archivedNonZero,
            activeWalletBalances = activeBalances,
            archivedWalletBalances = archivedBalances,
            activeWallets = activeBalances.map { it.wallet },
            activeIncomeCategories = categories.filter { !it.archived && it.type == CategoryType.INCOME },
            activeExpenseCategories = categories.filter { !it.archived && it.type == CategoryType.EXPENSE },
            todaySummary = LedgerCalculator.calculateDailySummary(transactions, today),
            history = historyItems,
            quickAddError = feedback.first,
            actionMessage = feedback.second,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState(),
    )

    fun refreshTodayDate() {
        val current = LocalDate.now().toString()
        if (todayDate.value != current) {
            todayDate.value = current
        }
    }

    fun clearQuickAddError() {
        quickAddError.value = null
    }

    fun clearActionMessage() {
        actionMessage.value = null
    }

    fun submitQuickAdd(
        type: TransactionType,
        amountRaw: String,
        walletId: String?,
        categoryId: String?,
        onSuccess: () -> Unit,
    ) {
        val amount = RupiahFormatter.parseInput(amountRaw, allowNegative = false)
        if (amount == null || amount <= 0L) {
            quickAddError.value = "Masukkan nominal lebih dari 0"
            return
        }
        if (walletId == null) {
            quickAddError.value = "Pilih dompet terlebih dahulu"
            return
        }
        if (categoryId == null) {
            quickAddError.value = "Pilih kategori terlebih dahulu"
            return
        }

        viewModelScope.launch {
            try {
                val today = LocalDate.now().toString()
                todayDate.value = today
                repository.addTransaction(
                    Transaction(
                        id = UUID.randomUUID().toString(),
                        type = type,
                        walletId = walletId,
                        toWalletId = null,
                        categoryId = categoryId,
                        amount = amount,
                        fee = 0L,
                        date = today,
                        createdAt = System.currentTimeMillis(),
                        note = null,
                    ),
                )
                quickAddError.value = null
                actionMessage.value = "Transaksi dicatat"
                onSuccess()
            } catch (e: DomainValidationException) {
                quickAddError.value = e.message ?: "Data transaksi tidak valid"
            }
        }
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
                    HomeViewModel(repository) as T
            }
    }
}
