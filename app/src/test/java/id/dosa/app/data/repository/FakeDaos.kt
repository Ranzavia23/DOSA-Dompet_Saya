package id.dosa.app.data.repository

import id.dosa.app.data.local.dao.CategoryDao
import id.dosa.app.data.local.dao.ScheduledTransferDao
import id.dosa.app.data.local.dao.TransactionDao
import id.dosa.app.data.local.dao.WalletDao
import id.dosa.app.data.local.entity.CategoryEntity
import id.dosa.app.data.local.entity.ScheduledTransferEntity
import id.dosa.app.data.local.entity.TransactionEntity
import id.dosa.app.data.local.entity.WalletEntity
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.repository.TransactionRunner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeTransactionRunner : TransactionRunner {
    var transactionCount: Int = 0
        private set

    override suspend fun <R> runInTransaction(block: suspend () -> R): R {
        transactionCount += 1
        return block()
    }
}

class FakeWalletDao : WalletDao {
    private val items = MutableStateFlow<List<WalletEntity>>(emptyList())

    override fun observeAll(): Flow<List<WalletEntity>> = items.map { list ->
        list.sortedWith(compareBy<WalletEntity> { it.archived }.thenBy { it.name.lowercase() })
    }

    override suspend fun getAll(): List<WalletEntity> =
        items.value.sortedWith(compareBy<WalletEntity> { it.archived }.thenBy { it.name.lowercase() })

    override suspend fun getById(id: String): WalletEntity? = items.value.find { it.id == id }

    override suspend fun insert(wallet: WalletEntity) {
        require(items.value.none { it.id == wallet.id }) { "Duplicate wallet id" }
        items.value = items.value + wallet
    }

    override suspend fun insertAll(wallets: List<WalletEntity>) {
        val existingIds = items.value.map { it.id }.toSet()
        items.value = items.value + wallets.filterNot { it.id in existingIds }
    }

    override suspend fun insertAllStrict(wallets: List<WalletEntity>) {
        val currentIds = items.value.map { it.id }.toMutableSet()
        for (wallet in wallets) {
            require(currentIds.add(wallet.id)) { "Duplicate wallet id" }
        }
        items.value = items.value + wallets
    }

    override suspend fun update(wallet: WalletEntity) {
        items.value = items.value.map { if (it.id == wallet.id) wallet else it }
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        items.value = items.value.map { if (it.id == id) it.copy(archived = archived) else it }
    }

    override suspend fun deleteById(id: String) {
        items.value = items.value.filterNot { it.id == id }
    }

    override suspend fun deleteAll() {
        items.value = emptyList()
    }

    override suspend fun count(): Int = items.value.size
}

class FakeCategoryDao : CategoryDao {
    private val items = MutableStateFlow<List<CategoryEntity>>(emptyList())

    override fun observeAll(): Flow<List<CategoryEntity>> = items.map { list ->
        list.sortedWith(
            compareBy<CategoryEntity> { it.archived }
                .thenBy { it.type.name }
                .thenBy { it.name.lowercase() },
        )
    }

    override suspend fun getAll(): List<CategoryEntity> = items.value

    override suspend fun getById(id: String): CategoryEntity? = items.value.find { it.id == id }

    override suspend fun insert(category: CategoryEntity) {
        require(items.value.none { it.id == category.id }) { "Duplicate category id" }
        items.value = items.value + category
    }

    override suspend fun insertAll(categories: List<CategoryEntity>) {
        val existingIds = items.value.map { it.id }.toSet()
        items.value = items.value + categories.filterNot { it.id in existingIds }
    }

    override suspend fun insertAllStrict(categories: List<CategoryEntity>) {
        val currentIds = items.value.map { it.id }.toMutableSet()
        for (category in categories) {
            require(currentIds.add(category.id)) { "Duplicate category id" }
        }
        items.value = items.value + categories
    }

    override suspend fun update(category: CategoryEntity) {
        items.value = items.value.map { if (it.id == category.id) category else it }
    }

    override suspend fun setArchived(id: String, archived: Boolean) {
        items.value = items.value.map { if (it.id == id) it.copy(archived = archived) else it }
    }

    override suspend fun deleteById(id: String) {
        items.value = items.value.filterNot { it.id == id }
    }

    override suspend fun deleteAll() {
        items.value = emptyList()
    }

    override suspend fun count(): Int = items.value.size
}

class FakeTransactionDao : TransactionDao {
    private val items = MutableStateFlow<List<TransactionEntity>>(emptyList())

    override fun observeAll(): Flow<List<TransactionEntity>> = items.map { list ->
        list.sortedWith(compareByDescending<TransactionEntity> { it.date }.thenByDescending { it.createdAt })
    }

    override suspend fun getAll(): List<TransactionEntity> =
        items.value.sortedWith(compareByDescending<TransactionEntity> { it.date }.thenByDescending { it.createdAt })

    override fun observeByDate(date: String): Flow<List<TransactionEntity>> = items.map { list ->
        list.filter { it.date == date }.sortedByDescending { it.createdAt }
    }

    override suspend fun getByDate(date: String): List<TransactionEntity> =
        items.value.filter { it.date == date }.sortedByDescending { it.createdAt }

    override suspend fun getById(id: String): TransactionEntity? = items.value.find { it.id == id }

    override suspend fun insert(transaction: TransactionEntity) {
        require(items.value.none { it.id == transaction.id }) { "Duplicate transaction id" }
        items.value = items.value + transaction
    }

    override suspend fun insertAllStrict(transactions: List<TransactionEntity>) {
        val currentIds = items.value.map { it.id }.toMutableSet()
        for (tx in transactions) {
            require(currentIds.add(tx.id)) { "Duplicate transaction id" }
        }
        items.value = items.value + transactions
    }

    override suspend fun update(transaction: TransactionEntity) {
        items.value = items.value.map { if (it.id == transaction.id) transaction else it }
    }

    override suspend fun deleteById(id: String) {
        items.value = items.value.filterNot { it.id == id }
    }

    override suspend fun deleteAll() {
        items.value = emptyList()
    }

    override suspend fun countByWalletId(walletId: String): Int =
        items.value.count { it.walletId == walletId || it.toWalletId == walletId }

    override suspend fun countByCategoryId(categoryId: String): Int =
        items.value.count { it.categoryId == categoryId }

    override suspend fun countOpeningForWallet(walletId: String, excludeTransactionId: String): Int =
        items.value.count {
            it.type == TransactionType.OPENING &&
                it.walletId == walletId &&
                it.id != excludeTransactionId
        }
}

class FakeScheduledTransferDao : ScheduledTransferDao {
    private val items = MutableStateFlow<List<ScheduledTransferEntity>>(emptyList())

    override fun observeAll(): Flow<List<ScheduledTransferEntity>> = items.map { list ->
        list.sortedWith(
            compareByDescending<ScheduledTransferEntity> { it.active }
                .thenBy { it.nextRunDate }
                .thenByDescending { it.createdAt },
        )
    }

    override suspend fun getAll(): List<ScheduledTransferEntity> =
        items.value.sortedWith(
            compareByDescending<ScheduledTransferEntity> { it.active }
                .thenBy { it.nextRunDate }
                .thenByDescending { it.createdAt },
        )

    override suspend fun getDueActive(today: String): List<ScheduledTransferEntity> =
        items.value
            .filter { it.active && it.nextRunDate <= today }
            .sortedWith(compareBy<ScheduledTransferEntity> { it.nextRunDate }.thenBy { it.createdAt })

    override suspend fun getById(id: String): ScheduledTransferEntity? =
        items.value.find { it.id == id }

    override suspend fun insert(schedule: ScheduledTransferEntity) {
        require(items.value.none { it.id == schedule.id }) { "Duplicate schedule id" }
        items.value = items.value + schedule
    }

    override suspend fun insertAllStrict(schedules: List<ScheduledTransferEntity>) {
        val currentIds = items.value.map { it.id }.toMutableSet()
        for (schedule in schedules) {
            require(currentIds.add(schedule.id)) { "Duplicate schedule id" }
        }
        items.value = items.value + schedules
    }

    override suspend fun update(schedule: ScheduledTransferEntity) {
        items.value = items.value.map { if (it.id == schedule.id) schedule else it }
    }

    override suspend fun deleteById(id: String) {
        items.value = items.value.filterNot { it.id == id }
    }

    override suspend fun deleteAll() {
        items.value = emptyList()
    }

    override suspend fun countActive(): Int = items.value.count { it.active }

    override suspend fun countActiveByWalletId(walletId: String): Int =
        items.value.count { it.active && (it.fromWalletId == walletId || it.toWalletId == walletId) }

    override suspend fun countAnyByWalletId(walletId: String): Int =
        items.value.count { it.fromWalletId == walletId || it.toWalletId == walletId }
}
