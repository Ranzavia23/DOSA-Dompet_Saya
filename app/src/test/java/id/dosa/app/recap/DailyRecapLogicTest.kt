package id.dosa.app.recap

import id.dosa.app.domain.logic.LedgerCalculator
import id.dosa.app.domain.model.DailySummary
import id.dosa.app.domain.model.Transaction
import id.dosa.app.domain.model.TransactionType
import id.dosa.app.notification.NotificationPermissionHelper
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyRecapLogicTest {

    private val jakartaZone: ZoneId = ZoneId.of("Asia/Jakarta")

    private class InMemoryRecapStateStore(
        private var state: DailyRecapState = DailyRecapState(),
    ) : DailyRecapStateStore {
        override fun load(): DailyRecapState = state

        override fun save(state: DailyRecapState) {
            this.state = state
        }
    }

    private class FakeRecapNotificationSender(
        var permissionGranted: Boolean = true,
    ) : DailyRecapNotificationSender {
        val sentDaily: MutableList<DailyRecapNotificationContent> = mutableListOf()
        val sentPreview: MutableList<DailyRecapNotificationContent> = mutableListOf()

        override fun hasPermission(): Boolean = permissionGranted

        override fun showDailyRecap(content: DailyRecapNotificationContent): Boolean {
            if (!permissionGranted) return false
            sentDaily.add(content)
            return true
        }

        override fun showPreviewRecap(content: DailyRecapNotificationContent): Boolean {
            if (!permissionGranted) return false
            sentPreview.add(content)
            return true
        }
    }

    @Test
    fun computeNextSchedule_default0005Yesterday_handlesBeforeAndAtTarget() {
        val atMidnight = ZonedDateTime.of(2026, 12, 24, 0, 0, 0, 0, jakartaZone)
        val scheduleMidnight = DailyRecapScheduleCalculator.computeNextSchedule(atMidnight)
        assertEquals(LocalDate.of(2026, 12, 24), scheduleMidnight.targetRunDate)
        assertEquals(LocalDate.of(2026, 12, 23), scheduleMidnight.targetSummaryDate)
        assertEquals("dosa_daily_recap_2026-12-24", scheduleMidnight.uniqueWorkName)
        assertEquals(5 * 60 * 1_000L, scheduleMidnight.delayMillis)

        val exactTarget = ZonedDateTime.of(2026, 12, 24, 0, 5, 0, 0, jakartaZone)
        val scheduleExact = DailyRecapScheduleCalculator.computeNextSchedule(exactTarget)
        assertEquals(LocalDate.of(2026, 12, 25), scheduleExact.targetRunDate)
        assertEquals(LocalDate.of(2026, 12, 24), scheduleExact.targetSummaryDate)
        assertEquals("dosa_daily_recap_2026-12-25", scheduleExact.uniqueWorkName)
        assertEquals(24 * 60 * 60 * 1_000L, scheduleExact.delayMillis)
    }

    @Test
    fun computeNextSchedule_customHours0000To2359_withTodayAndYesterdayTargets() {
        // Jam 21:00 mode TODAY saat sekarang pukul 14:00 -> jalan hari ini 21:00, rekap hari ini
        val afternoon = ZonedDateTime.of(2026, 12, 24, 14, 0, 0, 0, jakartaZone)
        val eveningToday = DailyRecapScheduleCalculator.computeNextSchedule(
            now = afternoon,
            hour = 21,
            minute = 0,
            targetDay = DailyRecapTargetDay.TODAY,
        )
        assertEquals(LocalDate.of(2026, 12, 24), eveningToday.targetRunDate)
        assertEquals(LocalDate.of(2026, 12, 24), eveningToday.targetSummaryDate)
        assertEquals(7 * 60 * 60 * 1_000L, eveningToday.delayMillis)

        // Jam 23:59 mode TODAY saat sekarang 23:50 -> 9 menit lagi
        val lateNight = ZonedDateTime.of(2026, 12, 24, 23, 50, 0, 0, jakartaZone)
        val endOfDay = DailyRecapScheduleCalculator.computeNextSchedule(
            now = lateNight,
            hour = 23,
            minute = 59,
            targetDay = DailyRecapTargetDay.TODAY,
        )
        assertEquals(LocalDate.of(2026, 12, 24), endOfDay.targetRunDate)
        assertEquals(LocalDate.of(2026, 12, 24), endOfDay.targetSummaryDate)
        assertEquals(9 * 60 * 1_000L, endOfDay.delayMillis)

        // Jam 00:00 mode YESTERDAY saat sekarang 23:55 -> 5 menit lagi (25 Des 00:00), rekap 24 Des
        val almostMidnight = ZonedDateTime.of(2026, 12, 24, 23, 55, 0, 0, jakartaZone)
        val midnightSchedule = DailyRecapScheduleCalculator.computeNextSchedule(
            now = almostMidnight,
            hour = 0,
            minute = 0,
            targetDay = DailyRecapTargetDay.YESTERDAY,
        )
        assertEquals(LocalDate.of(2026, 12, 25), midnightSchedule.targetRunDate)
        assertEquals(LocalDate.of(2026, 12, 24), midnightSchedule.targetSummaryDate)
        assertEquals(5 * 60 * 1_000L, midnightSchedule.delayMillis)
    }

    @Test
    fun computeNextSchedule_handlesYearEndAndLeapYearBoundaries() {
        val newYearsEve = ZonedDateTime.of(2026, 12, 31, 23, 55, 0, 0, jakartaZone)
        val scheduleNewYear = DailyRecapScheduleCalculator.computeNextSchedule(newYearsEve)
        assertEquals(LocalDate.of(2027, 1, 1), scheduleNewYear.targetRunDate)
        assertEquals(LocalDate.of(2026, 12, 31), scheduleNewYear.targetSummaryDate)
        assertEquals("dosa_daily_recap_2027-01-01", scheduleNewYear.uniqueWorkName)
        assertEquals(10 * 60 * 1_000L, scheduleNewYear.delayMillis)

        val beforeLeapDay = ZonedDateTime.of(2024, 2, 28, 23, 55, 0, 0, jakartaZone)
        val scheduleLeap = DailyRecapScheduleCalculator.computeNextSchedule(beforeLeapDay)
        assertEquals(LocalDate.of(2024, 2, 29), scheduleLeap.targetRunDate)
        assertEquals(LocalDate.of(2024, 2, 28), scheduleLeap.targetSummaryDate)
        assertEquals("dosa_daily_recap_2024-02-29", scheduleLeap.uniqueWorkName)
        assertEquals(10 * 60 * 1_000L, scheduleLeap.delayMillis)
    }

    @Test
    fun dozeDelayedPastMidnight_forEveningTodaySchedule_recapsCorrectDateAndDoesNotSkipNextDay() = runTest {
        // Jadwal 21:00 mode TODAY untuk 2026-12-24
        val scheduledAt = ZonedDateTime.of(2026, 12, 24, 15, 0, 0, 0, jakartaZone)
        val planned = DailyRecapScheduleCalculator.computeNextSchedule(
            now = scheduledAt,
            hour = 21,
            minute = 0,
            targetDay = DailyRecapTargetDay.TODAY,
        )
        assertEquals(LocalDate.of(2026, 12, 24), planned.targetRunDate)
        assertEquals(LocalDate.of(2026, 12, 24), planned.targetSummaryDate)

        // Tertunda Doze sampai lewat tengah malam: baru dieksekusi 2026-12-25 pukul 01:15
        val delayedExecutionNow = ZonedDateTime.of(2026, 12, 25, 1, 15, 0, 0, jakartaZone)
        val store = InMemoryRecapStateStore(
            DailyRecapState(
                enabled = true,
                recapHour = 21,
                recapMinute = 0,
                targetDay = DailyRecapTargetDay.TODAY,
                lastSentDate = null,
            ),
        )
        val sender = FakeRecapNotificationSender(permissionGranted = true)
        var queriedDate: String? = null
        val executor = DailyRecapExecutor(
            stateStore = store,
            notificationSender = sender,
            summaryProvider = { date ->
                queriedDate = date
                DailySummary(date = date, income = 0L, expense = 85_000L)
            },
            nowProvider = { delayedExecutionNow },
        )

        val outcome = executor.runScheduledRecap(
            explicitSummaryDate = planned.targetSummaryDate.toString(),
        )

        assertEquals(DailyRecapRunOutcome.SENT, outcome)
        assertEquals("2026-12-24", queriedDate)
        assertEquals("Rekap Harian (2026-12-24)", sender.sentDaily.first().privateTitle)
        assertEquals("2026-12-24", store.load().lastSentDate)

        // Jadwal berikutnya harus tetap 2026-12-25 pukul 21:00 (tidak melompat ke 2026-12-26)
        val afterRunSchedule = DailyRecapScheduleCalculator.computeScheduleAfterRun(
            now = delayedExecutionNow,
            completedRunDate = planned.targetRunDate,
            hour = 21,
            minute = 0,
            targetDay = DailyRecapTargetDay.TODAY,
        )
        assertEquals(LocalDate.of(2026, 12, 25), afterRunSchedule.targetRunDate)
        assertEquals(LocalDate.of(2026, 12, 25), afterRunSchedule.targetSummaryDate)
        assertEquals("dosa_daily_recap_2026-12-25", afterRunSchedule.uniqueWorkName)
    }

    @Test
    fun computeScheduleAfterRun_handlesEarlyFireAndNullFallbackForLegacyJobs() {
        // Worker jalan 2 detik lebih awal dari 00:05 pada 25 Des -> jadwal berikutnya tetap 26 Des 00:05
        val slightlyEarly = ZonedDateTime.of(2026, 12, 25, 0, 4, 58, 0, jakartaZone)
        val nextAfterEarly = DailyRecapScheduleCalculator.computeScheduleAfterRun(
            now = slightlyEarly,
            completedRunDate = LocalDate.of(2026, 12, 25),
            hour = 0,
            minute = 5,
            targetDay = DailyRecapTargetDay.YESTERDAY,
        )
        assertEquals(LocalDate.of(2026, 12, 26), nextAfterEarly.targetRunDate)
        assertEquals(LocalDate.of(2026, 12, 25), nextAfterEarly.targetSummaryDate)

        // Job lama dari Tahap 3 tanpa inputData (completedRunDate == null) -> aman menjadwalkan besok
        val legacyAfterRun = DailyRecapScheduleCalculator.computeScheduleAfterRun(
            now = slightlyEarly,
            completedRunDate = null,
            hour = 0,
            minute = 5,
            targetDay = DailyRecapTargetDay.YESTERDAY,
        )
        assertEquals(LocalDate.of(2026, 12, 26), legacyAfterRun.targetRunDate)
        assertEquals("dosa_daily_recap_2026-12-26", legacyAfterRun.uniqueWorkName)
    }

    @Test
    fun executor_legacyJobWithNullExplicitSummaryDate_fallsBackToConfiguredTargetDay() = runTest {
        val now = ZonedDateTime.of(2026, 12, 24, 21, 5, 0, 0, jakartaZone)
        val storeToday = InMemoryRecapStateStore(
            DailyRecapState(
                enabled = true,
                recapHour = 21,
                recapMinute = 0,
                targetDay = DailyRecapTargetDay.TODAY,
            ),
        )
        val sender = FakeRecapNotificationSender(permissionGranted = true)
        val executor = DailyRecapExecutor(
            stateStore = storeToday,
            notificationSender = sender,
            summaryProvider = { date -> DailySummary(date = date, income = 50_000L, expense = 10_000L) },
            nowProvider = { now },
        )

        val outcome = executor.runScheduledRecap(explicitSummaryDate = null)
        assertEquals(DailyRecapRunOutcome.SENT, outcome)
        assertEquals("2026-12-24", storeToday.load().lastSentDate)
        assertEquals("Rekap Harian (2026-12-24)", sender.sentDaily.first().privateTitle)
    }

    @Test
    fun formatter_hidesAmountsInPublicText_andFormatsPrivateSummaryFromLedgerCalculator() {
        val yesterday = "2026-12-23"
        val transactions = listOf(
            Transaction("t1", TransactionType.OPENING, "w1", amount = 2_000_000L, date = yesterday, createdAt = 1L),
            Transaction("t2", TransactionType.ADJUSTMENT, "w1", amount = -50_000L, date = yesterday, createdAt = 2L),
            Transaction("t3", TransactionType.INCOME, "w1", categoryId = "c1", amount = 500_000L, date = yesterday, createdAt = 3L),
            Transaction("t4", TransactionType.EXPENSE, "w1", categoryId = "c2", amount = 75_000L, date = yesterday, createdAt = 4L),
            Transaction("t5", TransactionType.TRANSFER, "w1", toWalletId = "w2", amount = 200_000L, fee = 2_500L, date = yesterday, createdAt = 5L),
        )
        val summary = LedgerCalculator.calculateDailySummary(transactions, yesterday)
        val content = DailyRecapFormatter.formatScheduled(summary)

        assertEquals("DOSA", content.publicTitle)
        assertEquals("Rekap harian tersedia", content.publicText)
        assertFalse(content.publicText.contains("Rp"))
        assertFalse(content.publicText.any { it.isDigit() })

        assertEquals("Rekap Harian (2026-12-23)", content.privateTitle)
        assertEquals("Masuk Rp 500.000 | Keluar Rp 77.500", content.privateText)
    }

    @Test
    fun executor_sendsOnceForTargetDate_skipsDuplicate_andSendsZeroSummaryWhenEmpty() = runTest {
        val store = InMemoryRecapStateStore(DailyRecapState(enabled = true, lastSentDate = null))
        val sender = FakeRecapNotificationSender(permissionGranted = true)
        var now = ZonedDateTime.of(2026, 12, 24, 0, 5, 0, 0, jakartaZone)

        val executor = DailyRecapExecutor(
            stateStore = store,
            notificationSender = sender,
            summaryProvider = { date -> DailySummary(date = date, income = 0L, expense = 0L) },
            nowProvider = { now },
        )

        assertEquals(DailyRecapRunOutcome.SENT, executor.runScheduledRecap())
        assertEquals(1, sender.sentDaily.size)
        assertEquals("Masuk Rp 0 | Keluar Rp 0", sender.sentDaily.first().privateText)
        assertEquals("2026-12-23", store.load().lastSentDate)

        // Eksekusi ulang untuk tanggal sama dilewati
        assertEquals(
            DailyRecapRunOutcome.SKIPPED_DUPLICATE,
            executor.runScheduledRecap(explicitSummaryDate = "2026-12-23"),
        )
        assertEquals(1, sender.sentDaily.size)

        // Hari berikutnya mengirim lagi
        now = ZonedDateTime.of(2026, 12, 25, 0, 5, 0, 0, jakartaZone)
        assertEquals(DailyRecapRunOutcome.SENT, executor.runScheduledRecap())
        assertEquals(2, sender.sentDaily.size)
        assertEquals("2026-12-24", store.load().lastSentDate)
    }

    @Test
    fun executor_whenDisabledOrNoPermission_doesNotSendAndDoesNotMutateLastSentDate() = runTest {
        val disabledStore = InMemoryRecapStateStore(DailyRecapState(enabled = false, lastSentDate = null))
        val sender = FakeRecapNotificationSender(permissionGranted = true)
        val now = ZonedDateTime.of(2026, 12, 24, 0, 5, 0, 0, jakartaZone)

        val disabledExecutor = DailyRecapExecutor(
            stateStore = disabledStore,
            notificationSender = sender,
            summaryProvider = { date -> DailySummary(date = date, income = 50_000L, expense = 10_000L) },
            nowProvider = { now },
        )
        assertEquals(DailyRecapRunOutcome.SKIPPED_DISABLED, disabledExecutor.runScheduledRecap())
        assertEquals(0, sender.sentDaily.size)
        assertNull(disabledStore.load().lastSentDate)

        val enabledStore = InMemoryRecapStateStore(DailyRecapState(enabled = true, lastSentDate = null))
        val deniedSender = FakeRecapNotificationSender(permissionGranted = false)
        val noPermExecutor = DailyRecapExecutor(
            stateStore = enabledStore,
            notificationSender = deniedSender,
            summaryProvider = { date -> DailySummary(date = date, income = 50_000L, expense = 10_000L) },
            nowProvider = { now },
        )
        assertEquals(DailyRecapRunOutcome.SKIPPED_NO_PERMISSION, noPermExecutor.runScheduledRecap())
        assertEquals(0, deniedSender.sentDaily.size)
        assertNull(enabledStore.load().lastSentDate)
    }

    @Test
    fun executor_previewNotification_usesTodayDateAndPreviewTitleWithoutMutatingLastSentDate() = runTest {
        val store = InMemoryRecapStateStore(DailyRecapState(enabled = true, lastSentDate = "2026-12-22"))
        val sender = FakeRecapNotificationSender(permissionGranted = true)
        val now = ZonedDateTime.of(2026, 12, 24, 14, 0, 0, 0, jakartaZone)
        var queriedDate: String? = null

        val executor = DailyRecapExecutor(
            stateStore = store,
            notificationSender = sender,
            summaryProvider = { date ->
                queriedDate = date
                DailySummary(date = date, income = 120_000L, expense = 30_000L)
            },
            nowProvider = { now },
        )

        val sent = executor.sendPreviewRecap()
        assertTrue(sent)
        assertEquals("2026-12-24", queriedDate)
        assertEquals(1, sender.sentPreview.size)
        assertEquals(0, sender.sentDaily.size)
        val preview = sender.sentPreview.first()
        assertEquals("DOSA", preview.publicTitle)
        assertEquals("Rekap harian tersedia", preview.publicText)
        assertEquals("Uji Rekap Hari Ini (2026-12-24)", preview.privateTitle)
        assertEquals("Masuk Rp 120.000 | Keluar Rp 30.000", preview.privateText)
        assertEquals("2026-12-22", store.load().lastSentDate)
    }

    @Test
    fun executor_api30To32_sendsWhenOsNotificationsEnabled_andSkipsWhenDisabledWithoutCheckingPostNotifications() = runTest {
        val now = ZonedDateTime.of(2026, 12, 24, 0, 5, 0, 0, jakartaZone)

        for (api in listOf(30, 31, 32)) {
            val enabledStore = InMemoryRecapStateStore(DailyRecapState(enabled = true, lastSentDate = null))
            val enabledSender = PolicyBackedRecapSender(
                sdkInt = api,
                areNotificationsEnabled = true,
                checkPostNotificationsGranted = {
                    throw AssertionError("POST_NOTIFICATIONS tidak boleh dicek pada API $api")
                },
            )
            val enabledExecutor = DailyRecapExecutor(
                stateStore = enabledStore,
                notificationSender = enabledSender,
                summaryProvider = { date -> DailySummary(date = date, income = 80_000L, expense = 20_000L) },
                nowProvider = { now },
            )

            assertEquals(DailyRecapRunOutcome.SENT, enabledExecutor.runScheduledRecap())
            assertEquals("2026-12-23", enabledStore.load().lastSentDate)
            assertEquals(1, enabledSender.sentDaily.size)
            assertTrue(enabledExecutor.sendPreviewRecap())
            assertEquals(1, enabledSender.sentPreview.size)

            val disabledStore = InMemoryRecapStateStore(DailyRecapState(enabled = true, lastSentDate = null))
            val disabledSender = PolicyBackedRecapSender(
                sdkInt = api,
                areNotificationsEnabled = false,
                checkPostNotificationsGranted = {
                    throw AssertionError("POST_NOTIFICATIONS tidak boleh dicek pada API $api")
                },
            )
            val disabledExecutor = DailyRecapExecutor(
                stateStore = disabledStore,
                notificationSender = disabledSender,
                summaryProvider = { date -> DailySummary(date = date, income = 80_000L, expense = 20_000L) },
                nowProvider = { now },
            )

            assertEquals(DailyRecapRunOutcome.SKIPPED_NO_PERMISSION, disabledExecutor.runScheduledRecap())
            assertNull(disabledStore.load().lastSentDate)
            assertEquals(0, disabledSender.sentDaily.size)
            assertFalse(disabledExecutor.sendPreviewRecap())
            assertEquals(0, disabledSender.sentPreview.size)
        }
    }

    @Test
    fun executor_api33Plus_requiresPostNotificationsAndOsNotificationsEnabled() = runTest {
        val now = ZonedDateTime.of(2026, 12, 24, 0, 5, 0, 0, jakartaZone)

        val deniedRuntimeStore = InMemoryRecapStateStore(DailyRecapState(enabled = true, lastSentDate = null))
        val deniedRuntimeSender = PolicyBackedRecapSender(
            sdkInt = 33,
            areNotificationsEnabled = true,
            checkPostNotificationsGranted = { false },
        )
        val deniedRuntimeExecutor = DailyRecapExecutor(
            stateStore = deniedRuntimeStore,
            notificationSender = deniedRuntimeSender,
            summaryProvider = { date -> DailySummary(date = date, income = 40_000L, expense = 15_000L) },
            nowProvider = { now },
        )
        assertEquals(DailyRecapRunOutcome.SKIPPED_NO_PERMISSION, deniedRuntimeExecutor.runScheduledRecap())
        assertNull(deniedRuntimeStore.load().lastSentDate)
        assertFalse(deniedRuntimeExecutor.sendPreviewRecap())

        val osDisabledStore = InMemoryRecapStateStore(DailyRecapState(enabled = true, lastSentDate = null))
        val osDisabledSender = PolicyBackedRecapSender(
            sdkInt = 36,
            areNotificationsEnabled = false,
            checkPostNotificationsGranted = { true },
        )
        val osDisabledExecutor = DailyRecapExecutor(
            stateStore = osDisabledStore,
            notificationSender = osDisabledSender,
            summaryProvider = { date -> DailySummary(date = date, income = 40_000L, expense = 15_000L) },
            nowProvider = { now },
        )
        assertEquals(DailyRecapRunOutcome.SKIPPED_NO_PERMISSION, osDisabledExecutor.runScheduledRecap())
        assertNull(osDisabledStore.load().lastSentDate)
        assertFalse(osDisabledExecutor.sendPreviewRecap())

        val grantedStore = InMemoryRecapStateStore(DailyRecapState(enabled = true, lastSentDate = null))
        val grantedSender = PolicyBackedRecapSender(
            sdkInt = 33,
            areNotificationsEnabled = true,
            checkPostNotificationsGranted = { true },
        )
        val grantedExecutor = DailyRecapExecutor(
            stateStore = grantedStore,
            notificationSender = grantedSender,
            summaryProvider = { date -> DailySummary(date = date, income = 40_000L, expense = 15_000L) },
            nowProvider = { now },
        )
        assertEquals(DailyRecapRunOutcome.SENT, grantedExecutor.runScheduledRecap())
        assertEquals("2026-12-23", grantedStore.load().lastSentDate)
        assertTrue(grantedExecutor.sendPreviewRecap())
    }

    private class PolicyBackedRecapSender(
        private val sdkInt: Int,
        private val areNotificationsEnabled: Boolean,
        private val checkPostNotificationsGranted: () -> Boolean,
    ) : DailyRecapNotificationSender {
        val sentDaily: MutableList<DailyRecapNotificationContent> = mutableListOf()
        val sentPreview: MutableList<DailyRecapNotificationContent> = mutableListOf()

        override fun hasPermission(): Boolean =
            NotificationPermissionHelper.evaluateNotificationAccess(
                sdkInt = sdkInt,
                areNotificationsEnabled = areNotificationsEnabled,
                checkPostNotificationsGranted = checkPostNotificationsGranted,
            )

        override fun showDailyRecap(content: DailyRecapNotificationContent): Boolean {
            if (!hasPermission()) return false
            sentDaily.add(content)
            return true
        }

        override fun showPreviewRecap(content: DailyRecapNotificationContent): Boolean {
            if (!hasPermission()) return false
            sentPreview.add(content)
            return true
        }
    }
}
