package id.dosa.app.schedule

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

object ScheduledTransferScheduler {
    const val WORK_TAG = "dosa_scheduled_transfer"
    const val KEY_SCHEDULED_RUN_DATE = "scheduled_run_date"

    fun scheduleNext(
        context: Context,
        now: ZonedDateTime = ZonedDateTime.now(),
    ) {
        val slot = ScheduledTransferDateCalculator.computeNextWorkerSchedule(now)
        enqueueUnique(context, slot, ExistingWorkPolicy.KEEP)
    }

    fun scheduleAfterRun(
        context: Context,
        completedRunDate: LocalDate?,
        now: ZonedDateTime = ZonedDateTime.now(),
    ) {
        val slot = ScheduledTransferDateCalculator.computeWorkerScheduleAfterRun(
            now = now,
            completedRunDate = completedRunDate,
        )
        enqueueUnique(context, slot, ExistingWorkPolicy.KEEP)
    }

    fun cancelAll(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelAllWorkByTag(WORK_TAG)
    }

    private fun enqueueUnique(
        context: Context,
        slot: ScheduledWorkerSlot,
        policy: ExistingWorkPolicy,
    ) {
        val inputData = workDataOf(
            KEY_SCHEDULED_RUN_DATE to slot.targetRunDate.toString(),
        )
        val request = OneTimeWorkRequestBuilder<ScheduledTransferWorker>()
            .setInitialDelay(slot.delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(inputData)
            .addTag(WORK_TAG)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            slot.uniqueWorkName,
            policy,
            request,
        )
    }
}

class ScheduledTransferWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? DosaApplication ?: return Result.failure()
        val container = app.container
        val completedRunDate = inputData.getString(ScheduledTransferScheduler.KEY_SCHEDULED_RUN_DATE)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        var willRetry = false

        return try {
            container.scheduledTransferExecutor.processDueSchedules()
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) {
                willRetry = true
                Result.retry()
            } else {
                Result.failure()
            }
        } finally {
            if (!willRetry) {
                val activeCount = runCatching {
                    container.ledgerRepository.countActiveScheduledTransfers()
                }.getOrDefault(0)
                if (activeCount > 0) {
                    ScheduledTransferScheduler.scheduleAfterRun(
                        context = applicationContext,
                        completedRunDate = completedRunDate,
                    )
                } else {
                    ScheduledTransferScheduler.cancelAll(applicationContext)
                }
            }
        }
    }

    companion object {
        private const val MAX_RETRY_ATTEMPTS = 3
    }
}
