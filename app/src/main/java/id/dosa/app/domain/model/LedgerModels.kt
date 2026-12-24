package id.dosa.app.domain.model

data class Wallet(
    val id: String,
    val name: String,
    val type: WalletType,
    val archived: Boolean = false,
)

data class Category(
    val id: String,
    val name: String,
    val type: CategoryType,
    val archived: Boolean = false,
)

data class Transaction(
    val id: String,
    val type: TransactionType,
    val walletId: String,
    val toWalletId: String? = null,
    val categoryId: String? = null,
    val amount: Long,
    val fee: Long = 0L,
    val date: String,
    val createdAt: Long,
    val note: String? = null,
)

data class WalletBalance(
    val wallet: Wallet,
    val balance: Long,
)

data class DailySummary(
    val date: String,
    val income: Long,
    val expense: Long,
)

class DomainValidationException(message: String) : IllegalArgumentException(message)
