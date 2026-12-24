package id.dosa.app.data.repository

import id.dosa.app.data.local.dao.CategoryDao
import id.dosa.app.data.local.dao.TransactionDao
import id.dosa.app.data.local.dao.WalletDao
import id.dosa.app.data.local.entity.toDomain
import id.dosa.app.data.local.entity.toEntity
import id.dosa.app.domain.logic.LedgerCalculator
import id.dosa.app.domain.logic.TransactionValidator
import id.dosa.app.domain.model.Category
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.DailySummary
import id.dosa.app.domain.model.DomainValidationException
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.model.WalletBalance
import id.dosa.app.domain.model.WalletType
import id.dosa.app.domain.repository.LedgerRepository
import id.dosa.app.domain.repository.TransactionRunner
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class RoomLedgerRepository(
    private val walletDao: WalletDao,
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
    private val transactionRunner: TransactionRunner,
    private val todayProvider: () -> String = { LocalDate.now().toString() },
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
) : LedgerRepository {

    override fun observeWallets(): Flow<List<Wallet>> =
        walletDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeWalletBalances(): Flow<List<WalletBalance>> =
        combine(
            observeWallets(),
            observeTransactions(),
        ) { wallets, transactions ->
            LedgerCalculator.calculateWalletBalances(wallets, transactions)
        }

    override fun observeCategories(): Flow<List<Category>> =
        categoryDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeTransactions(): Flow<List<Transaction>> =
        transactionDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override fun observeDailySummary(date: String): Flow<DailySummary> =
        transactionDao.observeByDate(date).map { entities ->
            LedgerCalculator.calculateDailySummary(
                transactions = entities.map { it.toDomain() },
                targetDate = date,
            )
        }

    override suspend fun getDailySummary(date: String): DailySummary =
        LedgerCalculator.calculateDailySummary(
            transactions = transactionDao.getByDate(date).map { it.toDomain() },
            targetDate = date,
        )

    override suspend fun getWalletById(id: String): Wallet? =
        walletDao.getById(id)?.toDomain()

    override suspend fun getCategoryById(id: String): Category? =
        categoryDao.getById(id)?.toDomain()

    override suspend fun getTransactionById(id: String): Transaction? =
        transactionDao.getById(id)?.toDomain()

    override suspend fun createWallet(
        name: String,
        type: WalletType,
        openingBalance: Long?,
        openingDate: String?,
    ): Wallet {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            throw DomainValidationException("Nama dompet tidak boleh kosong")
        }
        if (openingBalance != null && openingBalance < 0L) {
            throw DomainValidationException("Saldo awal tidak boleh negatif")
        }

        val wallet = Wallet(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            type = type,
            archived = false,
        )

        return transactionRunner.runInTransaction {
            walletDao.insert(wallet.toEntity())
            if (openingBalance != null) {
                val openingTx = Transaction(
                    id = UUID.randomUUID().toString(),
                    type = TransactionType.OPENING,
                    walletId = wallet.id,
                    toWalletId = null,
                    categoryId = null,
                    amount = openingBalance,
                    fee = 0L,
                    date = openingDate ?: todayProvider(),
                    createdAt = nowProvider(),
                    note = null,
                )
                TransactionValidator.validate(
                    transaction = openingTx,
                    wallet = wallet,
                    toWallet = null,
                    category = null,
                    existingTransaction = null,
                )
                transactionDao.insert(openingTx.toEntity())
            }
            wallet
        }
    }

    override suspend fun updateWallet(id: String, name: String, type: WalletType) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            throw DomainValidationException("Nama dompet tidak boleh kosong")
        }
        transactionRunner.runInTransaction {
            val existing = walletDao.getById(id)
                ?: throw DomainValidationException("Dompet tidak ditemukan")
            walletDao.update(existing.copy(name = cleanName, type = type))
        }
    }

    override suspend fun setWalletArchived(id: String, archived: Boolean) {
        transactionRunner.runInTransaction {
            walletDao.getById(id)
                ?: throw DomainValidationException("Dompet tidak ditemukan")
            walletDao.setArchived(id, archived)
        }
    }

    override suspend fun deleteWallet(id: String) {
        transactionRunner.runInTransaction {
            walletDao.getById(id)
                ?: throw DomainValidationException("Dompet tidak ditemukan")
            if (transactionDao.countByWalletId(id) > 0) {
                throw DomainValidationException("Dompet sudah dipakai transaksi dan hanya bisa diarsipkan")
            }
            walletDao.deleteById(id)
        }
    }

    override suspend fun isWalletUsed(id: String): Boolean =
        transactionDao.countByWalletId(id) > 0

    override suspend fun createCategory(name: String, type: CategoryType): Category {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            throw DomainValidationException("Nama kategori tidak boleh kosong")
        }
        val category = Category(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            type = type,
            archived = false,
        )
        categoryDao.insert(category.toEntity())
        return category
    }

    override suspend fun updateCategory(id: String, name: String, type: CategoryType) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            throw DomainValidationException("Nama kategori tidak boleh kosong")
        }
        transactionRunner.runInTransaction {
            val existing = categoryDao.getById(id)
                ?: throw DomainValidationException("Kategori tidak ditemukan")
            if (existing.type != type && transactionDao.countByCategoryId(id) > 0) {
                throw DomainValidationException("Tipe kategori tidak bisa diubah karena sudah dipakai transaksi")
            }
            categoryDao.update(existing.copy(name = cleanName, type = type))
        }
    }

    override suspend fun setCategoryArchived(id: String, archived: Boolean) {
        transactionRunner.runInTransaction {
            categoryDao.getById(id)
                ?: throw DomainValidationException("Kategori tidak ditemukan")
            categoryDao.setArchived(id, archived)
        }
    }

    override suspend fun deleteCategory(id: String) {
        transactionRunner.runInTransaction {
            categoryDao.getById(id)
                ?: throw DomainValidationException("Kategori tidak ditemukan")
            if (transactionDao.countByCategoryId(id) > 0) {
                throw DomainValidationException("Kategori sudah dipakai transaksi dan hanya bisa diarsipkan")
            }
            categoryDao.deleteById(id)
        }
    }

    override suspend fun isCategoryUsed(id: String): Boolean =
        transactionDao.countByCategoryId(id) > 0

    override suspend fun addTransaction(transaction: Transaction) {
        val normalized = transaction.copy(
            note = transaction.note?.trim()?.ifBlank { null },
        )
        transactionRunner.runInTransaction {
            val wallet = walletDao.getById(normalized.walletId)?.toDomain()
            val toWallet = normalized.toWalletId?.let { walletDao.getById(it)?.toDomain() }
            val category = normalized.categoryId?.let { categoryDao.getById(it)?.toDomain() }

            TransactionValidator.validate(
                transaction = normalized,
                wallet = wallet,
                toWallet = toWallet,
                category = category,
                existingTransaction = null,
            )

            if (normalized.type == TransactionType.OPENING) {
                val existingOpeningCount = transactionDao.countOpeningForWallet(
                    walletId = normalized.walletId,
                    excludeTransactionId = "",
                )
                if (existingOpeningCount > 0) {
                    throw DomainValidationException("Dompet ini sudah memiliki saldo awal")
                }
            }

            transactionDao.insert(normalized.toEntity())
        }
    }

    override suspend fun updateTransaction(transaction: Transaction) {
        val normalizedInput = transaction.copy(
            note = transaction.note?.trim()?.ifBlank { null },
        )
        transactionRunner.runInTransaction {
            val existing = transactionDao.getById(normalizedInput.id)?.toDomain()
                ?: throw DomainValidationException("Transaksi tidak ditemukan")
            val normalized = normalizedInput.copy(createdAt = existing.createdAt)

            val wallet = walletDao.getById(normalized.walletId)?.toDomain()
            val toWallet = normalized.toWalletId?.let { walletDao.getById(it)?.toDomain() }
            val category = normalized.categoryId?.let { categoryDao.getById(it)?.toDomain() }

            TransactionValidator.validate(
                transaction = normalized,
                wallet = wallet,
                toWallet = toWallet,
                category = category,
                existingTransaction = existing,
            )

            if (normalized.type == TransactionType.OPENING) {
                val existingOpeningCount = transactionDao.countOpeningForWallet(
                    walletId = normalized.walletId,
                    excludeTransactionId = normalized.id,
                )
                if (existingOpeningCount > 0) {
                    throw DomainValidationException("Dompet ini sudah memiliki saldo awal")
                }
            }

            transactionDao.update(normalized.toEntity())
        }
    }

    override suspend fun deleteTransaction(id: String) {
        transactionDao.deleteById(id)
    }
}
