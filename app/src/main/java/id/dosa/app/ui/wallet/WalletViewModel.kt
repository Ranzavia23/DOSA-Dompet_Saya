package id.dosa.app.ui.wallet

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dosa.app.domain.logic.RupiahFormatter
import id.dosa.app.domain.model.DomainValidationException
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.model.WalletType
import id.dosa.app.domain.repository.LedgerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WalletItemUi(
    val wallet: Wallet,
    val balance: Long,
    val isUsed: Boolean,
    val hasActiveSchedule: Boolean = false,
    val hasAnySchedule: Boolean = false,
)

data class WalletListUiState(
    val activeWallets: List<WalletItemUi> = emptyList(),
    val archivedWallets: List<WalletItemUi> = emptyList(),
    val activeScheduleCount: Int = 0,
    val totalScheduleCount: Int = 0,
    val formError: String? = null,
    val actionMessage: String? = null,
)

class WalletViewModel(
    private val repository: LedgerRepository,
) : ViewModel() {

    private val formError = MutableStateFlow<String?>(null)
    private val actionMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<WalletListUiState> = combine(
        repository.observeWalletBalances(),
        repository.observeTransactions(),
        repository.observeScheduledTransfers(),
        formError,
        actionMessage,
    ) { balances, transactions, schedules, err, msg ->
        val usedWalletIds = buildSet {
            for (tx in transactions) {
                add(tx.walletId)
                tx.toWalletId?.let { add(it) }
            }
        }
        val activeScheduleWalletIds = buildSet {
            for (schedule in schedules) {
                if (schedule.active) {
                    add(schedule.fromWalletId)
                    add(schedule.toWalletId)
                }
            }
        }
        val anyScheduleWalletIds = buildSet {
            for (schedule in schedules) {
                add(schedule.fromWalletId)
                add(schedule.toWalletId)
            }
        }
        val items = balances.map { item ->
            WalletItemUi(
                wallet = item.wallet,
                balance = item.balance,
                isUsed = item.wallet.id in usedWalletIds,
                hasActiveSchedule = item.wallet.id in activeScheduleWalletIds,
                hasAnySchedule = item.wallet.id in anyScheduleWalletIds,
            )
        }
        WalletListUiState(
            activeWallets = items.filter { !it.wallet.archived },
            archivedWallets = items.filter { it.wallet.archived },
            activeScheduleCount = schedules.count { it.active },
            totalScheduleCount = schedules.size,
            formError = err,
            actionMessage = msg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = WalletListUiState(),
    )

    fun clearFormError() {
        formError.value = null
    }

    fun clearActionMessage() {
        actionMessage.value = null
    }

    fun createWallet(
        name: String,
        type: WalletType,
        openingBalanceRaw: String,
        onSuccess: () -> Unit,
    ) {
        val trimmedOpening = openingBalanceRaw.trim()
        val openingBalance = if (trimmedOpening.isEmpty()) {
            null
        } else {
            RupiahFormatter.parseInput(trimmedOpening, allowNegative = false) ?: run {
                formError.value = "Saldo awal harus berupa angka >= 0"
                return
            }
        }

        viewModelScope.launch {
            try {
                repository.createWallet(
                    name = name,
                    type = type,
                    openingBalance = openingBalance,
                )
                formError.value = null
                actionMessage.value = "Dompet ditambahkan"
                onSuccess()
            } catch (e: DomainValidationException) {
                formError.value = e.message ?: "Gagal menambahkan dompet"
            }
        }
    }

    fun updateWallet(
        id: String,
        name: String,
        type: WalletType,
        onSuccess: () -> Unit,
    ) {
        viewModelScope.launch {
            try {
                repository.updateWallet(id = id, name = name, type = type)
                formError.value = null
                actionMessage.value = "Dompet diperbarui"
                onSuccess()
            } catch (e: DomainValidationException) {
                formError.value = e.message ?: "Gagal memperbarui dompet"
            }
        }
    }

    fun setArchived(id: String, archived: Boolean) {
        viewModelScope.launch {
            try {
                repository.setWalletArchived(id = id, archived = archived)
                actionMessage.value = if (archived) "Dompet diarsipkan" else "Dompet diaktifkan kembali"
            } catch (e: DomainValidationException) {
                actionMessage.value = e.message ?: "Gagal mengubah status dompet"
            }
        }
    }

    fun deleteWallet(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteWallet(id)
                actionMessage.value = "Dompet dihapus"
            } catch (e: DomainValidationException) {
                actionMessage.value = e.message ?: "Dompet tidak dapat dihapus"
            }
        }
    }

    companion object {
        fun factory(repository: LedgerRepository): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    WalletViewModel(repository) as T
            }
    }
}
