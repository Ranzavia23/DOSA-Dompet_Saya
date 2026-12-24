package id.dosa.app.recap

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import id.dosa.app.DosaApplication
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

object DailyRecapScheduler {
    const val WORK_TAG = "dosa_daily_recap"
    const val KEY_TARGET_SUMMARY_DATE = "target_summary_date"
    const val KEY_SCHEDULED_RUN_DATE = "scheduled_run_date"

    fun scheduleNext(
        context: Context,
        state: DailyRecapState,
        now: ZonedDateTime = ZonedDateTime.now(),
    ) {
        val schedule = DailyRecapScheduleCalculator.computeNextSchedule(
            now = now,
            hour = state.recapHour,
            minute = state.recapMinute,
            targetDay = state.targetDay,
        )
        enqueueUnique(context, schedule, ExistingWorkPolicy.KEEP)
    }

    fun rescheduleForUpdatedSettings(
        context: Context,
        state: DailyRecapState,
        now: ZonedDateTime = ZonedDateTime.now(),
    ) {
        cancelAll(context)
        if (!state.enabled) return
        val schedule = DailyRecapScheduleCalculator.computeNextSchedule(
            now = now,
            hour = state.recapHour,
            minute = state.recapMinute,
            targetDay = state.targetDay,
        )
        enqueueUnique(context, schedule, ExistingWorkPolicy.REPLACE)
    }

    fun scheduleAfterRun(
        context: Context,
        state: DailyRecapState,
        completedRunDate: LocalDate?,
        now: ZonedDateTime = ZonedDateTime.now(),
    ) {
        val schedule = DailyRecapScheduleCalculator.computeScheduleAfterRun(
            now = now,
            completedRunDate = completedRunDate,
            hour = state.recapHour,
            minute = state.recapMinute,
            targetDay = state.targetDay,
        )
        enqueueUnique(context, schedule, ExistingWorkPolicy.KEEP)
    }

    fun cancelAll(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelAllWorkByTag(WORK_TAG)
    }

    private fun enqueueUnique(
        context: Context,
        schedule: DailyRecapSchedule,
        policy: ExistingWorkPolicy,
    ) {
        val inputData = workDataOf(
            KEY_TARGET_SUMMARY_DATE to schedule.targetSummaryDate.toString(),
            KEY_SCHEDULED_RUN_DATE to schedule.targetRunDate.toString(),
        )
        val request = OneTimeWorkRequestBuilder<DailyRecapWorker>()
            .setInitialDelay(schedule.delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(inputData)
            .addTag(WORK_TAG)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            schedule.uniqueWorkName,
            policy,
            request,
        )
    }
}

class DailyRecapWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? DosaApplication ?: return Result.failure()
        val container = app.container
        val explicitSummaryDate = inputData.getString(DailyRecapScheduler.KEY_TARGET_SUMMARY_DATE)
            ?.takeIf { it.isNotBlank() }
        val completedRunDate = inputData.getString(DailyRecapScheduler.KEY_SCHEDULED_RUN_DATE)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        var willRetry = false

        return try {
            container.dailyRecapExecutor.runScheduledRecap(explicitSummaryDate = explicitSummaryDate)
            container.refreshDailyRecapState()
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                willRetry = true
                Result.retry()
            } else {
                Result.failure()
            }
        } finally {
            val latestState = container.dailyRecapStateStore.load()
            if (!willRetry && latestState.enabled) {
                DailyRecapScheduler.scheduleAfterRun(
                    context = applicationContext,
                    state = latestState,
                    completedRunDate = completedRunDate,
                )
            }
        }
    }

    companion object {
        private const val MAX_RETRY_ATTEMPTS = 3
    }
}
