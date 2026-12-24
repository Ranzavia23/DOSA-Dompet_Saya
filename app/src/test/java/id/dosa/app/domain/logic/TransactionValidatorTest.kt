package id.dosa.app.domain.logic

import id.dosa.app.domain.model.Category
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.DomainValidationException
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.model.WalletType
import org.junit.Assert.assertThrows
import org.junit.Test

class TransactionValidatorTest {

    private val cashWallet = Wallet("w-cash", "Tunai", WalletType.CASH)
    private val bankWallet = Wallet("w-bank", "BCA", WalletType.BANK)
    private val archivedWallet = Wallet("w-arch", "Lama", WalletType.SAVINGS, archived = true)
    private val incomeCategory = Category("c-inc", "Gaji", CategoryType.INCOME)
    private val expenseCategory = Category("c-exp", "Makan & Minum", CategoryType.EXPENSE)
    private val archivedExpenseCategory = Category("c-arch", "Lama", CategoryType.EXPENSE, archived = true)

    @Test
    fun opening_acceptsZeroAndPositive_rejectsNegativeAndExtras() {
        TransactionValidator.validate(
            transaction = baseTx(TransactionType.OPENING, amount = 0L),
            wallet = cashWallet,
            toWallet = null,
            category = null,
        )
        TransactionValidator.validate(
            transaction = baseTx(TransactionType.OPENING, amount = 100_000L),
            wallet = cashWallet,
            toWallet = null,
            category = null,
        )

        assertThrows(DomainValidationException::class.java) {
            TransactionValidator.validate(
                transaction = baseTx(TransactionType.OPENING, amount = -1L),
                wallet = cashWallet,
                toWallet = null,
                category = null,
            )
        }
        assertThrows(DomainValidationException::class.java) {
            TransactionValidator.validate(
                transaction = baseTx(TransactionType.OPENING, amount = 10_000L, fee = 1_000L),
                wallet = cashWallet,
                toWallet = null,
                category = null,
            )
        }
        assertThrows(DomainValidationException::class.java) {
            TransactionValidator.validate(
                transaction = baseTx(TransactionType.OPENING, amount = 10_000L, categoryId = incomeCategory.id),
                wallet = cashWallet,
                toWallet = null,
                category = incomeCategory,
            )
        }
    }

    @Test
    fun income_requiresPositiveAmountAndIncomeCategory() {
        TransactionValidator.validate(
            transaction = baseTx(TransactionType.INCOME, amount = 50_000L, categoryId = incomeCategory.id),
            wallet = cashWallet,
            toWallet = null,
            category = incomeCategory,
        )

        assertThrows(DomainValidationException::class.java) {
            TransactionValidator.validate(
                transaction = baseTx(TransactionType.INCOME, amount = 0L, categoryId = incomeCategory.id),
                wallet = cashWallet,
                toWallet = null,
                category = incomeCategory,
            )
        }
        assertThrows(DomainValidationException::class.java) {
            TransactionValidator.validate(
                transaction = baseTx(TransactionType.INCOME, amount = 50_000L, categoryId = null),
                wallet = cashWallet,
                toWallet = null,
                category = null,
            )
        }
        assertThrows(DomainValidationException::class.java) {
            TransactionValidator.validate(
                transaction = baseTx(TransactionType.INCOME, amount = 50_000L, categoryId = expenseCategory.id),
                wallet = cashWallet,
                toWallet = null,
                category = expenseCategory,
            )
        }
    }

    @Test
    fun expense_requiresPositiveAmountAndExpenseCategory() {
        TransactionValidator.validate(
            transaction = baseTx(TransactionType.EXPENSE, amount = 25_000L, categoryId = expenseCategory.id),
            wallet = cashWallet,
            toWallet = null,
            category = expenseCategory,
        )

        assertThrows(DomainValidationException::class.java) {
            TransactionValidator.validate(
                transaction = baseTx(TransactionType.EXPENSE, amount = -25_000L, categoryId = expenseCategory.id),
                wallet = cashWallet,
                toWallet = null,
                category = expenseCategory,
            )
        }
        assertThrows(DomainValidationException::class.java) {
            TransactionValidator.validate(
                transaction = baseTx(TransactionType.EXPENSE, amount = 25_000L, categoryId = incomeCategory.id),
                wallet = cashWallet,
                toWallet = null,
                category = incomeCategory,
            )
        }
        assertThrows(DomainValidationException::class.java) {
            TransactionValidator.validate(
                transaction = baseTx(TransactionType.EXPENSE, amount = 25_000L, fee = 500L, categoryId = expenseCategory.id),
                wallet = cashWallet,
                toWallet = null,
                category = expenseCategory,
            )
        }
    }

    @Test
    fun transfer_requiresDifferentWallets_positiveAmount_nonNegativeFee_andNoCategory() {
        TransactionValidator.validate(
            transaction = baseTx(
                TransactionType.TRANSFER,
                amount = 100_000L,
                fee = 2_500L,
                toWalletId = bankWallet.id,
            ),
            wallet = cashWallet,
            toWallet = bankWallet,
            category = null,
        )

        assertThrows(DomainValidationException::class.java) {
            TransactionValidator.validate(
                transaction = baseTx(
                    TransactionType.TRANSFER,
                    amount = 100_000L,
                    toWalletId = cashWallet.id,
                ),
                wallet = cashWallet,
                toWallet = cashWallet,
                category = null,
            )
        }
        assertThrows(DomainValidationException::class.java) {
            TransactionValidator.validate(
                transaction = baseTx(
                    TransactionType.TRANSFER,
                    amount = 100_000L,
                    fee = -100L,
                    toWalletId = bankWallet.id,
                ),
                wallet = cashWallet,
                toWallet = bankWallet,
                category = null,
            )
        }
        assertThrows(DomainValidationException::class.java) {
            TransactionValidator.validate(
                transaction = baseTx(
                    TransactionType.TRANSFER,
                    amount = 100_000L,
                    toWalletId = bankWallet.id,
                    categoryId = expenseCategory.id,
                ),
                wallet = cashWallet,
                toWallet = bankWallet,
                category = expenseCategory,
            )
        }
    }

    @Test
    fun adjustment_acceptsNonZero_rejectsZero() {
        TransactionValidator.validate(
            transaction = baseTx(TransactionType.ADJUSTMENT, amount = 10_000L),
            wallet = cashWallet,
            toWallet = null,
            category = null,
        )
        TransactionValidator.validate(
            transaction = baseTx(TransactionType.ADJUSTMENT, amount = -10_000L),
            wallet = cashWallet,
            toWallet = null,
            category = null,
        )

        assertThrows(DomainValidationException::class.java) {
            TransactionValidator.validate(
                transaction = baseTx(TransactionType.ADJUSTMENT, amount = 0L),
                wallet = cashWallet,
                toWallet = null,
                category = null,
            )
        }
    }

    @Test
    fun date_validatesStrictIsoLocalDateFormat() {
        TransactionValidator.validate(
            transaction = baseTx(TransactionType.ADJUSTMENT, amount = 5_000L, date = "2024-02-29"),
            wallet = cashWallet,
            toWallet = null,
            category = null,
        )

        listOf("2026-02-30", "24-12-2026", "2026-13-01", "", "2026/12/24").forEach { invalidDate ->
            assertThrows("Expected invalid date: $invalidDate", DomainValidationException::class.java) {
                TransactionValidator.validate(
                    transaction = baseTx(TransactionType.ADJUSTMENT, amount = 5_000L, date = invalidDate),
                    wallet = cashWallet,
                    toWallet = null,
                    category = null,
                )
            }
        }
    }

    @Test
    fun archivedEntities_rejectedForNewTransaction_allowedWhenPreservedOnEdit() {
        val newWithArchivedWallet = baseTx(
            TransactionType.EXPENSE,
            walletId = archivedWallet.id,
            categoryId = expenseCategory.id,
            amount = 10_000L,
        )
        assertThrows(DomainValidationException::class.java) {
            TransactionValidator.validate(
                transaction = newWithArchivedWallet,
                wallet = archivedWallet,
                toWallet = null,
                category = expenseCategory,
                existingTransaction = null,
            )
        }

        // Edit transaksi lama yang memang sudah memakai dompet & kategori terarsip
        val existing = baseTx(
            TransactionType.EXPENSE,
            walletId = archivedWallet.id,
            categoryId = archivedExpenseCategory.id,
            amount = 10_000L,
        )
        TransactionValidator.validate(
            transaction = existing.copy(amount = 15_000L),
            wallet = archivedWallet,
            toWallet = null,
            category = archivedExpenseCategory,
            existingTransaction = existing,
        )
    }

    private fun baseTx(
        type: TransactionType,
        walletId: String = cashWallet.id,
        toWalletId: String? = null,
        categoryId: String? = null,
        amount: Long,
        fee: Long = 0L,
        date: String = "2026-12-24",
    ): Transaction = Transaction(
        id = "tx-1",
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
