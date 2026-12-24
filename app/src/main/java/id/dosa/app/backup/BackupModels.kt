package id.dosa.app.backup

import id.dosa.app.domain.model.Category
import id.dosa.app.domain.model.ScheduledTransfer
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.Wallet
import kotlinx.serialization.Serializable

data class BackupSnapshot(
    val wallets: List<Wallet>,
    val categories: List<Category>,
    val transactions: List<Transaction>,
    val scheduledTransfers: List<ScheduledTransfer>,
)

data class BackupSummary(
    val walletCount: Int,
    val categoryCount: Int,
    val transactionCount: Int,
    val scheduledTransferCount: Int,
) {
    companion object {
        fun fromSnapshot(snapshot: BackupSnapshot): BackupSummary = BackupSummary(
            walletCount = snapshot.wallets.size,
            categoryCount = snapshot.categories.size,
            transactionCount = snapshot.transactions.size,
            scheduledTransferCount = snapshot.scheduledTransfers.size,
        )
    }
}

enum class BackupErrorCode {
    WEAK_PASSWORD,
    FILE_TOO_LARGE,
    INVALID_FORMAT,
    AUTH_FAILED,
    INVALID_DATA,
    IO_ERROR,
}

class BackupException(
    val code: BackupErrorCode,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

@Serializable
data class BackupDocumentDto(
    val backupFormatVersion: Int,
    val schemaVersion: Int,
    val exportedAt: Long,
    val wallets: List<BackupWalletDto>,
    val categories: List<BackupCategoryDto>,
    val transactions: List<BackupTransactionDto>,
    val scheduledTransfers: List<BackupScheduledTransferDto> = emptyList(),
)

@Serializable
data class BackupWalletDto(
    val id: String,
    val name: String,
    val type: String,
    val archived: Boolean = false,
)

@Serializable
data class BackupCategoryDto(
    val id: String,
    val name: String,
    val type: String,
    val archived: Boolean = false,
)

@Serializable
data class BackupTransactionDto(
    val id: String,
    val type: String,
    val walletId: String,
    val toWalletId: String? = null,
    val categoryId: String? = null,
    val amount: Long,
    val fee: Long = 0L,
    val date: String,
    val createdAt: Long,
    val note: String? = null,
)

@Serializable
data class BackupScheduledTransferDto(
    val id: String,
    val name: String? = null,
    val fromWalletId: String,
    val toWalletId: String,
    val amount: Long,
    val fee: Long = 0L,
    val frequency: String,
    val nextRunDate: String,
    val dayOfMonth: Int? = null,
    val active: Boolean = true,
    val lastExecutedDate: String? = null,
    val createdAt: Long,
)
