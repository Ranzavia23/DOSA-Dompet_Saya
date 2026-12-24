package id.dosa.app.domain.logic

import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.model.WalletType
import org.junit.Assert.assertEquals
import org.junit.Test

class LedgerCalculatorTest {

    private val cashWallet = Wallet(id = "w-cash", name = "Tunai", type = WalletType.CASH)
    private val bankWallet = Wallet(id = "w-bank", name = "BCA", type = WalletType.BANK)
    private val ewallet = Wallet(id = "w-ewallet", name = "GoPay", type = WalletType.EWALLET)

    @Test
    fun walletBalance_withNoTransactions_isZero() {
        val balances = LedgerCalculator.calculateWalletBalances(
            wallets = listOf(cashWallet, bankWallet),
            transactions = emptyList(),
        )

        assertEquals(0L, balances.first { it.wallet.id == cashWallet.id }.balance)
        assertEquals(0L, balances.first { it.wallet.id == bankWallet.id }.balance)
        assertEquals(0L, LedgerCalculator.calculateTotalBalance(balances))
    }

    @Test
    fun openingTransaction_setsInitialBalance_includingZeroOpening() {
        val transactions = listOf(
            tx(id = "t1", type = TransactionType.OPENING, walletId = cashWallet.id, amount = 0L),
            tx(id = "t2", type = TransactionType.OPENING, walletId = bankWallet.id, amount = 1_500_000L),
        )

        val balances = LedgerCalculator.calculateWalletBalances(listOf(cashWallet, bankWallet), transactions)

        assertEquals(0L, balances.first { it.wallet.id == cashWallet.id }.balance)
        assertEquals(1_500_000L, balances.first { it.wallet.id == bankWallet.id }.balance)
        assertEquals(1_500_000L, LedgerCalculator.calculateTotalBalance(balances))
    }

    @Test
    fun transferWithoutFee_doesNotChangeTotalBalance() {
        val initialTransactions = listOf(
            tx(id = "t1", type = TransactionType.OPENING, walletId = cashWallet.id, amount = 500_000L),
            tx(id = "t2", type = TransactionType.OPENING, walletId = bankWallet.id, amount = 1_000_000L),
        )
        val totalBefore = LedgerCalculator.calculateTotalBalance(
            LedgerCalculator.calculateWalletBalances(listOf(cashWallet, bankWallet), initialTransactions),
        )

        val afterTransfer = initialTransactions + tx(
            id = "t3",
            type = TransactionType.TRANSFER,
            walletId = bankWallet.id,
            toWalletId = cashWallet.id,
            amount = 250_000L,
            fee = 0L,
        )
        val balancesAfter = LedgerCalculator.calculateWalletBalances(listOf(cashWallet, bankWallet), afterTransfer)
        val totalAfter = LedgerCalculator.calculateTotalBalance(balancesAfter)

        assertEquals(750_000L, balancesAfter.first { it.wallet.id == cashWallet.id }.balance)
        assertEquals(750_000L, balancesAfter.first { it.wallet.id == bankWallet.id }.balance)
        assertEquals(totalBefore, totalAfter)
    }

    @Test
    fun transferWithFee_reducesTotalBalanceByFeeOnly() {
        val initialTransactions = listOf(
            tx(id = "t1", type = TransactionType.OPENING, walletId = bankWallet.id, amount = 1_000_000L),
            tx(id = "t2", type = TransactionType.OPENING, walletId = ewallet.id, amount = 100_000L),
        )
        val totalBefore = LedgerCalculator.calculateTotalBalance(
            LedgerCalculator.calculateWalletBalances(listOf(bankWallet, ewallet), initialTransactions),
        )

        val fee = 2_500L
        val afterTransfer = initialTransactions + tx(
            id = "t3",
            type = TransactionType.TRANSFER,
            walletId = bankWallet.id,
            toWalletId = ewallet.id,
            amount = 200_000L,
            fee = fee,
        )
        val balancesAfter = LedgerCalculator.calculateWalletBalances(listOf(bankWallet, ewallet), afterTransfer)
        val totalAfter = LedgerCalculator.calculateTotalBalance(balancesAfter)

        assertEquals(797_500L, balancesAfter.first { it.wallet.id == bankWallet.id }.balance)
        assertEquals(300_000L, balancesAfter.first { it.wallet.id == ewallet.id }.balance)
        assertEquals(totalBefore - fee, totalAfter)
    }

    @Test
    fun adjustment_supportsPositiveAndNegativeCorrections() {
        val transactions = listOf(
            tx(id = "t1", type = TransactionType.OPENING, walletId = cashWallet.id, amount = 100_000L),
            tx(id = "t2", type = TransactionType.ADJUSTMENT, walletId = cashWallet.id, amount = -15_000L),
            tx(id = "t3", type = TransactionType.ADJUSTMENT, walletId = cashWallet.id, amount = 5_000L),
        )

        assertEquals(90_000L, LedgerCalculator.calculateWalletBalance(cashWallet.id, transactions))
    }

    @Test
    fun editAmount_changeWallet_andDelete_produceExactBalances() {
        val openingCash = tx(id = "t1", type = TransactionType.OPENING, walletId = cashWallet.id, amount = 500_000L)
        val openingBank = tx(id = "t2", type = TransactionType.OPENING, walletId = bankWallet.id, amount = 1_000_000L)
        val expense = tx(
            id = "t3",
            type = TransactionType.EXPENSE,
            walletId = cashWallet.id,
            categoryId = "c-food",
            amount = 50_000L,
        )

        // 1. Awal
        val step1 = LedgerCalculator.calculateWalletBalances(
            listOf(cashWallet, bankWallet),
            listOf(openingCash, openingBank, expense),
        )
        assertEquals(450_000L, step1.first { it.wallet.id == cashWallet.id }.balance)
        assertEquals(1_000_000L, step1.first { it.wallet.id == bankWallet.id }.balance)
        assertEquals(1_450_000L, LedgerCalculator.calculateTotalBalance(step1))

        // 2. Edit nominal dari 50.000 menjadi 75.000
        val editedAmount = expense.copy(amount = 75_000L)
        val step2 = LedgerCalculator.calculateWalletBalances(
            listOf(cashWallet, bankWallet),
            listOf(openingCash, openingBank, editedAmount),
        )
        assertEquals(425_000L, step2.first { it.wallet.id == cashWallet.id }.balance)
        assertEquals(1_000_000L, step2.first { it.wallet.id == bankWallet.id }.balance)
        assertEquals(1_425_000L, LedgerCalculator.calculateTotalBalance(step2))

        // 3. Ganti dompet dari Tunai ke Bank
        val movedWallet = editedAmount.copy(walletId = bankWallet.id)
        val step3 = LedgerCalculator.calculateWalletBalances(
            listOf(cashWallet, bankWallet),
            listOf(openingCash, openingBank, movedWallet),
        )
        assertEquals(500_000L, step3.first { it.wallet.id == cashWallet.id }.balance)
        assertEquals(925_000L, step3.first { it.wallet.id == bankWallet.id }.balance)
        assertEquals(1_425_000L, LedgerCalculator.calculateTotalBalance(step3))

        // 4. Hapus transaksi pengeluaran
        val step4 = LedgerCalculator.calculateWalletBalances(
            listOf(cashWallet, bankWallet),
            listOf(openingCash, openingBank),
        )
        assertEquals(500_000L, step4.first { it.wallet.id == cashWallet.id }.balance)
        assertEquals(1_000_000L, step4.first { it.wallet.id == bankWallet.id }.balance)
        assertEquals(1_500_000L, LedgerCalculator.calculateTotalBalance(step4))
    }

    @Test
    fun dailySummary_excludesOpeningAdjustmentAndTransferAmount_andIncludesTransferFee() {
        val today = "2026-12-24"
        val yesterday = "2026-12-23"

        val transactions = listOf(
            // Harus diabaikan oleh rekap
            tx(id = "t1", type = TransactionType.OPENING, walletId = cashWallet.id, amount = 1_000_000L, date = today),
            tx(id = "t2", type = TransactionType.ADJUSTMENT, walletId = cashWallet.id, amount = 50_000L, date = today),
            tx(id = "t3", type = TransactionType.ADJUSTMENT, walletId = cashWallet.id, amount = -20_000L, date = today),
            tx(
                id = "t4",
                type = TransactionType.TRANSFER,
                walletId = bankWallet.id,
                toWalletId = cashWallet.id,
                amount = 300_000L,
                fee = 0L,
                date = today,
            ),
            // Transfer dengan fee: hanya fee yang masuk pengeluaran, amount TIDAK
            tx(
                id = "t5",
                type = TransactionType.TRANSFER,
                walletId = bankWallet.id,
                toWalletId = ewallet.id,
                amount = 200_000L,
                fee = 2_500L,
                date = today,
            ),
            // Income & Expense hari ini
            tx(
                id = "t6",
                type = TransactionType.INCOME,
                walletId = bankWallet.id,
                categoryId = "c-salary",
                amount = 500_000L,
                date = today,
            ),
            tx(
                id = "t7",
                type = TransactionType.EXPENSE,
                walletId = cashWallet.id,
                categoryId = "c-food",
                amount = 45_000L,
                date = today,
            ),
            // Tanggal lain tidak boleh ikut terhitung
            tx(
                id = "t8",
                type = TransactionType.INCOME,
                walletId = cashWallet.id,
                categoryId = "c-salary",
                amount = 999_000L,
                date = yesterday,
            ),
            tx(
                id = "t9",
                type = TransactionType.EXPENSE,
                walletId = cashWallet.id,
                categoryId = "c-food",
                amount = 88_000L,
                date = yesterday,
            ),
        )

        val summary = LedgerCalculator.calculateDailySummary(transactions, today)

        assertEquals(today, summary.date)
        assertEquals(500_000L, summary.income)
        assertEquals(47_500L, summary.expense) // 45_000 expense + 2_500 transfer fee
    }

    @Test
    fun archivedWalletWithNonZeroBalance_isStillIncludedInTotalBalance() {
        val archivedWallet = Wallet(
            id = "w-old",
            name = "Dompet Lama",
            type = WalletType.SAVINGS,
            archived = true,
        )
        val transactions = listOf(
            tx(id = "t1", type = TransactionType.OPENING, walletId = cashWallet.id, amount = 200_000L),
            tx(id = "t2", type = TransactionType.OPENING, walletId = archivedWallet.id, amount = 350_000L),
        )

        val balances = LedgerCalculator.calculateWalletBalances(
            wallets = listOf(cashWallet, archivedWallet),
            transactions = transactions,
        )

        assertEquals(550_000L, LedgerCalculator.calculateTotalBalance(balances))
    }

    @Test
    fun largeRupiahAmounts_beyondIntMaxValue_doNotOverflow() {
        val transactions = listOf(
            tx(id = "t1", type = TransactionType.OPENING, walletId = bankWallet.id, amount = 3_000_000_000L),
            tx(
                id = "t2",
                type = TransactionType.INCOME,
                walletId = bankWallet.id,
                categoryId = "c-salary",
                amount = 2_500_000_000L,
            ),
        )

        assertEquals(5_500_000_000L, LedgerCalculator.calculateWalletBalance(bankWallet.id, transactions))
    }

    private fun tx(
        id: String,
        type: TransactionType,
        walletId: String,
        toWalletId: String? = null,
        categoryId: String? = null,
        amount: Long,
        fee: Long = 0L,
        date: String = "2026-12-24",
    ): Transaction = Transaction(
        id = id,
        type = type,
        walletId = walletId,
        toWalletId = toWalletId,
        categoryId = categoryId,
        amount = amount,
        fee = fee,
        date = date,
        createdAt = 1_700_000_000_000L,
    )
}
