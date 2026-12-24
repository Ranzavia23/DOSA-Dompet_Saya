package id.dosa.app.backup

import id.dosa.app.data.repository.FakeCategoryDao
import id.dosa.app.data.repository.FakeScheduledTransferDao
import id.dosa.app.data.repository.FakeTransactionDao
import id.dosa.app.data.repository.FakeTransactionRunner
import id.dosa.app.data.repository.FakeWalletDao
import id.dosa.app.data.repository.RoomLedgerRepository
import id.dosa.app.domain.logic.LedgerCalculator
import id.dosa.app.domain.model.CategoryType
import id.dosa.app.domain.model.ScheduleFrequency
import id.dosa.app.domain.model.ScheduledTransfer
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.WalletType
import id.dosa.app.schedule.ScheduledTransferExecutor
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BackupManagerTest {

    private lateinit var walletDao: FakeWalletDao
    private lateinit var categoryDao: FakeCategoryDao
    private lateinit var transactionDao: FakeTransactionDao
    private lateinit var scheduledTransferDao: FakeScheduledTransferDao
    private lateinit var transactionRunner: FakeTransactionRunner
    private lateinit var repository: RoomLedgerRepository
    private lateinit var sharedMutex: Mutex
    private lateinit var backupManager: BackupManager
    private val crypto = BackupCrypto()

    @Before
    fun setup() {
        walletDao = FakeWalletDao()
        categoryDao = FakeCategoryDao()
        transactionDao = FakeTransactionDao()
        scheduledTransferDao = FakeScheduledTransferDao()
        transactionRunner = FakeTransactionRunner()
        sharedMutex = Mutex()
        repository = RoomLedgerRepository(
            walletDao = walletDao,
            categoryDao = categoryDao,
            transactionDao = transactionDao,
            scheduledTransferDao = scheduledTransferDao,
            transactionRunner = transactionRunner,
            todayProvider = { "2026-12-24" },
            nowProvider = { 1_700_000_000_000L },
        )
        backupManager = BackupManager(
            repository = repository,
            crypto = crypto,
            mutationMutex = sharedMutex,
            nowProvider = { 1_735_020_000_000L },
        )
    }

    @Test
    fun exportAndRestore_fullRoundTrip_replacesDataAtomicallyAndPreservesExactBalancesAndLargeLong() = runTest {
        val bank = repository.createWallet("BCA", WalletType.BANK, openingBalance = 12_500_000_000L)
        val cash = repository.createWallet("Tunai", WalletType.CASH, openingBalance = 500_000L)
        val savings = repository.createWallet("Tabungan", WalletType.SAVINGS, openingBalance = 0L)
        val oldWallet = repository.createWallet("Dompet Lama", WalletType.EWALLET, openingBalance = 75_000L)

        val salary = repository.createCategory("Gaji", CategoryType.INCOME)
        val food = repository.createCategory("Makan", CategoryType.EXPENSE)
        val oldCategory = repository.createCategory("Langganan Lama", CategoryType.EXPENSE)

        repository.addTransaction(
            Transaction(
                id = "tx-inc",
                type = TransactionType.INCOME,
                walletId = bank.id,
                categoryId = salary.id,
                amount = 5_000_000L,
                date = "2026-12-24",
                createdAt = 10L,
                note = "Gaji Desember",
            ),
        )
        repository.addTransaction(
            Transaction(
                id = "tx-exp",
                type = TransactionType.EXPENSE,
                walletId = cash.id,
                categoryId = food.id,
                amount = 45_000L,
                date = "2026-12-24",
                createdAt = 11L,
                note = "Makan siang",
            ),
        )
        repository.addTransaction(
            Transaction(
                id = "tx-exp-archived",
                type = TransactionType.EXPENSE,
                walletId = oldWallet.id,
                categoryId = oldCategory.id,
                amount = 25_000L,
                date = "2026-12-20",
                createdAt = 12L,
            ),
        )
        repository.addTransaction(
            Transaction(
                id = "tx-trf",
                type = TransactionType.TRANSFER,
                walletId = bank.id,
                toWalletId = savings.id,
                amount = 1_000_000L,
                fee = 2_500L,
                date = "2026-12-24",
                createdAt = 13L,
                note = "[Terjadwal] Nabung",
            ),
        )
        repository.addTransaction(
            Transaction(
                id = "tx-adj",
                type = TransactionType.ADJUSTMENT,
                walletId = cash.id,
                amount = -5_000L,
                date = "2026-12-24",
                createdAt = 14L,
                note = "Selisih uang receh",
            ),
        )

        // Arsipkan dompet lama & kategori lama setelah dipakai transaksi historis
        repository.setWalletArchived(oldWallet.id, true)
        repository.setCategoryArchived(oldCategory.id, true)

        repository.createScheduledTransfer(
            ScheduledTransfer(
                id = "sch-active",
                name = "Nabung Rutin",
                fromWalletId = bank.id,
                toWalletId = savings.id,
                amount = 500_000L,
                fee = 2_500L,
                frequency = ScheduleFrequency.MONTHLY,
                nextRunDate = "2027-01-31",
                dayOfMonth = 31,
                active = true,
                lastExecutedDate = "2026-12-24",
                createdAt = 20L,
            ),
        )
        val paused = repository.createScheduledTransfer(
            ScheduledTransfer(
                id = "sch-paused",
                name = "Jeda",
                fromWalletId = cash.id,
                toWalletId = savings.id,
                amount = 10_000L,
                fee = 0L,
                frequency = ScheduleFrequency.DAILY,
                nextRunDate = "2026-12-25",
                active = true,
                createdAt = 21L,
            ),
        )
        repository.setScheduledTransferActive(paused.id, false)

        val snapshotBefore = repository.exportBackupSnapshot()
        val balancesBefore = repository.observeWalletBalances().first().associate { it.wallet.id to it.balance }
        val totalBefore = LedgerCalculator.calculateTotalBalance(repository.observeWalletBalances().first())
        val summaryBefore = repository.getDailySummary("2026-12-24")

        val exportResult = backupManager.exportToBytes("passphrase ku 2026".toCharArray())
        assertEquals(4, exportResult.summary.walletCount)
        assertEquals(3, exportResult.summary.categoryCount)
        assertEquals(9, exportResult.summary.transactionCount) // 4 opening + 5 transaksi
        assertEquals(2, exportResult.summary.scheduledTransferCount)

        // Simulasi uninstall + install ulang dengan seed awal berbeda
        transactionDao.deleteAll()
        scheduledTransferDao.deleteAll()
        categoryDao.deleteAll()
        walletDao.deleteAll()
        repository.createWallet("Seed Sementara", WalletType.CASH, openingBalance = 1_000L)
        repository.createCategory("Kategori Seed", CategoryType.EXPENSE)

        val restoreSummary = backupManager.restoreFromBytes(
            bytes = exportResult.bytes,
            password = "passphrase ku 2026".toCharArray(),
        )
        assertEquals(exportResult.summary, restoreSummary)

        val snapshotAfter = repository.exportBackupSnapshot()
        val balancesAfter = repository.observeWalletBalances().first().associate { it.wallet.id to it.balance }
        val totalAfter = LedgerCalculator.calculateTotalBalance(repository.observeWalletBalances().first())
        val summaryAfter = repository.getDailySummary("2026-12-24")

        assertEquals(snapshotBefore.wallets.toSet(), snapshotAfter.wallets.toSet())
        assertEquals(snapshotBefore.categories.toSet(), snapshotAfter.categories.toSet())
        assertEquals(snapshotBefore.transactions.toSet(), snapshotAfter.transactions.toSet())
        assertEquals(snapshotBefore.scheduledTransfers.toSet(), snapshotAfter.scheduledTransfers.toSet())
        assertEquals(balancesBefore, balancesAfter)
        assertEquals(totalBefore, totalAfter)
        assertEquals(summaryBefore, summaryAfter)
    }

    @Test
    fun exportAndRestore_validBackupWithZeroTransactionsAndZeroSchedules_succeedsWithoutReSeeding() = runTest {
        val soloWallet = repository.createWallet("Dompet Kosong", WalletType.CASH, openingBalance = null)
        val exported = backupManager.exportToBytes("password88".toCharArray())

        // Isi DB lokal dengan data berbeda
        repository.createWallet("Tunai Bawaan", WalletType.CASH, openingBalance = 999_000L)
        repository.createCategory("Makan", CategoryType.EXPENSE)

        val restored = backupManager.restoreFromBytes(exported.bytes, "password88".toCharArray())
        assertEquals(1, restored.walletCount)
        assertEquals(0, restored.categoryCount)
        assertEquals(0, restored.transactionCount)
        assertEquals(0, restored.scheduledTransferCount)

        val after = repository.exportBackupSnapshot()
        assertEquals(listOf(soloWallet.id), after.wallets.map { it.id })
        assertTrue(after.categories.isEmpty())
        assertTrue(after.transactions.isEmpty())
        assertTrue(after.scheduledTransfers.isEmpty())
    }

    @Test
    fun restore_withWrongPasswordCorruptedByteOrBrokenJson_leavesLocalDataUntouched() = runTest {
        val cash = repository.createWallet("Tunai Asli", WalletType.CASH, openingBalance = 250_000L)
        val food = repository.createCategory("Makan", CategoryType.EXPENSE)
        repository.addTransaction(
            Transaction(
                id = "tx-local",
                type = TransactionType.EXPENSE,
                walletId = cash.id,
                categoryId = food.id,
                amount = 30_000L,
                date = "2026-12-24",
                createdAt = 1L,
            ),
        )
        val originalSnapshot = repository.exportBackupSnapshot()

        val validBytes = backupManager.exportToBytes("sandiAsli99".toCharArray()).bytes

        // 1. Password salah
        assertBackupFailure(BackupErrorCode.AUTH_FAILED) {
            backupManager.restoreFromBytes(validBytes, "sandiSalah99".toCharArray())
        }

        // 2. 1 byte korup
        val corrupted = validBytes.copyOf()
        corrupted[corrupted.lastIndex - 3] = (corrupted[corrupted.lastIndex - 3].toInt() xor 0xFF).toByte()
        assertBackupFailure(BackupErrorCode.AUTH_FAILED) {
            backupManager.restoreFromBytes(corrupted, "sandiAsli99".toCharArray())
        }

        // 3. Bukan file backup
        assertBackupFailure(BackupErrorCode.INVALID_FORMAT) {
            backupManager.restoreFromBytes("%PDF-1.7 fake file".toByteArray(), "sandiAsli99".toCharArray())
        }

        // 4. Terenkripsi valid tetapi payload JSON rusak
        val brokenJsonEncrypted = crypto.encrypt("{not-valid-json".toByteArray(), "sandiAsli99".toCharArray())
        assertBackupFailure(BackupErrorCode.INVALID_DATA) {
            backupManager.restoreFromBytes(brokenJsonEncrypted, "sandiAsli99".toCharArray())
        }

        assertEquals(originalSnapshot, repository.exportBackupSnapshot())
    }

    @Test
    fun restore_rejectsOrphanForeignKeysDuplicateOpeningInvalidAmountDecimalAndArchivedActiveSchedule_withoutTouchingDb() = runTest {
        val localWallet = repository.createWallet("Data Lokal Aman", WalletType.BANK, openingBalance = 777_000L)
        val originalSnapshot = repository.exportBackupSnapshot()

        val invalidJsonPayloads = listOf(
            // 1. Orphan transaction.walletId
            """{"backupFormatVersion":1,"schemaVersion":2,"exportedAt":1,"wallets":[{"id":"w1","name":"A","type":"CASH","archived":false}],"categories":[{"id":"c1","name":"Makan","type":"EXPENSE","archived":false}],"transactions":[{"id":"t1","type":"EXPENSE","walletId":"w-missing","categoryId":"c1","amount":1000,"fee":0,"date":"2026-12-24","createdAt":1}],"scheduledTransfers":[]}""",
            // 2. Orphan transaction.toWalletId
            """{"backupFormatVersion":1,"schemaVersion":2,"exportedAt":1,"wallets":[{"id":"w1","name":"A","type":"CASH","archived":false}],"categories":[],"transactions":[{"id":"t1","type":"TRANSFER","walletId":"w1","toWalletId":"w-missing","amount":1000,"fee":0,"date":"2026-12-24","createdAt":1}],"scheduledTransfers":[]}""",
            // 3. Orphan transaction.categoryId
            """{"backupFormatVersion":1,"schemaVersion":2,"exportedAt":1,"wallets":[{"id":"w1","name":"A","type":"CASH","archived":false}],"categories":[],"transactions":[{"id":"t1","type":"EXPENSE","walletId":"w1","categoryId":"c-missing","amount":1000,"fee":0,"date":"2026-12-24","createdAt":1}],"scheduledTransfers":[]}""",
            // 4. Duplicate OPENING on same wallet
            """{"backupFormatVersion":1,"schemaVersion":2,"exportedAt":1,"wallets":[{"id":"w1","name":"A","type":"CASH","archived":false}],"categories":[],"transactions":[{"id":"t1","type":"OPENING","walletId":"w1","amount":1000,"fee":0,"date":"2026-12-24","createdAt":1},{"id":"t2","type":"OPENING","walletId":"w1","amount":2000,"fee":0,"date":"2026-12-24","createdAt":2}],"scheduledTransfers":[]}""",
            // 5. EXPENSE amount <= 0
            """{"backupFormatVersion":1,"schemaVersion":2,"exportedAt":1,"wallets":[{"id":"w1","name":"A","type":"CASH","archived":false}],"categories":[{"id":"c1","name":"Makan","type":"EXPENSE","archived":false}],"transactions":[{"id":"t1","type":"EXPENSE","walletId":"w1","categoryId":"c1","amount":0,"fee":0,"date":"2026-12-24","createdAt":1}],"scheduledTransfers":[]}""",
            // 6. TRANSFER fee < 0
            """{"backupFormatVersion":1,"schemaVersion":2,"exportedAt":1,"wallets":[{"id":"w1","name":"A","type":"CASH","archived":false},{"id":"w2","name":"B","type":"BANK","archived":false}],"categories":[],"transactions":[{"id":"t1","type":"TRANSFER","walletId":"w1","toWalletId":"w2","amount":1000,"fee":-500,"date":"2026-12-24","createdAt":1}],"scheduledTransfers":[]}""",
            // 7. Invalid date 2026-02-30
            """{"backupFormatVersion":1,"schemaVersion":2,"exportedAt":1,"wallets":[{"id":"w1","name":"A","type":"CASH","archived":false}],"categories":[{"id":"c1","name":"Makan","type":"EXPENSE","archived":false}],"transactions":[{"id":"t1","type":"EXPENSE","walletId":"w1","categoryId":"c1","amount":1000,"fee":0,"date":"2026-02-30","createdAt":1}],"scheduledTransfers":[]}""",
            // 8. Active ScheduledTransfer pointing to archived wallet
            """{"backupFormatVersion":1,"schemaVersion":2,"exportedAt":1,"wallets":[{"id":"w1","name":"A","type":"BANK","archived":true},{"id":"w2","name":"B","type":"SAVINGS","archived":false}],"categories":[],"transactions":[],"scheduledTransfers":[{"id":"s1","fromWalletId":"w1","toWalletId":"w2","amount":50000,"fee":0,"frequency":"MONTHLY","nextRunDate":"2026-12-25","dayOfMonth":25,"active":true,"createdAt":1}]}""",
            // 9. Unsupported future schemaVersion
            """{"backupFormatVersion":1,"schemaVersion":99,"exportedAt":1,"wallets":[],"categories":[],"transactions":[],"scheduledTransfers":[]}""",
            // 10. Non-integer Float/Double nominal in JSON
            """{"backupFormatVersion":1,"schemaVersion":2,"exportedAt":1,"wallets":[{"id":"w1","name":"A","type":"CASH","archived":false}],"categories":[],"transactions":[{"id":"t1","type":"OPENING","walletId":"w1","amount":1000.5,"fee":0,"date":"2026-12-24","createdAt":1}],"scheduledTransfers":[]}""",
            // 11. Duplicate wallet UUID
            """{"backupFormatVersion":1,"schemaVersion":2,"exportedAt":1,"wallets":[{"id":"w1","name":"A","type":"CASH","archived":false},{"id":"w1","name":"B","type":"BANK","archived":false}],"categories":[],"transactions":[],"scheduledTransfers":[]}""",
        )

        // Uji seluruh kasus lewat BackupCodec secara cepat, plus kasus end-to-end terenkripsi
        for ((index, json) in invalidJsonPayloads.withIndex()) {
            var rejected = false
            try {
                BackupCodec.decodeAndValidate(json)
            } catch (e: BackupException) {
                rejected = e.code == BackupErrorCode.INVALID_DATA
            }
            assertTrue("Kasus invalid ke-${index + 1} wajib ditolak oleh BackupCodec", rejected)
        }

        // Uji end-to-end terenkripsi penuh (orphan FK) untuk memastikan DB tidak tersentuh
        val encryptedInvalid = crypto.encrypt(
            invalidJsonPayloads.first().toByteArray(Charsets.UTF_8),
            "sandiTest123".toCharArray(),
        )
        assertBackupFailure(BackupErrorCode.INVALID_DATA) {
            backupManager.restoreFromBytes(encryptedInvalid, "sandiTest123".toCharArray())
        }

        assertEquals(originalSnapshot, repository.exportBackupSnapshot())
        assertEquals(777_000L, repository.observeWalletBalances().first().first { it.wallet.id == localWallet.id }.balance)
    }

    @Test
    fun restore_sharesMutexWithScheduledTransferExecutor_soOperationsSerializeSafely() = runTest {
        val bank = repository.createWallet("BCA", WalletType.BANK, openingBalance = 500_000L)
        val savings = repository.createWallet("Tabungan", WalletType.SAVINGS, openingBalance = 0L)
        repository.createScheduledTransfer(
            ScheduledTransfer(
                id = "sch-sync",
                name = "Auto",
                fromWalletId = bank.id,
                toWalletId = savings.id,
                amount = 100_000L,
                fee = 0L,
                frequency = ScheduleFrequency.DAILY,
                nextRunDate = "2026-12-24",
                active = true,
                createdAt = 1L,
            ),
        )
        val backup = backupManager.exportToBytes("syncPassword1".toCharArray())

        val executor = ScheduledTransferExecutor(
            walletDao = walletDao,
            transactionDao = transactionDao,
            scheduledTransferDao = scheduledTransferDao,
            transactionRunner = transactionRunner,
            eventNotifier = {},
            todayProvider = { LocalDate.of(2026, 12, 24) },
            executionMutex = sharedMutex,
        )

        awaitAll(
            async { backupManager.restoreFromBytes(backup.bytes, "syncPassword1".toCharArray()) },
            async { executor.processDueSchedules() },
        )

        // Tidak ada exception/korupsi state, total kekayaan lintas dompet tetap konsisten 500.000
        val balances = repository.observeWalletBalances().first()
        assertEquals(500_000L, LedgerCalculator.calculateTotalBalance(balances))
    }

    private suspend fun assertBackupFailure(expected: BackupErrorCode, block: suspend () -> Unit) {
        var actual: BackupErrorCode? = null
        try {
            block()
        } catch (e: BackupException) {
            actual = e.code
        }
        assertEquals(expected, actual)
    }
}
