package id.dosa.app

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import id.dosa.app.data.local.DosaDatabase
import id.dosa.app.data.local.RoomTransactionRunner
import id.dosa.app.data.repository.RoomLedgerRepository
import id.dosa.app.data.security.AndroidKeystoreAesGcmCipher
import id.dosa.app.data.security.DatabasePassphraseManager
import id.dosa.app.data.security.FileEncryptedBlobStore
import id.dosa.app.domain.repository.LedgerRepository
import id.dosa.app.recap.DailyRecapExecutor
import id.dosa.app.recap.DailyRecapNotifier
import id.dosa.app.recap.DailyRecapScheduler
import id.dosa.app.recap.DailyRecapState
import id.dosa.app.recap.DailyRecapStateStore
import id.dosa.app.recap.DailyRecapTargetDay
import id.dosa.app.recap.FileDailyRecapStateStore
import id.dosa.app.security.AppLockManager
import id.dosa.app.security.FileAppLockSettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppContainer(private val application: Application) {
    val appLockManager: AppLockManager = AppLockManager(
        settingsStore = FileAppLockSettingsStore(application),
    )

    val dailyRecapStateStore: DailyRecapStateStore = FileDailyRecapStateStore(application)
    val dailyRecapNotifier: DailyRecapNotifier = DailyRecapNotifier(application)

    private val _dailyRecapState = MutableStateFlow(dailyRecapStateStore.load())
    val dailyRecapState: StateFlow<DailyRecapState> = _dailyRecapState.asStateFlow()

    private val passphraseManager: DatabasePassphraseManager = DatabasePassphraseManager(
        cipher = AndroidKeystoreAesGcmCipher(),
        blobStore = FileEncryptedBlobStore(application),
    )

    private val database: DosaDatabase by lazy {
        DosaDatabase.create(
            context = application,
            passphraseManager = passphraseManager,
        )
    }

    val ledgerRepository: LedgerRepository by lazy {
        RoomLedgerRepository(
            walletDao = database.walletDao(),
            categoryDao = database.categoryDao(),
            transactionDao = database.transactionDao(),
            transactionRunner = RoomTransactionRunner(database),
        )
    }

    val dailyRecapExecutor: DailyRecapExecutor by lazy {
        DailyRecapExecutor(
            stateStore = dailyRecapStateStore,
            notificationSender = dailyRecapNotifier,
            summaryProvider = { date -> ledgerRepository.getDailySummary(date) },
        )
    }

    fun setDailyRecapEnabled(enabled: Boolean) {
        val updated = dailyRecapStateStore.load().copy(enabled = enabled)
        dailyRecapStateStore.save(updated)
        _dailyRecapState.value = updated
        if (enabled) {
            DailyRecapScheduler.scheduleNext(application, updated)
        } else {
            DailyRecapScheduler.cancelAll(application)
        }
    }

    fun updateDailyRecapSchedule(
        hour: Int,
        minute: Int,
        targetDay: DailyRecapTargetDay,
    ) {
        val updated = dailyRecapStateStore.load().copy(
            recapHour = hour.coerceIn(0, 23),
            recapMinute = minute.coerceIn(0, 59),
            targetDay = targetDay,
        )
        dailyRecapStateStore.save(updated)
        _dailyRecapState.value = updated
        DailyRecapScheduler.rescheduleForUpdatedSettings(application, updated)
    }

    fun refreshDailyRecapState() {
        _dailyRecapState.value = dailyRecapStateStore.load()
    }
}

class DosaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.dailyRecapNotifier.ensureChannel()
        val initialRecap = container.dailyRecapStateStore.load()
        if (initialRecap.enabled) {
            DailyRecapScheduler.scheduleNext(this, initialRecap)
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    container.appLockManager.onAppForegrounded()
                }

                override fun onStop(owner: LifecycleOwner) {
                    container.appLockManager.onAppBackgrounded()
                }
            },
        )
    }
}
