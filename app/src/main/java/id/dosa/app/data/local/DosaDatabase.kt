package id.dosa.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import id.dosa.app.data.local.dao.CategoryDao
import id.dosa.app.data.local.dao.TransactionDao
import id.dosa.app.data.local.dao.WalletDao
import id.dosa.app.data.local.entity.CategoryEntity
import id.dosa.app.data.local.entity.TransactionEntity
import id.dosa.app.data.local.entity.WalletEntity
import id.dosa.app.data.security.DatabasePassphraseManager
import id.dosa.app.domain.repository.TransactionRunner
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        WalletEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class DosaDatabase : RoomDatabase() {
    abstract fun walletDao(): WalletDao
    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao

    companion object {
        private const val DB_NAME = "dosa.db"

        fun create(
            context: Context,
            passphraseManager: DatabasePassphraseManager,
        ): DosaDatabase {
            System.loadLibrary("sqlcipher")
            val openHelperFactory = passphraseManager.withPassphrase { passphrase ->
                // Serahkan salinan tersendiri ke SupportOpenHelperFactory karena Room membuka DB secara lazy;
                // buffer sementara milik aplikasi dibersihkan (fill(0)) segera di blok finally withPassphrase.
                SupportOpenHelperFactory(passphrase.copyOf())
            }

            return Room.databaseBuilder(
                context.applicationContext,
                DosaDatabase::class.java,
                DB_NAME,
            )
                .openHelperFactory(openHelperFactory)
                .addCallback(SeedDatabaseCallback)
                .build()
        }
    }
}

private object SeedDatabaseCallback : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        db.beginTransaction()
        try {
            for (wallet in DefaultSeedData.createInitialWallets()) {
                db.execSQL(
                    "INSERT INTO wallets (id, name, type, archived) VALUES (?, ?, ?, ?)",
                    arrayOf<Any>(wallet.id, wallet.name, wallet.type.name, if (wallet.archived) 1 else 0),
                )
            }
            for (category in DefaultSeedData.createInitialCategories()) {
                db.execSQL(
                    "INSERT INTO categories (id, name, type, archived) VALUES (?, ?, ?, ?)",
                    arrayOf<Any>(category.id, category.name, category.type.name, if (category.archived) 1 else 0),
                )
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}

class RoomTransactionRunner(
    private val database: RoomDatabase,
) : TransactionRunner {
    override suspend fun <R> runInTransaction(block: suspend () -> R): R =
        database.withTransaction(block)
}
