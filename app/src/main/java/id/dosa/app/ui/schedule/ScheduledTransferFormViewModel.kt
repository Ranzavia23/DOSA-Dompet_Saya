package id.dosa.app.ui.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dosa.app.domain.logic.RupiahFormatter
import id.dosa.app.domain.logic.TransactionValidator
import id.dosa.app.domain.model.DomainValidationException
import id.dosa.app.domain.model.ScheduleFrequency
import id.dosa.app.domain.model.ScheduledTransfer
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.repository.LedgerRepository
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScheduledTransferFormUiState(
    val isEditMode: Boolean = false,
    val isLoading: Boolean = true,
    val nameInput: String = "",
    val fromWalletId: String? = null,
    val toWalletId: String? = null,
    val amountInput: String = "",
    val feeInput: String = "",
    val frequency: ScheduleFrequency = ScheduleFrequency.MONTHLY,
    val nextRunDateInput: String = LocalDate.now().plusDays(1).toString(),
    val active: Boolean = true,
    val availableFromWallets: List<Wallet> = emptyList(),
    val availableToWallets: List<Wallet> = emptyList(),
    val activeWalletCount: Int = 0,
    val errorMessage: String? = null,
    val isSaved: Boolean = false,
    val isDeleted: Boolean = false,
)

class ScheduledTransferFormViewModel(
    private val repository: LedgerRepository,
    private val scheduleId: String?,
    private val initialFromWalletId: String?,
    private val initialToWalletId: String?,
    private val onSchedulesChanged: () -> Unit,
    private val todayProvider: () -> LocalDate = { LocalDate.now() },
) : ViewModel() {

    private var allWallets: List<Wallet> = emptyList()
    private var existingSchedule: ScheduledTransfer? = null
    private var initializedFromExisting = false

    private val _uiState = MutableStateFlow(
        ScheduledTransferFormUiState(
            isEditMode = scheduleId != null,
            isLoading = true,
            nextRunDateInput = todayProvider().plusDays(1).toString(),
        ),
    )
    val uiState: StateFlow<ScheduledTransferFormUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            if (scheduleId != null) {
                existingSchedule = repository.getScheduledTransferById(scheduleId)
            }
            repository.observeWallets().collect { wallets ->
                allWallets = wallets
                recomputeOptions()
            }
        }
    }

    private fun recomputeOptions() {
        _uiState.update { current ->
            val base = if (!initializedFromExisting) {
                initializedFromExisting = true
                val existing = existingSchedule
                if (existing != null) {
                    current.copy(
                        isEditMode = true,
                        isLoading = false,
                        nameInput = existing.name.orEmpty(),
                        fromWalletId = existing.fromWalletId,
                        toWalletId = existing.toWalletId,
                        amountInput = existing.amount.toString(),
                        feeInput = if (existing.fee > 0L) existing.fee.toString() else "",
                        frequency = existing.frequency,
                        nextRunDateInput = existing.nextRunDate,
                        active = existing.active,
                    )
                } else {
                    val activeWallets = allWallets.filter { !it.archived }
                    val prefilledFrom = when {
                        initialFromWalletId != null && activeWallets.any { it.id == initialFromWalletId } ->
                            initialFromWalletId

                        initialToWalletId != null && activeWallets.any { it.id == initialToWalletId } ->
                            activeWallets.firstOrNull { it.id != initialToWalletId }?.id

                        else -> activeWallets.firstOrNull()?.id
                    }
                    val prefilledTo = when {
                        initialToWalletId != null &&
                            initialToWalletId != prefilledFrom &&
                            activeWallets.any { it.id == initialToWalletId } ->
                            initialToWalletId

                        else -> activeWallets.firstOrNull { it.id != prefilledFrom }?.id
                    }
                    current.copy(
                        isEditMode = false,
                        isLoading = false,
                        fromWalletId = prefilledFrom,
                        toWalletId = prefilledTo,
                    )
                }
            } else {
                current.copy(isLoading = false)
            }
            applySelectableOptions(base)
        }
    }

    private fun applySelectableOptions(state: ScheduledTransferFormUiState): ScheduledTransferFormUiState {
        val activeCount = allWallets.count { !it.archived }
        val preserveFromId = existingSchedule?.takeIf { !state.active }?.fromWalletId
        val preserveToId = existingSchedule?.takeIf { !state.active }?.toWalletId

        val selectableFrom = allWallets.filter { !it.archived || it.id == preserveFromId }
        val chosenFrom = state.fromWalletId?.takeIf { id -> selectableFrom.any { it.id == id } }
            ?: selectableFrom.firstOrNull()?.id

        val selectableTo = allWallets.filter { wallet ->
            wallet.id != chosenFrom && (!wallet.archived || wallet.id == preserveToId)
        }
        val chosenTo = state.toWalletId?.takeIf { id -> selectableTo.any { it.id == id } }
            ?: selectableTo.firstOrNull()?.id

        return state.copy(
            fromWalletId = chosenFrom,
            toWalletId = chosenTo,
            availableFromWallets = selectableFrom,
            availableToWallets = selectableTo,
            activeWalletCount = activeCount,
        )
    }

    fun onNameChange(value: String) {
        _uiState.update { it.copy(nameInput = value, errorMessage = null) }
    }

    fun onFromWalletChange(walletId: String) {
        _uiState.update { current ->
            applySelectableOptions(current.copy(fromWalletId = walletId, errorMessage = null))
        }
    }

    fun onToWalletChange(walletId: String) {
        _uiState.update { it.copy(toWalletId = walletId, errorMessage = null) }
    }

    fun onAmountChange(raw: String) {
        _uiState.update { it.copy(amountInput = raw, errorMessage = null) }
    }

    fun onFeeChange(raw: String) {
        _uiState.update { it.copy(feeInput = raw, errorMessage = null) }
    }

    fun onFrequencyChange(frequency: ScheduleFrequency) {
        _uiState.update { it.copy(frequency = frequency, errorMessage = null) }
    }

    fun onDateChange(date: String) {
        _uiState.update { it.copy(nextRunDateInput = date, errorMessage = null) }
    }

    fun save() {
        val state = _uiState.value
        val fromId = state.fromWalletId
        val toId = state.toWalletId
        if (fromId == null || toId == null || fromId == toId) {
            _uiState.update { it.copy(errorMessage = "Pilih dua dompet aktif yang berbeda") }
            return
        }

        val amount = RupiahFormatter.parseInput(state.amountInput, allowNegative = false)
        if (amount == null || amount <= 0L) {
            _uiState.update { it.copy(errorMessage = "Masukkan nominal transfer lebih dari 0") }
            return
        }

        val feeRaw = state.feeInput.trim()
        val fee = if (feeRaw.isEmpty()) {
            0L
        } else {
            RupiahFormatter.parseInput(feeRaw, allowNegative = false) ?: run {
                _uiState.update { it.copy(errorMessage = "Biaya admin tidak valid") }
                return
            }
        }

        val dateStr = state.nextRunDateInput.trim()
        try {
            TransactionValidator.validateDate(dateStr)
        } catch (e: DomainValidationException) {
            _uiState.update { it.copy(errorMessage = e.message ?: "Tanggal tidak valid") }
            return
        }

        val parsedDate = LocalDate.parse(dateStr)
        val today = todayProvider()
        val dateChangedOnEdit = existingSchedule != null && dateStr != existingSchedule?.nextRunDate
        if ((!state.isEditMode || dateChangedOnEdit || state.active) && parsedDate.isBefore(today)) {
            _uiState.update {
                it.copy(errorMessage = "Tanggal jadwal tidak boleh sebelum hari ini")
            }
            return
        }

        val dayOfMonth = if (state.frequency == ScheduleFrequency.MONTHLY) {
            parsedDate.dayOfMonth
        } else {
            null
        }

        val schedule = ScheduledTransfer(
            id = existingSchedule?.id ?: UUID.randomUUID().toString(),
            name = state.nameInput.trim().ifBlank { null },
            fromWalletId = fromId,
            toWalletId = toId,
            amount = amount,
            fee = fee,
            frequency = state.frequency,
            nextRunDate = dateStr,
            dayOfMonth = dayOfMonth,
            active = existingSchedule?.active ?: true,
            lastExecutedDate = existingSchedule?.lastExecutedDate,
            createdAt = existingSchedule?.createdAt ?: System.currentTimeMillis(),
        )

        viewModelScope.launch {
            try {
                if (existingSchedule != null) {
                    repository.updateScheduledTransfer(schedule)
                } else {
                    repository.createScheduledTransfer(schedule)
                }
                onSchedulesChanged()
                _uiState.update { it.copy(isSaved = true, errorMessage = null) }
            } catch (e: DomainValidationException) {
                _uiState.update { it.copy(errorMessage = e.message ?: "Data jadwal tidak valid") }
            }
        }
    }

    fun delete() {
        val id = existingSchedule?.id ?: return
        viewModelScope.launch {
            repository.deleteScheduledTransfer(id)
            onSchedulesChanged()
            _uiState.update { it.copy(isDeleted = true) }
        }
    }

    companion object {
        fun factory(
            repository: LedgerRepository,
            scheduleId: String?,
            initialFromWalletId: String?,
            initialToWalletId: String?,
            onSchedulesChanged: () -> Unit,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ScheduledTransferFormViewModel(
                        repository = repository,
                        scheduleId = scheduleId,
                        initialFromWalletId = initialFromWalletId,
                        initialToWalletId = initialToWalletId,
                        onSchedulesChanged = onSchedulesChanged,
                    ) as T
            }
    }
}
