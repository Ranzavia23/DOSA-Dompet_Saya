package id.dosa.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import id.dosa.app.domain.model.Category
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.ScheduleFrequency
import id.dosa.app.domain.model.ScheduledTransfer
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.Wallet
import id.dosa.app.domain.model.WalletType

@Entity(tableName = "wallets")
data class WalletEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: WalletType,
    val archived: Boolean = false,
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: CategoryType,
    val archived: Boolean = false,
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["walletId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["toWalletId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["walletId"]),
        Index(value = ["toWalletId"]),
        Index(value = ["categoryId"]),
        Index(value = ["date", "createdAt"]),
    ],
)
data class TransactionEntity(
    @PrimaryKey val id: String,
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

@Entity(
    tableName = "scheduled_transfers",
    foreignKeys = [
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["fromWalletId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = WalletEntity::class,
            parentColumns = ["id"],
            childColumns = ["toWalletId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["fromWalletId"]),
        Index(value = ["toWalletId"]),
        Index(value = ["active", "nextRunDate"]),
    ],
)
data class ScheduledTransferEntity(
    @PrimaryKey val id: String,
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

fun WalletEntity.toDomain(): Wallet = Wallet(
    id = id,
    name = name,
    type = type,
    archived = archived,
)

fun Wallet.toEntity(): WalletEntity = WalletEntity(
    id = id,
    name = name,
    type = type,
    archived = archived,
)

fun CategoryEntity.toDomain(): Category = Category(
    id = id,
    name = name,
    type = type,
    archived = archived,
)

fun Category.toEntity(): CategoryEntity = CategoryEntity(
    id = id,
    name = name,
    type = type,
    archived = archived,
)

fun TransactionEntity.toDomain(): Transaction = Transaction(
    id = id,
    type = type,
    walletId = walletId,
    toWalletId = toWalletId,
    categoryId = categoryId,
    amount = amount,
    fee = fee,
    date = date,
    createdAt = createdAt,
    note = note,
)

fun Transaction.toEntity(): TransactionEntity = TransactionEntity(
    id = id,
    type = type,
    walletId = walletId,
    toWalletId = toWalletId,
    categoryId = categoryId,
    amount = amount,
    fee = fee,
    date = date,
    createdAt = createdAt,
    note = note,
)

fun ScheduledTransferEntity.toDomain(): ScheduledTransfer = ScheduledTransfer(
    id = id,
    name = name,
    fromWalletId = fromWalletId,
    toWalletId = toWalletId,
    amount = amount,
    fee = fee,
    frequency = frequency,
    nextRunDate = nextRunDate,
    dayOfMonth = dayOfMonth,
    active = active,
    lastExecutedDate = lastExecutedDate,
    createdAt = createdAt,
)

fun ScheduledTransfer.toEntity(): ScheduledTransferEntity = ScheduledTransferEntity(
    id = id,
    name = name,
    fromWalletId = fromWalletId,
    toWalletId = toWalletId,
    amount = amount,
    fee = fee,
    frequency = frequency,
    nextRunDate = nextRunDate,
    dayOfMonth = dayOfMonth,
    active = active,
    lastExecutedDate = lastExecutedDate,
    createdAt = createdAt,
)
