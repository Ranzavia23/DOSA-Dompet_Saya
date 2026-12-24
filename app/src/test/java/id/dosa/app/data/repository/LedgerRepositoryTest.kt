package id.dosa.app.data.repository

import id.dosa.app.domain.logic.LedgerCalculator
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.DomainValidationException
import id.dosa.app.domain.model.ScheduleFrequency
import id.dosa.app.domain.model.ScheduledTransfer
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.WalletType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LedgerRepositoryTest {

    private lateinit var walletDao: FakeWalletDao
    private lateinit var categoryDao: FakeCategoryDao
    private lateinit var transactionDao: FakeTransactionDao
    private lateinit var scheduledTransferDao: FakeScheduledTransferDao
    private lateinit var transactionRunner: FakeTransactionRunner
    private lateinit var repository: RoomLedgerRepository
    private var currentToday: String = "2026-12-24"

    @Before
    fun setup() {
        walletDao = FakeWalletDao()
        categoryDao = FakeCategoryDao()
        transactionDao = FakeTransactionDao()
        scheduledTransferDao = FakeScheduledTransferDao()
        transactionRunner = FakeTransactionRunner()
        currentToday = "2026-12-24"
        repository = RoomLedgerRepository(
            walletDao = walletDao,
            categoryDao = categoryDao,
            transactionDao = transactionDao,
            scheduledTransferDao = scheduledTransferDao,
            transactionRunner = transactionRunner,
            todayProvider = { currentToday },
            nowProvider = { 1_700_000_000_000L },
        )
    }

    @Test
    fun createWallet_withOptionalOpeningBalance_createsOpeningAtomically() = runTest {
        val cash = repository.createWallet(name = "Tunai", type = WalletType.CASH, openingBalance = 250_000L)
        val savings = repository.createWallet(name = "Tabungan", type = WalletType.SAVINGS, openingBalance = 0L)
        val bank = repository.createWallet(name = "BCA", type = WalletType.BANK, openingBalance = null)

        val balances = repository.observeWalletBalances().first()
        val transactions = repository.observeTransactions().first()

        assertEquals(250_000L, balances.first { it.wallet.id == cash.id }.balance)
        assertEquals(0L, balances.first { it.wallet.id == savings.id }.balance)
        assertEquals(0L, balances.first { it.wallet.id == bank.id }.balance)
        assertEquals(2, transactions.count { it.type == TransactionType.OPENING })
        assertTrue(transactionRunner.transactionCount >= 2)
    }

    @Test
    fun secondOpeningForSameWallet_isRejected_butEditingExistingOpening_succeeds() = runTest {
        val cash = repository.createWallet(name = "Tunai", type = WalletType.CASH, openingBalance = 100_000L)
        val bank = repository.createWallet(name = "BCA", type = WalletType.BANK, openingBalance = 500_000L)

        var rejectedSecond = false
        try {
            repository.addTransaction(
                Transaction(
                    id = "tx-opening-2",
                    type = TransactionType.OPENING,
                    walletId = cash.id,
                    amount = 50_000L,
                    date = "2026-12-24",
                    createdAt = 1_700_000_001_000L,
                ),
            )
        } catch (_: DomainValidationException) {
            rejectedSecond = true
        }
        assertTrue(rejectedSecond)

        val existingOpening = repository.observeTransactions().first().first {
            it.walletId == cash.id && it.type == TransactionType.OPENING
        }
        repository.updateTransaction(existingOpening.copy(amount = 175_000L))
        val updatedBalances = repository.observeWalletBalances().first()
        assertEquals(175_000L, updatedBalances.first { it.wallet.id == cash.id }.balance)

        var rejectedMove = false
        try {
            repository.updateTransaction(existingOpening.copy(walletId = bank.id))
        } catch (_: DomainValidationException) {
            rejectedMove = true
        }
        assertTrue(rejectedMove)
    }

    @Test
    fun deleteWallet_usedAsSourceOrDestination_isRejected_andArchiveSucceeds() = runTest {
        val cash = repository.createWallet(name = "Tunai", type = WalletType.CASH, openingBalance = 500_000L)
        val bank = repository.createWallet(name = "BCA", type = WalletType.BANK, openingBalance = null)
        val unused = repository.createWallet(name = "Cadangan", type = WalletType.SAVINGS, openingBalance = null)

        repository.addTransaction(
            Transaction(
                id = "tx-transfer",
                type = TransactionType.TRANSFER,
                walletId = cash.id,
                toWalletId = bank.id,
                amount = 100_000L,
                fee = 0L,
                date = "2026-12-24",
                createdAt = 1_700_000_001_000L,
            ),
        )

        var sourceRejected = false
        try {
            repository.deleteWallet(cash.id)
        } catch (_: DomainValidationException) {
            sourceRejected = true
        }
        assertTrue(sourceRejected)

        var destinationRejected = false
        try {
            repository.deleteWallet(bank.id)
        } catch (_: DomainValidationException) {
            destinationRejected = true
        }
        assertTrue(destinationRejected)

        repository.setWalletArchived(bank.id, true)
        assertTrue(repository.getWalletById(bank.id)?.archived == true)

        repository.deleteWallet(unused.id)
        assertEquals(null, repository.getWalletById(unused.id))
    }

    @Test
    fun deleteCategory_whenUsed_isRejected_andTypeChangeWhenUsed_isRejected() = runTest {
        val cash = repository.createWallet(name = "Tunai", type = WalletType.CASH, openingBalance = 200_000L)
        val food = repository.createCategory(name = "Makan", type = CategoryType.EXPENSE)
        val unused = repository.createCategory(name = "Hobi", type = CategoryType.EXPENSE)

        repository.addTransaction(
            Transaction(
                id = "tx-exp",
                type = TransactionType.EXPENSE,
                walletId = cash.id,
                categoryId = food.id,
                amount = 30_000L,
                date = "2026-12-24",
                createdAt = 1_700_000_001_000L,
            ),
        )

        var deleteRejected = false
        try {
            repository.deleteCategory(food.id)
        } catch (_: DomainValidationException) {
            deleteRejected = true
        }
        assertTrue(deleteRejected)

        var typeChangeRejected = false
        try {
            repository.updateCategory(food.id, "Makan", CategoryType.INCOME)
        } catch (_: DomainValidationException) {
            typeChangeRejected = true
        }
        assertTrue(typeChangeRejected)

        repository.updateCategory(food.id, "Makan & Minum", CategoryType.EXPENSE)
        assertEquals("Makan & Minum", repository.getCategoryById(food.id)?.name)

        repository.setCategoryArchived(food.id, true)
        assertTrue(repository.getCategoryById(food.id)?.archived == true)

        repository.deleteCategory(unused.id)
        assertEquals(null, repository.getCategoryById(unused.id))
    }

    @Test
    fun archivedWalletAndCategory_rejectedOnAdd_allowedWhenPreservedOnEdit() = runTest {
        val cash = repository.createWallet(name = "Tunai", type = WalletType.CASH, openingBalance = 100_000L)
        val bank = repository.createWallet(name = "BCA", type = WalletType.BANK, openingBalance = 100_000L)
        val food = repository.createCategory(name = "Makan", type = CategoryType.EXPENSE)
        val transport = repository.createCategory(name = "Transport", type = CategoryType.EXPENSE)

        val tx = Transaction(
            id = "tx-1",
            type = TransactionType.EXPENSE,
            walletId = cash.id,
            categoryId = food.id,
            amount = 20_000L,
            date = "2026-12-24",
            createdAt = 1_700_000_001_000L,
        )
        repository.addTransaction(tx)

        repository.setWalletArchived(cash.id, true)
        repository.setCategoryArchived(food.id, true)

        var addRejected = false
        try {
            repository.addTransaction(tx.copy(id = "tx-2"))
        } catch (_: DomainValidationException) {
            addRejected = true
        }
        assertTrue(addRejected)

        repository.updateTransaction(tx.copy(amount = 25_000L, note = "Koreksi nominal"))
        val edited = repository.getTransactionById(tx.id)
        assertNotNull(edited)
        assertEquals(25_000L, edited?.amount)

        repository.updateTransaction(tx.copy(walletId = bank.id, categoryId = transport.id, amount = 30_000L))
        assertEquals(bank.id, repository.getTransactionById(tx.id)?.walletId)
    }

    @Test
    fun endToEndMutations_transferEditWalletChangeAndDelete_matchBalancesAndDailySummary() = runTest {
        val today = "2026-12-24"
        val cash = repository.createWallet(name = "Tunai", type = WalletType.CASH, openingBalance = 500_000L)
        val bank = repository.createWallet(name = "BCA", type = WalletType.BANK, openingBalance = 1_000_000L)
        val salary = repository.createCategory(name = "Gaji", type = CategoryType.INCOME)
        val food = repository.createCategory(name = "Makan", type = CategoryType.EXPENSE)

        val income = Transaction(
            id = "tx-inc",
            type = TransactionType.INCOME,
            walletId = bank.id,
            categoryId = salary.id,
            amount = 300_000L,
            date = today,
            createdAt = 1_700_000_001_000L,
        )
        val expense = Transaction(
            id = "tx-exp",
            type = TransactionType.EXPENSE,
            walletId = cash.id,
            categoryId = food.id,
            amount = 40_000L,
            date = today,
            createdAt = 1_700_000_002_000L,
        )
        val transfer = Transaction(
            id = "tx-trf",
            type = TransactionType.TRANSFER,
            walletId = bank.id,
            toWalletId = cash.id,
            amount = 200_000L,
            fee = 2_500L,
            date = today,
            createdAt = 1_700_000_003_000L,
        )
        val adjustment = Transaction(
            id = "tx-adj",
            type = TransactionType.ADJUSTMENT,
            walletId = cash.id,
            amount = -5_000L,
            date = today,
            createdAt = 1_700_000_004_000L,
        )

        repository.addTransaction(income)
        repository.addTransaction(expense)
        repository.addTransaction(transfer)
        repository.addTransaction(adjustment)

        var balances = repository.observeWalletBalances().first()
        assertEquals(655_000L, balances.first { it.wallet.id == cash.id }.balance)
        assertEquals(1_097_500L, balances.first { it.wallet.id == bank.id }.balance)
        assertEquals(1_752_500L, LedgerCalculator.calculateTotalBalance(balances))

        var summary = repository.observeDailySummary(today).first()
        assertEquals(300_000L, summary.income)
        assertEquals(42_500L, summary.expense)

        repository.updateTransaction(expense.copy(walletId = bank.id, amount = 60_000L))
        balances = repository.observeWalletBalances().first()
        assertEquals(695_000L, balances.first { it.wallet.id == cash.id }.balance)
        assertEquals(1_037_500L, balances.first { it.wallet.id == bank.id }.balance)
        assertEquals(1_732_500L, LedgerCalculator.calculateTotalBalance(balances))

        summary = repository.observeDailySummary(today).first()
        assertEquals(62_500L, summary.expense)

        repository.deleteTransaction(transfer.id)
        balances = repository.observeWalletBalances().first()
        assertEquals(495_000L, balances.first { it.wallet.id == cash.id }.balance)
        assertEquals(1_240_000L, balances.first { it.wallet.id == bank.id }.balance)
        assertEquals(1_735_000L, LedgerCalculator.calculateTotalBalance(balances))

        summary = repository.observeDailySummary(today).first()
        assertEquals(60_000L, summary.expense)
    }

    @Test
    fun walletProtection_blocksArchiveWhenActiveScheduleExists_andBlocksDeleteWhenAnyScheduleExists() = runTest {
        val bank = repository.createWallet(name = "BCA", type = WalletType.BANK, openingBalance = null)
        val savings = repository.createWallet(name = "Tabungan", type = WalletType.SAVINGS, openingBalance = null)

        val schedule = repository.createScheduledTransfer(
            ScheduledTransfer(
                id = "sch-1",
                name = "Nabung",
                fromWalletId = bank.id,
                toWalletId = savings.id,
                amount = 100_000L,
                fee = 0L,
                frequency = ScheduleFrequency.MONTHLY,
                nextRunDate = "2026-12-25",
                dayOfMonth = 25,
                active = true,
                createdAt = 1_700_000_001_000L,
            ),
        )

        // Arsip dompet sumber maupun tujuan wajib ditolak saat jadwal aktif
        var sourceArchiveBlocked = false
        try {
            repository.setWalletArchived(bank.id, true)
        } catch (_: DomainValidationException) {
            sourceArchiveBlocked = true
        }
        assertTrue(sourceArchiveBlocked)

        var destArchiveBlocked = false
        try {
            repository.setWalletArchived(savings.id, true)
        } catch (_: DomainValidationException) {
            destArchiveBlocked = true
        }
        assertTrue(destArchiveBlocked)

        // Setelah jadwal dinonaktifkan, arsip dompet diizinkan, namun hapus dompet tetap ditolak
        repository.setScheduledTransferActive(schedule.id, false)
        var deleteStillBlocked = false
        try {
            repository.deleteWallet(savings.id)
        } catch (_: DomainValidationException) {
            deleteStillBlocked = true
        }
        assertTrue(deleteStillBlocked)

        repository.setWalletArchived(savings.id, true)
        assertTrue(repository.getWalletById(savings.id)?.archived == true)

        // Mengaktifkan kembali jadwal saat salah satu dompet sudah diarsipkan wajib ditolak
        var reactivateBlocked = false
        try {
            repository.setScheduledTransferActive(schedule.id, true)
        } catch (_: DomainValidationException) {
            reactivateBlocked = true
        }
        assertTrue(reactivateBlocked)

        // Setelah jadwal dihapus, dompet tanpa transaksi boleh dihapus
        repository.deleteScheduledTransfer(schedule.id)
        repository.deleteWallet(savings.id)
        assertEquals(null, repository.getWalletById(savings.id))
    }

    @Test
    fun reactivatingPausedScheduleWithPastNextRunDate_advancesNextRunDateToFutureWithoutCatchUp() = runTest {
        val bank = repository.createWallet(name = "BCA", type = WalletType.BANK, openingBalance = 500_000L)
        val savings = repository.createWallet(name = "Tabungan", type = WalletType.SAVINGS, openingBalance = null)

        val schedule = repository.createScheduledTransfer(
            ScheduledTransfer(
                id = "sch-pause",
                name = "Nabung",
                fromWalletId = bank.id,
                toWalletId = savings.id,
                amount = 100_000L,
                fee = 0L,
                frequency = ScheduleFrequency.MONTHLY,
                nextRunDate = "2026-12-25",
                dayOfMonth = 31,
                active = true,
                createdAt = 1_700_000_001_000L,
            ),
        )

        // Jeda jadwal, lalu waktu berlalu 3 bulan sehingga nextRunDate (2026-12-25) sudah jauh di masa lalu
        repository.setScheduledTransferActive(schedule.id, false)
        currentToday = "2027-03-10"

        // Aktifkan kembali -> nextRunDate wajib maju ke siklus masa depan (> 2027-03-10)
        repository.setScheduledTransferActive(schedule.id, true)
        val resumed = repository.getScheduledTransferById(schedule.id)!!
        assertTrue(resumed.active)
        assertEquals("2027-03-31", resumed.nextRunDate)
    }
}
