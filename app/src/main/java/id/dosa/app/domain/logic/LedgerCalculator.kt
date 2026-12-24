package id.dosa.app.domain.logic

import id.dosa.app.domain.model.DailySummary
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.model.WalletBalance

object LedgerCalculator {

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
}
