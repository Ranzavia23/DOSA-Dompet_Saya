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
import id.dosa.app.security.AppLockManager
import id.dosa.app.security.FileAppLockSettingsStore

class AppContainer(application: Application) {
    val appLockManager: AppLockManager = AppLockManager(
        settingsStore = FileAppLockSettingsStore(application),
    )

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
}

class DosaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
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
