package id.dosa.app.data.repository

import id.dosa.app.backup.BackupCodec
import id.dosa.app.backup.BackupSnapshot
import id.dosa.app.data.local.dao.CategoryDao
import id.dosa.app.data.local.dao.ScheduledTransferDao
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
import id.dosa.app.domain.model.ScheduleFrequency
import id.dosa.app.domain.model.ScheduledTransfer
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.model.WalletBalance
import id.dosa.app.domain.model.WalletType
import id.dosa.app.domain.repository.LedgerRepository
import id.dosa.app.domain.repository.TransactionRunner
import id.dosa.app.schedule.ScheduledTransferDateCalculator
import id.dosa.app.schedule.ScheduledTransferValidator
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class RoomLedgerRepository(
    private val walletDao: WalletDao,
    private val categoryDao: CategoryDao,
    private val transactionDao: TransactionDao,
    private val scheduledTransferDao: ScheduledTransferDao,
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
            if (archived && scheduledTransferDao.countActiveByWalletId(id) > 0) {
                throw DomainValidationException(
                    "Dompet masih dipakai jadwal transfer aktif. Nonaktifkan atau hapus jadwal terkait terlebih dahulu",
                )
            }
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
            if (scheduledTransferDao.countAnyByWalletId(id) > 0) {
                throw DomainValidationException(
                    "Dompet masih dipakai jadwal transfer. Hapus jadwal terkait terlebih dahulu",
                )
            }
            walletDao.deleteById(id)
        }
    }

    override suspend fun isWalletUsed(id: String): Boolean =
        transactionDao.countByWalletId(id) > 0 || scheduledTransferDao.countAnyByWalletId(id) > 0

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

    override fun observeScheduledTransfers(): Flow<List<ScheduledTransfer>> =
        scheduledTransferDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun getScheduledTransferById(id: String): ScheduledTransfer? =
        scheduledTransferDao.getById(id)?.toDomain()

    override suspend fun createScheduledTransfer(schedule: ScheduledTransfer): ScheduledTransfer {
        TransactionValidator.validateDate(schedule.nextRunDate)
        val parsedNextRun = LocalDate.parse(schedule.nextRunDate)
        val normalizedDayOfMonth = when (schedule.frequency) {
            ScheduleFrequency.MONTHLY -> schedule.dayOfMonth ?: parsedNextRun.dayOfMonth
            ScheduleFrequency.DAILY,
            ScheduleFrequency.WEEKLY,
            -> null
        }
        val normalized = schedule.copy(
            id = schedule.id.ifBlank { UUID.randomUUID().toString() },
            name = schedule.name?.trim()?.ifBlank { null },
            dayOfMonth = normalizedDayOfMonth,
            createdAt = if (schedule.createdAt > 0L) schedule.createdAt else nowProvider(),
        )

        return transactionRunner.runInTransaction {
            val fromWallet = walletDao.getById(normalized.fromWalletId)?.toDomain()
            val toWallet = walletDao.getById(normalized.toWalletId)?.toDomain()
            ScheduledTransferValidator.validate(
                schedule = normalized,
                fromWallet = fromWallet,
                toWallet = toWallet,
                requireActiveWallets = true,
            )
            scheduledTransferDao.insert(normalized.toEntity())
            normalized
        }
    }

    override suspend fun updateScheduledTransfer(schedule: ScheduledTransfer) {
        TransactionValidator.validateDate(schedule.nextRunDate)
        val parsedNextRun = LocalDate.parse(schedule.nextRunDate)
        transactionRunner.runInTransaction {
            val existing = scheduledTransferDao.getById(schedule.id)?.toDomain()
                ?: throw DomainValidationException("Jadwal transfer tidak ditemukan")
            val normalizedDayOfMonth = when (schedule.frequency) {
                ScheduleFrequency.MONTHLY -> {
                    if (schedule.nextRunDate != existing.nextRunDate ||
                        existing.frequency != ScheduleFrequency.MONTHLY
                    ) {
                        parsedNextRun.dayOfMonth
                    } else {
                        schedule.dayOfMonth ?: existing.dayOfMonth ?: parsedNextRun.dayOfMonth
                    }
                }

                ScheduleFrequency.DAILY,
                ScheduleFrequency.WEEKLY,
                -> null
            }
            val normalized = schedule.copy(
                name = schedule.name?.trim()?.ifBlank { null },
                dayOfMonth = normalizedDayOfMonth,
                lastExecutedDate = existing.lastExecutedDate,
                createdAt = existing.createdAt,
            )
            val fromWallet = walletDao.getById(normalized.fromWalletId)?.toDomain()
            val toWallet = walletDao.getById(normalized.toWalletId)?.toDomain()
            val walletsChanged = normalized.fromWalletId != existing.fromWalletId ||
                normalized.toWalletId != existing.toWalletId
            ScheduledTransferValidator.validate(
                schedule = normalized,
                fromWallet = fromWallet,
                toWallet = toWallet,
                requireActiveWallets = normalized.active || walletsChanged,
            )
            scheduledTransferDao.update(normalized.toEntity())
        }
    }

    override suspend fun setScheduledTransferActive(id: String, active: Boolean) {
        transactionRunner.runInTransaction {
            val existing = scheduledTransferDao.getById(id)?.toDomain()
                ?: throw DomainValidationException("Jadwal transfer tidak ditemukan")
            if (!active) {
                if (existing.active) {
                    scheduledTransferDao.update(existing.copy(active = false).toEntity())
                }
                return@runInTransaction
            }

            val fromWallet = walletDao.getById(existing.fromWalletId)?.toDomain()
            val toWallet = walletDao.getById(existing.toWalletId)?.toDomain()
            ScheduledTransferValidator.validate(
                schedule = existing.copy(active = true),
                fromWallet = fromWallet,
                toWallet = toWallet,
                requireActiveWallets = true,
            )

            if (existing.active) {
                return@runInTransaction
            }

            val todayStr = todayProvider()
            val today = LocalDate.parse(todayStr)
            val currentNext = LocalDate.parse(existing.nextRunDate)
            val resolvedNextRunDate = if (
                currentNext.isBefore(today) ||
                (currentNext == today && existing.lastExecutedDate == todayStr)
            ) {
                ScheduledTransferDateCalculator.computeNextFutureRunDate(
                    scheduledRunDate = currentNext,
                    today = today,
                    frequency = existing.frequency,
                    anchorDayOfMonth = existing.dayOfMonth,
                ).nextRunDate.toString()
            } else {
                existing.nextRunDate
            }

            scheduledTransferDao.update(
                existing.copy(
                    active = true,
                    nextRunDate = resolvedNextRunDate,
                ).toEntity(),
            )
        }
    }

    override suspend fun deleteScheduledTransfer(id: String) {
        scheduledTransferDao.deleteById(id)
    }

    override suspend fun countActiveScheduledTransfers(): Int =
        scheduledTransferDao.countActive()

    override suspend fun exportBackupSnapshot(): BackupSnapshot =
        transactionRunner.runInTransaction {
            BackupSnapshot(
                wallets = walletDao.getAll().map { it.toDomain() },
                categories = categoryDao.getAll().map { it.toDomain() },
                transactions = transactionDao.getAll().map { it.toDomain() },
                scheduledTransfers = scheduledTransferDao.getAll().map { it.toDomain() },
            )
        }

    override suspend fun restoreBackupSnapshot(snapshot: BackupSnapshot) {
        BackupCodec.validateSnapshot(snapshot)
        transactionRunner.runInTransaction {
            // Hapus dengan urutan aman terhadap ForeignKey.RESTRICT
            transactionDao.deleteAll()
            scheduledTransferDao.deleteAll()
            categoryDao.deleteAll()
            walletDao.deleteAll()

            // Sisip dengan urutan aman (parent -> child) dan mode ABORT
            if (snapshot.wallets.isNotEmpty()) {
                walletDao.insertAllStrict(snapshot.wallets.map { it.toEntity() })
            }
            if (snapshot.categories.isNotEmpty()) {
                categoryDao.insertAllStrict(snapshot.categories.map { it.toEntity() })
            }
            if (snapshot.transactions.isNotEmpty()) {
                transactionDao.insertAllStrict(snapshot.transactions.map { it.toEntity() })
            }
            if (snapshot.scheduledTransfers.isNotEmpty()) {
                scheduledTransferDao.insertAllStrict(snapshot.scheduledTransfers.map { it.toEntity() })
            }
        }
    }
}
