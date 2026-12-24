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

enum class ChartPeriod(val label: String) {
    THIS_MONTH("Bulan Ini"),
    TODAY("Hari Ini"),
}

data class CategoryBreakdownItem(
    val categoryId: String?,
    val label: String,
    val amount: Long,
    val isTransferFee: Boolean = false,
)

data class CategoryBreakdown(
    val categoryType: CategoryType,
    val period: ChartPeriod,
    val total: Long,
    val items: List<CategoryBreakdownItem>,
)

data class ScheduledTransfer(
    val id: String,
    val name: String? = null,
    val fromWalletId: String,
    val toWalletId: String,
    val amount: Long,
    val fee: Long = 0L,
    val frequency: ScheduleFrequency,
    val nextRunDate: String,
    val dayOfMonth: Int? = null,
    val active: Boolean = true,
    val lastExecutedDate: String? = null,
    val createdAt: Long,
)

class DomainValidationException(message: String) : IllegalArgumentException(message)
