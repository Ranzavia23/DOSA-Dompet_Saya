package id.dosa.app.domain.logic

import id.dosa.app.domain.model.Category
import id.dosa.app.domain.model.CategoryBreakdown
import id.dosa.app.domain.model.CategoryBreakdownItem
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.ChartPeriod
import id.dosa.app.domain.model.DailySummary
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.model.WalletBalance

object LedgerCalculator {

    private const val TRANSFER_FEE_LABEL = "Biaya Transfer"

    fun calculateWalletBalance(walletId: String, transactions: List<Transaction>): Long {
        var balance = 0L
        for (tx in transactions) {
            if (tx.walletId == walletId) {
                balance += when (tx.type) {
                    TransactionType.OPENING -> tx.amount
                    TransactionType.INCOME -> tx.amount
                    TransactionType.EXPENSE -> -tx.amount
                    TransactionType.TRANSFER -> -(tx.amount + tx.fee)
                    TransactionType.ADJUSTMENT -> tx.amount
                }
            }
            if (tx.type == TransactionType.TRANSFER && tx.toWalletId == walletId) {
                balance += tx.amount
            }
        }
        return balance
    }

    fun calculateWalletBalances(
        wallets: List<Wallet>,
        transactions: List<Transaction>,
    ): List<WalletBalance> {
        val balanceByWalletId = HashMap<String, Long>(wallets.size)
        for (tx in transactions) {
            val sourceDelta = when (tx.type) {
                TransactionType.OPENING -> tx.amount
                TransactionType.INCOME -> tx.amount
                TransactionType.EXPENSE -> -tx.amount
                TransactionType.TRANSFER -> -(tx.amount + tx.fee)
                TransactionType.ADJUSTMENT -> tx.amount
            }
            balanceByWalletId[tx.walletId] = (balanceByWalletId[tx.walletId] ?: 0L) + sourceDelta

            if (tx.type == TransactionType.TRANSFER && tx.toWalletId != null) {
                balanceByWalletId[tx.toWalletId] = (balanceByWalletId[tx.toWalletId] ?: 0L) + tx.amount
            }
        }
        return wallets.map { wallet ->
            WalletBalance(
                wallet = wallet,
                balance = balanceByWalletId[wallet.id] ?: 0L,
            )
        }
    }

    /**
     * Total saldo menghitung seluruh dompet (termasuk dompet terarsip)
     * agar total kekayaan tetap konsisten secara akuntansi.
     */
    fun calculateTotalBalance(walletBalances: List<WalletBalance>): Long {
        var total = 0L
        for (item in walletBalances) {
            total += item.balance
        }
        return total
    }

    fun calculateDailySummary(transactions: List<Transaction>, targetDate: String): DailySummary {
        var income = 0L
        var expense = 0L
        for (tx in transactions) {
            if (tx.date != targetDate) continue
            when (tx.type) {
                TransactionType.INCOME -> income += tx.amount
                TransactionType.EXPENSE -> expense += tx.amount
                TransactionType.TRANSFER -> expense += tx.fee
                TransactionType.OPENING,
                TransactionType.ADJUSTMENT,
                -> Unit
            }
        }
        return DailySummary(
            date = targetDate,
            income = income,
            expense = expense,
        )
    }

    fun calculateCategoryBreakdown(
        transactions: List<Transaction>,
        categories: List<Category>,
        categoryType: CategoryType,
        period: ChartPeriod,
        todayDate: String,
    ): CategoryBreakdown {
        val categoryNameById = categories.associate { it.id to it.name }
        val amountByCategoryId = LinkedHashMap<String, Long>()
        var transferFeeTotal = 0L

        for (tx in transactions) {
            val inPeriod = when (period) {
                ChartPeriod.TODAY -> tx.date == todayDate
                ChartPeriod.THIS_MONTH ->
                    todayDate.length >= 7 &&
                        tx.date.length >= 7 &&
                        tx.date.regionMatches(0, todayDate, 0, 7)
            }
            if (!inPeriod) continue

            when (categoryType) {
                CategoryType.INCOME -> {
                    if (tx.type == TransactionType.INCOME) {
                        val key = tx.categoryId ?: ""
                        amountByCategoryId[key] = (amountByCategoryId[key] ?: 0L) + tx.amount
                    }
                }

                CategoryType.EXPENSE -> {
                    when (tx.type) {
                        TransactionType.EXPENSE -> {
                            val key = tx.categoryId ?: ""
                            amountByCategoryId[key] = (amountByCategoryId[key] ?: 0L) + tx.amount
                        }

                        TransactionType.TRANSFER -> {
                            if (tx.fee > 0L) {
                                transferFeeTotal += tx.fee
                            }
                        }

                        TransactionType.OPENING,
                        TransactionType.INCOME,
                        TransactionType.ADJUSTMENT,
                        -> Unit
                    }
                }
            }
        }

        val items = ArrayList<CategoryBreakdownItem>(amountByCategoryId.size + 1)
        for ((categoryId, amount) in amountByCategoryId) {
            if (amount <= 0L) continue
            val label = categoryNameById[categoryId] ?: "Lainnya"
            items.add(
                CategoryBreakdownItem(
                    categoryId = categoryId.ifEmpty { null },
                    label = label,
                    amount = amount,
                    isTransferFee = false,
                ),
            )
        }
        if (categoryType == CategoryType.EXPENSE && transferFeeTotal > 0L) {
            items.add(
                CategoryBreakdownItem(
                    categoryId = null,
                    label = TRANSFER_FEE_LABEL,
                    amount = transferFeeTotal,
                    isTransferFee = true,
                ),
            )
        }

        items.sortWith(
            compareByDescending<CategoryBreakdownItem> { it.amount }
                .thenBy { it.label.lowercase() },
        )

        var total = 0L
        for (item in items) {
            total += item.amount
        }

        return CategoryBreakdown(
            categoryType = categoryType,
            period = period,
            total = total,
            items = items,
        )
    }
}
