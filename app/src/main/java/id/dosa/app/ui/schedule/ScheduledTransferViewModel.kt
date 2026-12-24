package id.dosa.app.ui.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import id.dosa.app.domain.model.DomainValidationException
import id.dosa.app.domain.model.ScheduledTransfer
import id.dosa.app.domain.repository.LedgerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ScheduledTransferItemUi(
    val schedule: ScheduledTransfer,
    val fromWalletName: String,
    val toWalletName: String,
    val hasArchivedWallet: Boolean,
)

data class ScheduledTransferListUiState(
    val isLoading: Boolean = true,
    val activeItems: List<ScheduledTransferItemUi> = emptyList(),
    val pausedItems: List<ScheduledTransferItemUi> = emptyList(),
    val activeWalletCount: Int = 0,
    val actionMessage: String? = null,
)

class ScheduledTransferViewModel(
    private val repository: LedgerRepository,
    private val onSchedulesChanged: () -> Unit,
) : ViewModel() {

    private val actionMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ScheduledTransferListUiState> = combine(
        repository.observeScheduledTransfers(),
        repository.observeWallets(),
        actionMessage,
    ) { schedules, wallets, msg ->
        val walletById = wallets.associateBy { it.id }
        val activeWalletCount = wallets.count { !it.archived }
        val mapped = schedules.map { schedule ->
            val fromWallet = walletById[schedule.fromWalletId]
            val toWallet = walletById[schedule.toWalletId]
            ScheduledTransferItemUi(
                schedule = schedule,
                fromWalletName = fromWallet?.name ?: "Dompet tidak ditemukan",
                toWalletName = toWallet?.name ?: "Dompet tidak ditemukan",
                hasArchivedWallet = (fromWallet?.archived == true) || (toWallet?.archived == true),
            )
        }
        ScheduledTransferListUiState(
            isLoading = false,
            activeItems = mapped.filter { it.schedule.active },
            pausedItems = mapped.filter { !it.schedule.active },
            activeWalletCount = activeWalletCount,
            actionMessage = msg,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ScheduledTransferListUiState(),
    )

    fun clearActionMessage() {
        actionMessage.value = null
    }

    fun setActive(id: String, active: Boolean) {
        viewModelScope.launch {
            try {
                repository.setScheduledTransferActive(id, active)
                onSchedulesChanged()
                actionMessage.value = if (active) {
                    "Jadwal transfer diaktifkan"
                } else {
                    "Jadwal transfer dijeda"
                }
            } catch (e: DomainValidationException) {
                actionMessage.value = e.message ?: "Gagal mengubah status jadwal"
            }
        }
    }

    fun deleteSchedule(id: String) {
        viewModelScope.launch {
            try {
                repository.deleteScheduledTransfer(id)
                onSchedulesChanged()
                actionMessage.value = "Jadwal transfer dihapus"
            } catch (e: DomainValidationException) {
                actionMessage.value = e.message ?: "Gagal menghapus jadwal"
            }
        }
    }

    companion object {
        fun factory(
            repository: LedgerRepository,
            onSchedulesChanged: () -> Unit,
        ): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                    ScheduledTransferViewModel(repository, onSchedulesChanged) as T
            }
    }
}
