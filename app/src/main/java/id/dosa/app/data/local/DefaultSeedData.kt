package id.dosa.app.data.local

import id.dosa.app.data.local.entity.CategoryEntity
import id.dosa.app.data.local.entity.WalletEntity
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.WalletType
import java.util.UUID

object DefaultSeedData {

    fun createInitialWallets(): List<WalletEntity> = listOf(
        WalletEntity(
            id = UUID.randomUUID().toString(),
            name = "Tunai",
            type = WalletType.CASH,
            archived = false,
        ),
    )

    fun createInitialCategories(): List<CategoryEntity> = listOf(
        // Pengeluaran
        CategoryEntity(UUID.randomUUID().toString(), "Makan & Minum", CategoryType.EXPENSE, false),
        CategoryEntity(UUID.randomUUID().toString(), "Transportasi", CategoryType.EXPENSE, false),
        CategoryEntity(UUID.randomUUID().toString(), "Belanja", CategoryType.EXPENSE, false),
        CategoryEntity(UUID.randomUUID().toString(), "Tagihan", CategoryType.EXPENSE, false),
        CategoryEntity(UUID.randomUUID().toString(), "Lainnya", CategoryType.EXPENSE, false),
        // Pemasukan
        CategoryEntity(UUID.randomUUID().toString(), "Uang Saku", CategoryType.INCOME, false),
        CategoryEntity(UUID.randomUUID().toString(), "Gaji", CategoryType.INCOME, false),
        CategoryEntity(UUID.randomUUID().toString(), "Lainnya", CategoryType.INCOME, false),
    )
}
