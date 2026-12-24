package id.dosa.app

import android.app.Application
import id.dosa.app.data.local.DosaDatabase
import id.dosa.app.data.local.RoomTransactionRunner
import id.dosa.app.data.repository.RoomLedgerRepository
import id.dosa.app.domain.repository.LedgerRepository

class AppContainer(application: Application) {
    private val database: DosaDatabase = DosaDatabase.create(application)

    val ledgerRepository: LedgerRepository = RoomLedgerRepository(
        walletDao = database.walletDao(),
        categoryDao = database.categoryDao(),
        transactionDao = database.transactionDao(),
        transactionRunner = RoomTransactionRunner(database),
    )
}

class DosaApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
