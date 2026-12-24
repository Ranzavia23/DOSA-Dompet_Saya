package id.dosa.app.domain.repository

import id.dosa.app.backup.BackupSnapshot
import id.dosa.app.domain.model.Category
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.DailySummary
import id.dosa.app.domain.model.ScheduledTransfer
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.model.WalletBalance
import id.dosa.app.domain.model.WalletType
import kotlinx.coroutines.flow.Flow

interface TransactionRunner {
    suspend fun <R> runInTransaction(block: suspend () -> R): R
}

interface LedgerRepository {
    fun observeWallets(): Flow<List<Wallet>>
    fun observeWalletBalances(): Flow<List<WalletBalance>>
    fun observeCategories(): Flow<List<Category>>
    fun observeTransactions(): Flow<List<Transaction>>
    fun observeDailySummary(date: String): Flow<DailySummary>
    suspend fun getDailySummary(date: String): DailySummary

    suspend fun getWalletById(id: String): Wallet?
    suspend fun getCategoryById(id: String): Category?
    suspend fun getTransactionById(id: String): Transaction?

    suspend fun createWallet(
        name: String,
        type: WalletType,
        openingBalance: Long? = null,
        openingDate: String? = null,
    ): Wallet

    suspend fun updateWallet(id: String, name: String, type: WalletType)
    suspend fun setWalletArchived(id: String, archived: Boolean)
    suspend fun deleteWallet(id: String)
    suspend fun isWalletUsed(id: String): Boolean

    suspend fun createCategory(name: String, type: CategoryType): Category
    suspend fun updateCategory(id: String, name: String, type: CategoryType)
    suspend fun setCategoryArchived(id: String, archived: Boolean)
    suspend fun deleteCategory(id: String)
    suspend fun isCategoryUsed(id: String): Boolean

    suspend fun addTransaction(transaction: Transaction)
    suspend fun updateTransaction(transaction: Transaction)
    suspend fun deleteTransaction(id: String)

    fun observeScheduledTransfers(): Flow<List<ScheduledTransfer>>
    suspend fun getScheduledTransferById(id: String): ScheduledTransfer?
    suspend fun createScheduledTransfer(schedule: ScheduledTransfer): ScheduledTransfer
    suspend fun updateScheduledTransfer(schedule: ScheduledTransfer)
    suspend fun setScheduledTransferActive(id: String, active: Boolean)
    suspend fun deleteScheduledTransfer(id: String)
    suspend fun countActiveScheduledTransfers(): Int

    suspend fun exportBackupSnapshot(): BackupSnapshot
    suspend fun restoreBackupSnapshot(snapshot: BackupSnapshot)
}
