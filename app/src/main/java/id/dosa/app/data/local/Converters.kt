package id.dosa.app.data.local

import androidx.room.TypeConverter
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.ScheduleFrequency
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.WalletType

class Converters {
    @TypeConverter
    fun fromWalletType(value: WalletType): String = value.name

    @TypeConverter
    fun toWalletType(value: String): WalletType = WalletType.valueOf(value)

    @TypeConverter
    fun fromCategoryType(value: CategoryType): String = value.name

    @TypeConverter
    fun toCategoryType(value: String): CategoryType = CategoryType.valueOf(value)

    @TypeConverter
    fun fromTransactionType(value: TransactionType): String = value.name

    @TypeConverter
    fun toTransactionType(value: String): TransactionType = TransactionType.valueOf(value)

    @TypeConverter
    fun fromScheduleFrequency(value: ScheduleFrequency): String = value.name

    @TypeConverter
    fun toScheduleFrequency(value: String): ScheduleFrequency = ScheduleFrequency.valueOf(value)
}
