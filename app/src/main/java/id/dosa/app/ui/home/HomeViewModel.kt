package id.dosa.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dosa.app.domain.logic.LedgerCalculator
import id.dosa.app.domain.logic.RupiahFormatter
import id.dosa.app.domain.model.Category
import id.dosa.app.domain.model.CategoryBreakdown
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.ChartPeriod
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
    val categoryBreakdown: CategoryBreakdown = CategoryBreakdown(
        categoryType = CategoryType.EXPENSE,
        period = ChartPeriod.THIS_MONTH,
        total = 0L,
        items = emptyList(),
    ),
    val quickAddError: String? = null,
    val actionMessage: String? = null,
)

class HomeViewModel(
    private val repository: LedgerRepository,
) : ViewModel() {

    private val todayDate = MutableStateFlow(LocalDate.now().toString())
    private val chartType = MutableStateFlow(CategoryType.EXPENSE)
    private val chartPeriod = MutableStateFlow(ChartPeriod.THIS_MONTH)
    private val quickAddError = MutableStateFlow<String?>(null)
    private val actionMessage = MutableStateFlow<String?>(null)

    private val chartSelection = combine(chartType, chartPeriod, todayDate) { type, period, today ->
        Triple(type, period, today)
    }

    private val feedbackState = combine(quickAddError, actionMessage) { err, msg -> err to msg }

    val uiState: StateFlow<HomeUiState> = combine(
        repository.observeWalletBalances(),
        repository.observeCategories(),
        repository.observeTransactions(),
        chartSelection,
        feedbackState,
    ) { walletBalances, categories, transactions, chartSel, feedback ->
        val (selectedChartType, selectedChartPeriod, today) = chartSel
        val activeBalances = walletBalances.filter { !it.wallet.archived }
        val archivedBalances = walletBalances.filter { it.wallet.archived }
        val archivedNonZero = archivedBalances.filter { it.balance != 0L }.sumOf { it.balance }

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
            categoryBreakdown = LedgerCalculator.calculateCategoryBreakdown(
                transactions = transactions,
                categories = categories,
                categoryType = selectedChartType,
                period = selectedChartPeriod,
                todayDate = today,
            ),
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

    fun selectChartType(type: CategoryType) {
        chartType.value = type
    }

    fun selectChartPeriod(period: ChartPeriod) {
        chartPeriod.value = period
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

    fun submitQuickTransfer(
        amountRaw: String,
        feeRaw: String,
        fromWalletId: String?,
        toWalletId: String?,
        onSuccess: () -> Unit,
    ) {
        val amount = RupiahFormatter.parseInput(amountRaw, allowNegative = false)
        if (amount == null || amount <= 0L) {
            quickAddError.value = "Masukkan nominal transfer lebih dari 0"
            return
        }
        val feeText = feeRaw.trim()
        val fee = if (feeText.isEmpty()) {
            0L
        } else {
            RupiahFormatter.parseInput(feeText, allowNegative = false) ?: run {
                quickAddError.value = "Biaya admin tidak valid"
                return
            }
        }
        if (fromWalletId == null || toWalletId == null) {
            quickAddError.value = "Pilih dompet asal dan dompet tujuan"
            return
        }

        viewModelScope.launch {
            try {
                val today = LocalDate.now().toString()
                todayDate.value = today
                repository.addTransaction(
                    Transaction(
                        id = UUID.randomUUID().toString(),
                        type = TransactionType.TRANSFER,
                        walletId = fromWalletId,
                        toWalletId = toWalletId,
                        categoryId = null,
                        amount = amount,
                        fee = fee,
                        date = today,
                        createdAt = System.currentTimeMillis(),
                        note = null,
                    ),
                )
                quickAddError.value = null
                actionMessage.value = "Transfer dicatat"
                onSuccess()
            } catch (e: DomainValidationException) {
                quickAddError.value = e.message ?: "Data transfer tidak valid"
            }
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
