package id.dosa.app.ui.transaction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dosa.app.domain.logic.RupiahFormatter
import id.dosa.app.domain.model.Category
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.DomainValidationException
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.repository.LedgerRepository
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TransactionFormUiState(
    val isEditMode: Boolean = false,
    val isLoading: Boolean = true,
    val type: TransactionType = TransactionType.EXPENSE,
    val walletId: String? = null,
    val toWalletId: String? = null,
    val categoryId: String? = null,
    val amountInput: String = "",
    val adjustmentNegative: Boolean = false,
    val feeInput: String = "",
    val dateInput: String = LocalDate.now().toString(),
    val noteInput: String = "",
    val availableWallets: List<Wallet> = emptyList(),
    val availableToWallets: List<Wallet> = emptyList(),
    val availableCategories: List<Category> = emptyList(),
    val errorMessage: String? = null,
    val isSaved: Boolean = false,
    val isDeleted: Boolean = false,
)

class TransactionFormViewModel(
    private val repository: LedgerRepository,
    private val transactionId: String?,
) : ViewModel() {

    private var allWallets: List<Wallet> = emptyList()
    private var allCategories: List<Category> = emptyList()
    private var existingTransaction: Transaction? = null
    private var initializedFromExisting = false

    private val _uiState = MutableStateFlow(
        TransactionFormUiState(
            isEditMode = transactionId != null,
            isLoading = true,
        ),
    )
    val uiState: StateFlow<TransactionFormUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            if (transactionId != null) {
                existingTransaction = repository.getTransactionById(transactionId)
            }
            combine(
                repository.observeWallets(),
                repository.observeCategories(),
            ) { wallets, categories ->
                wallets to categories
            }.collect { (wallets, categories) ->
                allWallets = wallets
                allCategories = categories
                recomputeOptions()
            }
        }
    }

    private fun recomputeOptions() {
        _uiState.update { current ->
            val base = if (!initializedFromExisting) {
                initializedFromExisting = true
                val existing = existingTransaction
                if (existing != null) {
                    current.copy(
                        isEditMode = true,
                        isLoading = false,
                        type = existing.type,
                        walletId = existing.walletId,
                        toWalletId = existing.toWalletId,
                        categoryId = existing.categoryId,
                        amountInput = if (existing.type == TransactionType.ADJUSTMENT && existing.amount < 0L) {
                            existing.amount.toString().removePrefix("-")
                        } else {
                            existing.amount.toString()
                        },
                        adjustmentNegative = existing.type == TransactionType.ADJUSTMENT && existing.amount < 0L,
                        feeInput = if (existing.fee > 0L) existing.fee.toString() else "",
                        dateInput = existing.date,
                        noteInput = existing.note.orEmpty(),
                    )
                } else {
                    current.copy(isLoading = false)
                }
            } else {
                current.copy(isLoading = false)
            }
            applySelectableOptions(base)
        }
    }

    private fun applySelectableOptions(state: TransactionFormUiState): TransactionFormUiState {
        val preservedWalletId = existingTransaction?.walletId
        val preservedToWalletId = existingTransaction?.toWalletId
        val preservedCategoryId = existingTransaction?.categoryId

        val selectableWallets = allWallets.filter { !it.archived || it.id == preservedWalletId }
        val chosenWalletId = state.walletId?.takeIf { id -> selectableWallets.any { it.id == id } }
            ?: selectableWallets.firstOrNull()?.id

        val selectableToWallets = allWallets.filter { wallet ->
            wallet.id != chosenWalletId && (!wallet.archived || wallet.id == preservedToWalletId)
        }
        val chosenToWalletId = if (state.type == TransactionType.TRANSFER) {
            state.toWalletId?.takeIf { id -> selectableToWallets.any { it.id == id } }
                ?: selectableToWallets.firstOrNull()?.id
        } else {
            null
        }

        val expectedCategoryType = when (state.type) {
            TransactionType.INCOME -> CategoryType.INCOME
            TransactionType.EXPENSE -> CategoryType.EXPENSE
            else -> null
        }
        val selectableCategories = if (expectedCategoryType != null) {
            allCategories.filter { cat ->
                cat.type == expectedCategoryType && (!cat.archived || cat.id == preservedCategoryId)
            }
        } else {
            emptyList()
        }
        val chosenCategoryId = if (expectedCategoryType != null) {
            state.categoryId?.takeIf { id -> selectableCategories.any { it.id == id } }
                ?: selectableCategories.firstOrNull()?.id
        } else {
            null
        }

        return state.copy(
            walletId = chosenWalletId,
            toWalletId = chosenToWalletId,
            categoryId = chosenCategoryId,
            availableWallets = selectableWallets,
            availableToWallets = selectableToWallets,
            availableCategories = selectableCategories,
        )
    }

    fun onTypeChange(type: TransactionType) {
        _uiState.update { current ->
            applySelectableOptions(
                current.copy(
                    type = type,
                    feeInput = if (type == TransactionType.TRANSFER) current.feeInput else "",
                    errorMessage = null,
                ),
            )
        }
    }

    fun onWalletChange(walletId: String) {
        _uiState.update { current ->
            applySelectableOptions(current.copy(walletId = walletId, errorMessage = null))
        }
    }

    fun onToWalletChange(toWalletId: String) {
        _uiState.update { it.copy(toWalletId = toWalletId, errorMessage = null) }
    }

    fun onCategoryChange(categoryId: String) {
        _uiState.update { it.copy(categoryId = categoryId, errorMessage = null) }
    }

    fun onAmountChange(raw: String) {
        _uiState.update { it.copy(amountInput = raw, errorMessage = null) }
    }

    fun onAdjustmentSignChange(isNegative: Boolean) {
        _uiState.update { it.copy(adjustmentNegative = isNegative, errorMessage = null) }
    }

    fun onFeeChange(raw: String) {
        _uiState.update { it.copy(feeInput = raw, errorMessage = null) }
    }

    fun onDateChange(date: String) {
        _uiState.update { it.copy(dateInput = date, errorMessage = null) }
    }

    fun onNoteChange(note: String) {
        _uiState.update { it.copy(noteInput = note, errorMessage = null) }
    }

    fun save() {
        val state = _uiState.value
        val walletId = state.walletId
        if (walletId == null) {
            _uiState.update { it.copy(errorMessage = "Pilih dompet terlebih dahulu") }
            return
        }

        val parsedMagnitude = RupiahFormatter.parseInput(state.amountInput, allowNegative = false)
        if (parsedMagnitude == null) {
            _uiState.update { it.copy(errorMessage = "Masukkan nominal angka yang valid") }
            return
        }
        val finalAmount = if (state.type == TransactionType.ADJUSTMENT && state.adjustmentNegative) {
            -parsedMagnitude
        } else {
            parsedMagnitude
        }

        val finalFee = if (state.type == TransactionType.TRANSFER) {
            val feeText = state.feeInput.trim()
            if (feeText.isEmpty()) {
                0L
            } else {
                RupiahFormatter.parseInput(feeText, allowNegative = false) ?: run {
                    _uiState.update { it.copy(errorMessage = "Biaya admin tidak valid") }
                    return
                }
            }
        } else {
            0L
        }

        val tx = Transaction(
            id = existingTransaction?.id ?: UUID.randomUUID().toString(),
            type = state.type,
            walletId = walletId,
            toWalletId = if (state.type == TransactionType.TRANSFER) state.toWalletId else null,
            categoryId = if (state.type == TransactionType.INCOME || state.type == TransactionType.EXPENSE) {
                state.categoryId
            } else {
                null
            },
            amount = finalAmount,
            fee = finalFee,
            date = state.dateInput.trim(),
            createdAt = existingTransaction?.createdAt ?: System.currentTimeMillis(),
            note = state.noteInput.trim().ifBlank { null },
        )

        viewModelScope.launch {
            try {
                if (existingTransaction != null) {
                    repository.updateTransaction(tx)
                } else {
                    repository.addTransaction(tx)
                }
                _uiState.update { it.copy(isSaved = true, errorMessage = null) }
            } catch (e: DomainValidationException) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Data transaksi tidak valid") }
            }
        }
    }

    fun delete() {
        val id = existingTransaction?.id ?: return
        viewModelScope.launch {
            repository.deleteTransaction(id)
            _uiState.update { it.copy(isDeleted = true) }
        }
    }

    companion object {
        fun factory(
            repository: LedgerRepository,
            transactionId: String?,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    TransactionFormViewModel(repository, transactionId) as T
            }
    }
}
