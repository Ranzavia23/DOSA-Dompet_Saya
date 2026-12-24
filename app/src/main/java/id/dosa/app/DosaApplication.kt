package id.dosa.app

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import id.dosa.app.backup.BackupCoordinator
import id.dosa.app.backup.BackupCrypto
import id.dosa.app.backup.BackupManager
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
import id.dosa.app.schedule.ScheduledTransferExecutor
import id.dosa.app.schedule.ScheduledTransferNotifier
import id.dosa.app.schedule.ScheduledTransferScheduler
import id.dosa.app.security.AppLockManager
import id.dosa.app.security.FileAppLockSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

class AppContainer(private val application: Application) {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val ledgerMutationMutex = Mutex()

    val appLockManager: AppLockManager = AppLockManager(
        settingsStore = FileAppLockSettingsStore(application),
    )

    val dailyRecapStateStore: DailyRecapStateStore = FileDailyRecapStateStore(application)
    val dailyRecapNotifier: DailyRecapNotifier = DailyRecapNotifier(application)
    val scheduledTransferNotifier: ScheduledTransferNotifier = ScheduledTransferNotifier(application)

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
            scheduledTransferDao = database.scheduledTransferDao(),
            transactionRunner = RoomTransactionRunner(database),
        )
    }

    val scheduledTransferExecutor: ScheduledTransferExecutor by lazy {
        ScheduledTransferExecutor(
            walletDao = database.walletDao(),
            transactionDao = database.transactionDao(),
            scheduledTransferDao = database.scheduledTransferDao(),
            transactionRunner = RoomTransactionRunner(database),
            eventNotifier = { event -> scheduledTransferNotifier.notify(event) },
            executionMutex = ledgerMutationMutex,
        )
    }

    val backupManager: BackupManager by lazy {
        BackupManager(
            repository = ledgerRepository,
            crypto = BackupCrypto(),
            mutationMutex = ledgerMutationMutex,
        )
    }

    val backupCoordinator: BackupCoordinator by lazy {
        BackupCoordinator(
            context = application,
            backupManager = backupManager,
            scope = applicationScope,
            onRestoreCompleted = {
                syncScheduledTransferWork()
                val recapState = dailyRecapStateStore.load()
                if (recapState.enabled) {
                    DailyRecapScheduler.scheduleNext(application, recapState)
                }
            },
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

    suspend fun syncScheduledTransferWork() {
        val activeCount = ledgerRepository.countActiveScheduledTransfers()
        if (activeCount > 0) {
            ScheduledTransferScheduler.scheduleNext(application)
        } else {
            ScheduledTransferScheduler.cancelAll(application)
        }
    }

    fun triggerScheduledTransferProcessing() {
        applicationScope.launch {
            runCatching {
                scheduledTransferExecutor.processDueSchedules()
                syncScheduledTransferWork()
            }
        }
    }
}

class DosaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.dailyRecapNotifier.ensureChannel()
        container.scheduledTransferNotifier.ensureChannel()
        val initialRecap = container.dailyRecapStateStore.load()
        if (initialRecap.enabled) {
            DailyRecapScheduler.scheduleNext(this, initialRecap)
        }
        container.triggerScheduledTransferProcessing()
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    container.appLockManager.onAppForegrounded()
                    container.triggerScheduledTransferProcessing()
                }

                override fun onStop(owner: LifecycleOwner) {
                    container.appLockManager.onAppBackgrounded()
                }
            },
        )
    }
}
