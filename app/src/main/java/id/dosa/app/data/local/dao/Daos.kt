package id.dosa.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import id.dosa.app.data.local.entity.CategoryEntity
import id.dosa.app.data.local.entity.ScheduledTransferEntity
import id.dosa.app.data.local.entity.TransactionEntity
import id.dosa.app.data.local.entity.WalletEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WalletDao {
    @Query("SELECT * FROM wallets ORDER BY archived ASC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<WalletEntity>>

    @Query("SELECT * FROM wallets ORDER BY archived ASC, name COLLATE NOCASE ASC")
    suspend fun getAll(): List<WalletEntity>

    @Query("SELECT * FROM wallets WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): WalletEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(wallet: WalletEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(wallets: List<WalletEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllStrict(wallets: List<WalletEntity>)

    @Update
    suspend fun update(wallet: WalletEntity)

    @Query("UPDATE wallets SET archived = :archived WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean)

    @Query("DELETE FROM wallets WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM wallets")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM wallets")
    suspend fun count(): Int
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY archived ASC, type ASC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY archived ASC, type ASC, name COLLATE NOCASE ASC")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllStrict(categories: List<CategoryEntity>)

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("UPDATE categories SET archived = :archived WHERE id = :id")
    suspend fun setArchived(id: String, archived: Boolean)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY date DESC, createdAt DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY date DESC, createdAt DESC")
    suspend fun getAll(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE date = :date ORDER BY createdAt DESC")
    fun observeByDate(date: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE date = :date ORDER BY createdAt DESC")
    suspend fun getByDate(date: String): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): TransactionEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllStrict(transactions: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM transactions WHERE walletId = :walletId OR toWalletId = :walletId")
    suspend fun countByWalletId(walletId: String): Int

    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :categoryId")
    suspend fun countByCategoryId(categoryId: String): Int

    @Query(
        "SELECT COUNT(*) FROM transactions " +
            "WHERE type = 'OPENING' AND walletId = :walletId AND id != :excludeTransactionId",
    )
    suspend fun countOpeningForWallet(walletId: String, excludeTransactionId: String): Int
}

@Dao
interface ScheduledTransferDao {
    @Query("SELECT * FROM scheduled_transfers ORDER BY active DESC, nextRunDate ASC, createdAt DESC")
    fun observeAll(): Flow<List<ScheduledTransferEntity>>

    @Query("SELECT * FROM scheduled_transfers ORDER BY active DESC, nextRunDate ASC, createdAt DESC")
    suspend fun getAll(): List<ScheduledTransferEntity>

    @Query("SELECT * FROM scheduled_transfers WHERE active = 1 AND nextRunDate <= :today ORDER BY nextRunDate ASC, createdAt ASC")
    suspend fun getDueActive(today: String): List<ScheduledTransferEntity>

    @Query("SELECT * FROM scheduled_transfers WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ScheduledTransferEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(schedule: ScheduledTransferEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAllStrict(schedules: List<ScheduledTransferEntity>)

    @Update
    suspend fun update(schedule: ScheduledTransferEntity)

    @Query("DELETE FROM scheduled_transfers WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM scheduled_transfers")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM scheduled_transfers WHERE active = 1")
    suspend fun countActive(): Int

    @Query("SELECT COUNT(*) FROM scheduled_transfers WHERE active = 1 AND (fromWalletId = :walletId OR toWalletId = :walletId)")
    suspend fun countActiveByWalletId(walletId: String): Int

    @Query("SELECT COUNT(*) FROM scheduled_transfers WHERE fromWalletId = :walletId OR toWalletId = :walletId")
    suspend fun countAnyByWalletId(walletId: String): Int
}
