package id.dosa.app.schedule

import id.dosa.app.data.local.entity.ScheduledTransferEntity
import id.dosa.app.data.local.entity.TransactionEntity
import id.dosa.app.data.local.entity.WalletEntity
import id.dosa.app.data.repository.FakeScheduledTransferDao
import id.dosa.app.data.repository.FakeTransactionDao
import id.dosa.app.data.repository.FakeTransactionRunner
import id.dosa.app.data.repository.FakeWalletDao
import id.dosa.app.domain.logic.LedgerCalculator
import id.dosa.app.domain.model.ScheduleFrequency
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.domain.model.WalletType
import id.dosa.app.data.local.entity.toDomain
import id.dosa.app.notification.NotificationPermissionHelper
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduledTransferLogicTest {

    @Test
    fun advanceOneCycle_dailyWeeklyAndMonthly31WithLeapYear() {
        assertEquals(
            LocalDate.of(2026, 12, 25),
            ScheduledTransferDateCalculator.advanceOneCycle(
                LocalDate.of(2026, 12, 24),
                ScheduleFrequency.DAILY,
                null,
            ),
        )
        assertEquals(
            LocalDate.of(2026, 12, 31),
            ScheduledTransferDateCalculator.advanceOneCycle(
                LocalDate.of(2026, 12, 24),
                ScheduleFrequency.WEEKLY,
                null,
            ),
        )

        // Tanggal 31 Jan -> 28 Feb 2026 -> kembali ke 31 Mar 2026 -> 30 Apr 2026
        val feb2026 = ScheduledTransferDateCalculator.advanceOneCycle(
            LocalDate.of(2026, 1, 31),
            ScheduleFrequency.MONTHLY,
            anchorDayOfMonth = 31,
        )
        assertEquals(LocalDate.of(2026, 2, 28), feb2026)

        val mar2026 = ScheduledTransferDateCalculator.advanceOneCycle(
            feb2026,
            ScheduleFrequency.MONTHLY,
            anchorDayOfMonth = 31,
        )
        assertEquals(LocalDate.of(2026, 3, 31), mar2026)

        val apr2026 = ScheduledTransferDateCalculator.advanceOneCycle(
            mar2026,
            ScheduleFrequency.MONTHLY,
            anchorDayOfMonth = 31,
        )
        assertEquals(LocalDate.of(2026, 4, 30), apr2026)

        // Tahun kabisat 2024: 31 Jan -> 29 Feb -> 31 Mar
        val feb2024 = ScheduledTransferDateCalculator.advanceOneCycle(
            LocalDate.of(2024, 1, 31),
            ScheduleFrequency.MONTHLY,
            anchorDayOfMonth = 31,
        )
        assertEquals(LocalDate.of(2024, 2, 29), feb2024)
        val mar2024 = ScheduledTransferDateCalculator.advanceOneCycle(
            feb2024,
            ScheduleFrequency.MONTHLY,
            anchorDayOfMonth = 31,
        )
        assertEquals(LocalDate.of(2024, 3, 31), mar2024)
    }

    @Test
    fun computeNextFutureRunDate_handlesMissedCyclesIncludingYearsApartInConstantTime() {
        // DAILY terlewat 5 hari
        val dailyMissed = ScheduledTransferDateCalculator.computeNextFutureRunDate(
            scheduledRunDate = LocalDate.of(2026, 12, 19),
            today = LocalDate.of(2026, 12, 24),
            frequency = ScheduleFrequency.DAILY,
            anchorDayOfMonth = null,
        )
        assertEquals(LocalDate.of(2026, 12, 25), dailyMissed.nextRunDate)
        assertTrue(dailyMissed.missedPreviousCycles)

        // WEEKLY (Senin 7 Des -> Kamis 24 Des): loncat ke Senin 28 Des
        val weeklyMissed = ScheduledTransferDateCalculator.computeNextFutureRunDate(
            scheduledRunDate = LocalDate.of(2026, 12, 7),
            today = LocalDate.of(2026, 12, 24),
            frequency = ScheduleFrequency.WEEKLY,
            anchorDayOfMonth = null,
        )
        assertEquals(LocalDate.of(2026, 12, 28), weeklyMissed.nextRunDate)
        assertTrue(weeklyMissed.missedPreviousCycles)

        // MONTHLY anchor 31 terlewat bertahun-tahun (2020-01-31 -> 2026-04-10) -> 2026-04-30
        val monthlyMissed = ScheduledTransferDateCalculator.computeNextFutureRunDate(
            scheduledRunDate = LocalDate.of(2020, 1, 31),
            today = LocalDate.of(2026, 4, 10),
            frequency = ScheduleFrequency.MONTHLY,
            anchorDayOfMonth = 31,
        )
        assertEquals(LocalDate.of(2026, 4, 30), monthlyMissed.nextRunDate)
        assertTrue(monthlyMissed.missedPreviousCycles)
    }

    @Test
    fun executor_sufficientBalance_createsTransferWithFormattedNoteAndAdvancesSchedule() = runTest {
        val walletDao = FakeWalletDao()
        val txDao = FakeTransactionDao()
        val scheduleDao = FakeScheduledTransferDao()
        val runner = FakeTransactionRunner()
        val events = mutableListOf<ScheduledExecutionEvent>()

        walletDao.insert(WalletEntity("w-bank", "BCA", WalletType.BANK))
        walletDao.insert(WalletEntity("w-save", "Tabungan", WalletType.SAVINGS))
        txDao.insert(
            TransactionEntity(
                id = "tx-open",
                type = TransactionType.OPENING,
                walletId = "w-bank",
                amount = 500_000L,
                date = "2026-12-01",
                createdAt = 1L,
            ),
        )
        scheduleDao.insert(
            ScheduledTransferEntity(
                id = "sch-1",
                name = "Nabung Bulanan",
                fromWalletId = "w-bank",
                toWalletId = "w-save",
                amount = 100_000L,
                fee = 2_500L,
                frequency = ScheduleFrequency.MONTHLY,
                nextRunDate = "2026-12-24",
                dayOfMonth = 24,
                active = true,
                lastExecutedDate = null,
                createdAt = 10L,
            ),
        )

        val executor = ScheduledTransferExecutor(
            walletDao = walletDao,
            transactionDao = txDao,
            scheduledTransferDao = scheduleDao,
            transactionRunner = runner,
            eventNotifier = { events.add(it) },
            todayProvider = { LocalDate.of(2026, 12, 24) },
            nowProvider = { 1_700_000_000_000L },
        )

        executor.processDueSchedules()

        val allTx = txDao.getAll().map { it.toDomain() }
        val transfer = allTx.first { it.type == TransactionType.TRANSFER }
        assertEquals("2026-12-24", transfer.date)
        assertEquals(100_000L, transfer.amount)
        assertEquals(2_500L, transfer.fee)
        assertEquals("[Terjadwal] Nabung Bulanan", transfer.note)

        assertEquals(397_500L, LedgerCalculator.calculateWalletBalance("w-bank", allTx))
        assertEquals(100_000L, LedgerCalculator.calculateWalletBalance("w-save", allTx))

        val updated = scheduleDao.getById("sch-1")!!
        assertEquals("2027-01-24", updated.nextRunDate)
        assertEquals("2026-12-24", updated.lastExecutedDate)

        assertEquals(1, events.size)
        assertTrue(events.first() is ScheduledExecutionEvent.Executed)
        assertFalse((events.first() as ScheduledExecutionEvent.Executed).missedCycles)
    }

    @Test
    fun executor_insufficientBalanceIncludingFee_skipsTransfer_advancesSchedule_andNotifiesFailure() = runTest {
        val walletDao = FakeWalletDao()
        val txDao = FakeTransactionDao()
        val scheduleDao = FakeScheduledTransferDao()
        val events = mutableListOf<ScheduledExecutionEvent>()

        walletDao.insert(WalletEntity("w-bank", "BCA", WalletType.BANK))
        walletDao.insert(WalletEntity("w-save", "Tabungan", WalletType.SAVINGS))
        // Saldo 100.000 cukup untuk amount 100.000, tetapi kurang untuk amount + fee (102.500)
        txDao.insert(
            TransactionEntity(
                id = "tx-open",
                type = TransactionType.OPENING,
                walletId = "w-bank",
                amount = 100_000L,
                date = "2026-12-01",
                createdAt = 1L,
            ),
        )
        scheduleDao.insert(
            ScheduledTransferEntity(
                id = "sch-fail",
                name = null,
                fromWalletId = "w-bank",
                toWalletId = "w-save",
                amount = 100_000L,
                fee = 2_500L,
                frequency = ScheduleFrequency.DAILY,
                nextRunDate = "2026-12-24",
                active = true,
                createdAt = 10L,
            ),
        )

        val executor = ScheduledTransferExecutor(
            walletDao = walletDao,
            transactionDao = txDao,
            scheduledTransferDao = scheduleDao,
            transactionRunner = FakeTransactionRunner(),
            eventNotifier = { events.add(it) },
            todayProvider = { LocalDate.of(2026, 12, 24) },
        )

        executor.processDueSchedules()

        val allTx = txDao.getAll().map { it.toDomain() }
        assertEquals(0, allTx.count { it.type == TransactionType.TRANSFER })
        assertEquals(100_000L, LedgerCalculator.calculateWalletBalance("w-bank", allTx))

        val updated = scheduleDao.getById("sch-fail")!!
        assertEquals("2026-12-25", updated.nextRunDate)
        assertEquals("2026-12-24", updated.lastExecutedDate)

        assertEquals(1, events.size)
        assertTrue(events.first() is ScheduledExecutionEvent.FailedInsufficientBalance)
    }

    @Test
    fun executor_missedMultipleCycles_executesOnlyOnceAndMovesNextRunToFuture() = runTest {
        val walletDao = FakeWalletDao()
        val txDao = FakeTransactionDao()
        val scheduleDao = FakeScheduledTransferDao()
        val events = mutableListOf<ScheduledExecutionEvent>()

        walletDao.insert(WalletEntity("w-bank", "BCA", WalletType.BANK))
        walletDao.insert(WalletEntity("w-save", "Tabungan", WalletType.SAVINGS))
        txDao.insert(
            TransactionEntity(
                id = "tx-open",
                type = TransactionType.OPENING,
                walletId = "w-bank",
                amount = 1_000_000L,
                date = "2026-12-01",
                createdAt = 1L,
            ),
        )
        scheduleDao.insert(
            ScheduledTransferEntity(
                id = "sch-missed",
                name = null,
                fromWalletId = "w-bank",
                toWalletId = "w-save",
                amount = 50_000L,
                fee = 0L,
                frequency = ScheduleFrequency.DAILY,
                nextRunDate = "2026-12-19",
                active = true,
                createdAt = 10L,
            ),
        )

        val executor = ScheduledTransferExecutor(
            walletDao = walletDao,
            transactionDao = txDao,
            scheduledTransferDao = scheduleDao,
            transactionRunner = FakeTransactionRunner(),
            eventNotifier = { events.add(it) },
            todayProvider = { LocalDate.of(2026, 12, 24) },
        )

        executor.processDueSchedules()

        val transfers = txDao.getAll().filter { it.type == TransactionType.TRANSFER }
        assertEquals(1, transfers.size)
        assertEquals("2026-12-24", transfers.first().date)
        assertEquals("[Terjadwal]", transfers.first().note)

        val updated = scheduleDao.getById("sch-missed")!!
        assertEquals("2026-12-25", updated.nextRunDate)
        assertEquals("2026-12-24", updated.lastExecutedDate)

        val event = events.first() as ScheduledExecutionEvent.Executed
        assertTrue(event.missedCycles)
    }

    @Test
    fun executor_twoSchedulesSameSourceWalletAndConcurrentCalls_areIdempotentAndNeverOverdraw() = runTest {
        val walletDao = FakeWalletDao()
        val txDao = FakeTransactionDao()
        val scheduleDao = FakeScheduledTransferDao()
        val events = mutableListOf<ScheduledExecutionEvent>()

        walletDao.insert(WalletEntity("w-bank", "BCA", WalletType.BANK))
        walletDao.insert(WalletEntity("w-save", "Tabungan", WalletType.SAVINGS))
        txDao.insert(
            TransactionEntity(
                id = "tx-open",
                type = TransactionType.OPENING,
                walletId = "w-bank",
                amount = 100_000L,
                date = "2026-12-01",
                createdAt = 1L,
            ),
        )
        scheduleDao.insert(
            ScheduledTransferEntity(
                id = "sch-a",
                name = "Pertama",
                fromWalletId = "w-bank",
                toWalletId = "w-save",
                amount = 70_000L,
                fee = 0L,
                frequency = ScheduleFrequency.DAILY,
                nextRunDate = "2026-12-24",
                active = true,
                createdAt = 1L,
            ),
        )
        scheduleDao.insert(
            ScheduledTransferEntity(
                id = "sch-b",
                name = "Kedua",
                fromWalletId = "w-bank",
                toWalletId = "w-save",
                amount = 50_000L,
                fee = 0L,
                frequency = ScheduleFrequency.DAILY,
                nextRunDate = "2026-12-24",
                active = true,
                createdAt = 2L,
            ),
        )

        val executor = ScheduledTransferExecutor(
            walletDao = walletDao,
            transactionDao = txDao,
            scheduledTransferDao = scheduleDao,
            transactionRunner = FakeTransactionRunner(),
            eventNotifier = { events.add(it) },
            todayProvider = { LocalDate.of(2026, 12, 24) },
        )

        // Simulasi panggilan paralel WorkManager + foreground + panggilan ulang hari sama
        awaitAll(
            async { executor.processDueSchedules() },
            async { executor.processDueSchedules() },
        )
        executor.processDueSchedules()

        val allTx = txDao.getAll().map { it.toDomain() }
        val transfers = allTx.filter { it.type == TransactionType.TRANSFER }
        assertEquals(1, transfers.size)
        assertEquals(70_000L, transfers.first().amount)
        assertEquals(30_000L, LedgerCalculator.calculateWalletBalance("w-bank", allTx))
        assertEquals(70_000L, LedgerCalculator.calculateWalletBalance("w-save", allTx))

        assertEquals(2, events.size)
        assertEquals(1, events.count { it is ScheduledExecutionEvent.Executed })
        assertEquals(1, events.count { it is ScheduledExecutionEvent.FailedInsufficientBalance })
    }

    @Test
    fun notificationFormatter_neverLeaksAmountsOrWalletNamesInPublicLockscreenText() {
        val executed = ScheduledExecutionEvent.Executed(
            scheduleId = "s1",
            scheduleName = "Nabung Rumah",
            fromWalletName = "BCA Utama",
            toWalletName = "Tabungan Darurat",
            amount = 500_000L,
            fee = 2_500L,
            executionDate = "2026-12-24",
            missedCycles = true,
        )
        val failed = ScheduledExecutionEvent.FailedInsufficientBalance(
            scheduleId = "s2",
            scheduleName = "Cicilan",
            fromWalletName = "BCA Utama",
            toWalletName = "GoPay",
            requiredTotal = 300_000L,
            executionDate = "2026-12-24",
        )

        listOf(executed, failed).forEach { event ->
            val content = ScheduledTransferNotificationFormatter.format(event)
            assertFalse(content.publicText.contains("Rp"))
            assertFalse(content.publicText.contains("BCA"))
            assertFalse(content.publicText.contains("Tabungan"))
            assertFalse(content.publicText.contains("GoPay"))
            assertFalse(content.publicText.any { it.isDigit() })
        }
    }

    @Test
    fun executor_notificationPolicy_api30To32VsApi33Plus_dispatchesCorrectlyWithoutBlockingTransfers() = runTest {
        suspend fun runScenario(
            sdkInt: Int,
            areNotificationsEnabled: Boolean,
            checkPostNotificationsGranted: () -> Boolean,
        ): Pair<Int, Int> {
            val walletDao = FakeWalletDao()
            val txDao = FakeTransactionDao()
            val scheduleDao = FakeScheduledTransferDao()
            val dispatchedNotifications = mutableListOf<ScheduledTransferNotificationContent>()

            walletDao.insert(WalletEntity("w-bank", "BCA", WalletType.BANK))
            walletDao.insert(WalletEntity("w-save", "Tabungan", WalletType.SAVINGS))
            txDao.insert(
                TransactionEntity(
                    id = "tx-open",
                    type = TransactionType.OPENING,
                    walletId = "w-bank",
                    amount = 300_000L,
                    date = "2026-12-01",
                    createdAt = 1L,
                ),
            )
            scheduleDao.insert(
                ScheduledTransferEntity(
                    id = "sch-api-$sdkInt",
                    name = "Tabungan Rutin",
                    fromWalletId = "w-bank",
                    toWalletId = "w-save",
                    amount = 50_000L,
                    fee = 0L,
                    frequency = ScheduleFrequency.DAILY,
                    nextRunDate = "2026-12-24",
                    active = true,
                    createdAt = 10L,
                ),
            )

            val executor = ScheduledTransferExecutor(
                walletDao = walletDao,
                transactionDao = txDao,
                scheduledTransferDao = scheduleDao,
                transactionRunner = FakeTransactionRunner(),
                eventNotifier = { event ->
                    val allowed = NotificationPermissionHelper.evaluateNotificationAccess(
                        sdkInt = sdkInt,
                        areNotificationsEnabled = areNotificationsEnabled,
                        checkPostNotificationsGranted = checkPostNotificationsGranted,
                    )
                    if (allowed) {
                        dispatchedNotifications.add(ScheduledTransferNotificationFormatter.format(event))
                    }
                },
                todayProvider = { LocalDate.of(2026, 12, 24) },
            )

            executor.processDueSchedules()
            val transferCount = txDao.getAll().count { it.type == TransactionType.TRANSFER }
            return transferCount to dispatchedNotifications.size
        }

        // API 30-32: notifikasi OS aktif -> transfer & notifikasi jalan tanpa cek POST_NOTIFICATIONS
        for (api in listOf(30, 31, 32)) {
            val (transfers, notified) = runScenario(
                sdkInt = api,
                areNotificationsEnabled = true,
                checkPostNotificationsGranted = {
                    throw AssertionError("POST_NOTIFICATIONS tidak boleh dicek pada API $api")
                },
            )
            assertEquals(1, transfers)
            assertEquals(1, notified)

            // API 30-32: notifikasi OS dimatikan -> transfer tetap jalan, notifikasi dilewati
            val (transfersDisabled, notifiedDisabled) = runScenario(
                sdkInt = api,
                areNotificationsEnabled = false,
                checkPostNotificationsGranted = {
                    throw AssertionError("POST_NOTIFICATIONS tidak boleh dicek pada API $api")
                },
            )
            assertEquals(1, transfersDisabled)
            assertEquals(0, notifiedDisabled)
        }

        // API 33+: butuh POST_NOTIFICATIONS dan notifikasi OS aktif
        val (transfersDenied, notifiedDenied) = runScenario(
            sdkInt = 33,
            areNotificationsEnabled = true,
            checkPostNotificationsGranted = { false },
        )
        assertEquals(1, transfersDenied)
        assertEquals(0, notifiedDenied)

        val (transfersGranted, notifiedGranted) = runScenario(
            sdkInt = 33,
            areNotificationsEnabled = true,
            checkPostNotificationsGranted = { true },
        )
        assertEquals(1, transfersGranted)
        assertEquals(1, notifiedGranted)
    }
}
