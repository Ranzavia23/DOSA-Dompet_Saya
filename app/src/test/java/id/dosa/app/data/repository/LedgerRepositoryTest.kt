package id.dosa.app.data.repository

import id.dosa.app.domain.logic.LedgerCalculator
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.DomainValidationException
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
    private lateinit var transactionRunner: FakeTransactionRunner
    private lateinit var repository: RoomLedgerRepository

    @Before
    fun setup() {
        walletDao = FakeWalletDao()
        categoryDao = FakeCategoryDao()
        transactionDao = FakeTransactionDao()
        transactionRunner = FakeTransactionRunner()
        repository = RoomLedgerRepository(
            walletDao = walletDao,
            categoryDao = categoryDao,
            transactionDao = transactionDao,
            transactionRunner = transactionRunner,
            todayProvider = { "2026-12-24" },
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

        // Tidak boleh memindahkan OPENING ke dompet lain yang sudah punya OPENING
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

        // Transaksi baru dengan dompet/kategori terarsip harus ditolak
        var addRejected = false
        try {
            repository.addTransaction(tx.copy(id = "tx-2"))
        } catch (_: DomainValidationException) {
            addRejected = true
        }
        assertTrue(addRejected)

        // Edit transaksi lama tetap boleh jika dompet/kategori terarsip yang sama dipertahankan
        repository.updateTransaction(tx.copy(amount = 25_000L, note = "Koreksi nominal"))
        val edited = repository.getTransactionById(tx.id)
        assertNotNull(edited)
        assertEquals(25_000L, edited?.amount)

        // Edit transaksi lama juga boleh pindah ke dompet/kategori aktif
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

        // Cek saldo & rekap awal
        var balances = repository.observeWalletBalances().first()
        assertEquals(655_000L, balances.first { it.wallet.id == cash.id }.balance) // 500k - 40k + 200k - 5k
        assertEquals(1_097_500L, balances.first { it.wallet.id == bank.id }.balance) // 1000k + 300k - 202.5k
        assertEquals(1_752_500L, LedgerCalculator.calculateTotalBalance(balances))

        var summary = repository.observeDailySummary(today).first()
        assertEquals(300_000L, summary.income)
        assertEquals(42_500L, summary.expense) // 40k + 2.5k fee; opening, adjustment, transfer amount tidak ikut

        // Edit nominal expense + ganti dompet ke bank
        repository.updateTransaction(expense.copy(walletId = bank.id, amount = 60_000L))
        balances = repository.observeWalletBalances().first()
        assertEquals(695_000L, balances.first { it.wallet.id == cash.id }.balance)
        assertEquals(1_037_500L, balances.first { it.wallet.id == bank.id }.balance)
        assertEquals(1_732_500L, LedgerCalculator.calculateTotalBalance(balances))

        summary = repository.observeDailySummary(today).first()
        assertEquals(62_500L, summary.expense)

        // Hapus transfer
        repository.deleteTransaction(transfer.id)
        balances = repository.observeWalletBalances().first()
        assertEquals(495_000L, balances.first { it.wallet.id == cash.id }.balance)
        assertEquals(1_240_000L, balances.first { it.wallet.id == bank.id }.balance)
        assertEquals(1_735_000L, LedgerCalculator.calculateTotalBalance(balances))

        summary = repository.observeDailySummary(today).first()
        assertEquals(60_000L, summary.expense)
    }
}
