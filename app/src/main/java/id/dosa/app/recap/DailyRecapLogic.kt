package id.dosa.app.recap

import id.dosa.app.domain.logic.RupiahFormatter
import id.dosa.app.domain.model.DailySummary
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

enum class DailyRecapTargetDay(val label: String) {
    YESTERDAY("Kemarin"),
    TODAY("Hari Ini"),
}

data class DailyRecapSchedule(
    val targetRunDate: LocalDate,
    val targetSummaryDate: LocalDate,
    val uniqueWorkName: String,
    val delayMillis: Long,
)

data class DailyRecapState(
    val enabled: Boolean = true,
    val recapHour: Int = DailyRecapScheduleCalculator.DEFAULT_HOUR,
    val recapMinute: Int = DailyRecapScheduleCalculator.DEFAULT_MINUTE,
    val targetDay: DailyRecapTargetDay = DailyRecapTargetDay.YESTERDAY,
    val lastSentDate: String? = null,
) {
    fun formattedTime(): String = DailyRecapScheduleCalculator.formatTime(recapHour, recapMinute)
}

data class DailyRecapNotificationContent(
    val date: String,
    val publicTitle: String,
    val publicText: String,
    val privateTitle: String,
    val privateText: String,
)

enum class DailyRecapRunOutcome {
    SENT,
    SKIPPED_DISABLED,
    SKIPPED_DUPLICATE,
    SKIPPED_NO_PERMISSION,
}

interface DailyRecapStateStore {
    fun load(): DailyRecapState
    fun save(state: DailyRecapState)
}

interface DailyRecapNotificationSender {
    fun hasPermission(): Boolean
    fun showDailyRecap(content: DailyRecapNotificationContent): Boolean
    fun showPreviewRecap(content: DailyRecapNotificationContent): Boolean
}

object DailyRecapScheduleCalculator {
    const val DEFAULT_HOUR = 0
    const val DEFAULT_MINUTE = 5
    private const val WORK_NAME_PREFIX = "dosa_daily_recap_"

    fun uniqueWorkNameForDate(date: LocalDate): String = "$WORK_NAME_PREFIX$date"

    fun formatTime(hour: Int, minute: Int): String {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        return "${safeHour.toString().padStart(2, '0')}:${safeMinute.toString().padStart(2, '0')}"
    }

    fun summaryDateForRunDate(runDate: LocalDate, targetDay: DailyRecapTargetDay): LocalDate =
        when (targetDay) {
            DailyRecapTargetDay.YESTERDAY -> runDate.minusDays(1)
            DailyRecapTargetDay.TODAY -> runDate
        }

    fun computeNextSchedule(
        now: ZonedDateTime,
        hour: Int = DEFAULT_HOUR,
        minute: Int = DEFAULT_MINUTE,
        targetDay: DailyRecapTargetDay = DailyRecapTargetDay.YESTERDAY,
    ): DailyRecapSchedule {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val todayTarget = now.toLocalDate().atTime(safeHour, safeMinute).atZone(now.zone)
        val targetDateTime = if (now.isBefore(todayTarget)) {
            todayTarget
        } else {
            now.toLocalDate().plusDays(1).atTime(safeHour, safeMinute).atZone(now.zone)
        }
        val runDate = targetDateTime.toLocalDate()
        val summaryDate = summaryDateForRunDate(runDate, targetDay)
        val delayMillis = Duration.between(now, targetDateTime).toMillis().coerceAtLeast(0L)
        return DailyRecapSchedule(
            targetRunDate = runDate,
            targetSummaryDate = summaryDate,
            uniqueWorkName = uniqueWorkNameForDate(runDate),
            delayMillis = delayMillis,
        )
    }

    /**
     * Menghitung jadwal berikutnya setelah Worker selesai dieksekusi:
     * - Jika Worker tertunda Doze melewati tengah malam (misal 21:00 kemarin baru jalan 01:15 hari ini),
     *   jadwal berikutnya tetap hari ini pukul 21:00 (tidak melompati 1 hari).
     * - Jika Worker jalan sedikit lebih awal di hari yang sama atau berasal dari job lama tanpa inputData,
     *   jadwal dimajukan ke hari setelah completedRunDate agar nama unik tidak bentrok.
     */
    fun computeScheduleAfterRun(
        now: ZonedDateTime,
        completedRunDate: LocalDate?,
        hour: Int = DEFAULT_HOUR,
        minute: Int = DEFAULT_MINUTE,
        targetDay: DailyRecapTargetDay = DailyRecapTargetDay.YESTERDAY,
    ): DailyRecapSchedule {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        val anchorDate = completedRunDate ?: now.toLocalDate()
        val candidate = computeNextSchedule(now, safeHour, safeMinute, targetDay)
        if (candidate.targetRunDate.isAfter(anchorDate)) {
            return candidate
        }
        val nextRunDate = anchorDate.plusDays(1)
        val targetDateTime = nextRunDate.atTime(safeHour, safeMinute).atZone(now.zone)
        val delayMillis = Duration.between(now, targetDateTime).toMillis().coerceAtLeast(0L)
        return DailyRecapSchedule(
            targetRunDate = nextRunDate,
            targetSummaryDate = summaryDateForRunDate(nextRunDate, targetDay),
            uniqueWorkName = uniqueWorkNameForDate(nextRunDate),
            delayMillis = delayMillis,
        )
    }
}

object DailyRecapFormatter {
    private const val PUBLIC_TITLE = "DOSA"
    private const val PUBLIC_TEXT = "Rekap harian tersedia"

    fun formatScheduled(summary: DailySummary): DailyRecapNotificationContent =
        DailyRecapNotificationContent(
            date = summary.date,
            publicTitle = PUBLIC_TITLE,
            publicText = PUBLIC_TEXT,
            privateTitle = "Rekap Harian (${summary.date})",
            privateText = "Masuk ${RupiahFormatter.format(summary.income)} | Keluar ${RupiahFormatter.format(summary.expense)}",
        )

    fun formatPreview(summary: DailySummary): DailyRecapNotificationContent =
        DailyRecapNotificationContent(
            date = summary.date,
            publicTitle = PUBLIC_TITLE,
            publicText = PUBLIC_TEXT,
            privateTitle = "Uji Rekap Hari Ini (${summary.date})",
            privateText = "Masuk ${RupiahFormatter.format(summary.income)} | Keluar ${RupiahFormatter.format(summary.expense)}",
        )
}

class DailyRecapExecutor(
    private val stateStore: DailyRecapStateStore,
    private val notificationSender: DailyRecapNotificationSender,
    private val summaryProvider: suspend (String) -> DailySummary,
    private val nowProvider: () -> ZonedDateTime = { ZonedDateTime.now() },
) {
    suspend fun runScheduledRecap(explicitSummaryDate: String? = null): DailyRecapRunOutcome {
        val currentState = stateStore.load()
        if (!currentState.enabled) {
            return DailyRecapRunOutcome.SKIPPED_DISABLED
        }

        val targetDate = explicitSummaryDate?.takeIf { it.isNotBlank() }
            ?: DailyRecapScheduleCalculator.summaryDateForRunDate(
                runDate = nowProvider().toLocalDate(),
                targetDay = currentState.targetDay,
            ).toString()

        if (currentState.lastSentDate == targetDate) {
            return DailyRecapRunOutcome.SKIPPED_DUPLICATE
        }

        if (!notificationSender.hasPermission()) {
            return DailyRecapRunOutcome.SKIPPED_NO_PERMISSION
        }

        val summary = summaryProvider(targetDate)
        val content = DailyRecapFormatter.formatScheduled(summary)
        val delivered = notificationSender.showDailyRecap(content)
        if (!delivered) {
            return DailyRecapRunOutcome.SKIPPED_NO_PERMISSION
        }

        stateStore.save(currentState.copy(lastSentDate = targetDate))
        return DailyRecapRunOutcome.SENT
    }

    suspend fun sendPreviewRecap(): Boolean {
        if (!notificationSender.hasPermission()) return false
        val today = nowProvider().toLocalDate().toString()
        val summary = summaryProvider(today)
        val content = DailyRecapFormatter.formatPreview(summary)
        return notificationSender.showPreviewRecap(content)
    }
}
