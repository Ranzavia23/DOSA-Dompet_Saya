package id.dosa.app.recap

import android.content.Context
import androidx.core.util.AtomicFile
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets

class FileDailyRecapStateStore(
    context: Context,
    fileName: String = DEFAULT_FILE_NAME,
) : DailyRecapStateStore {

    private val targetFile = File(context.applicationContext.noBackupFilesDir, fileName)
    private val ioLock = Any()

    override fun load(): DailyRecapState = synchronized(ioLock) {
        if (!targetFile.exists()) return DailyRecapState()
        return try {
            val text = String(AtomicFile(targetFile).readFully(), StandardCharsets.UTF_8)
            var enabled = true
            var recapHour = DailyRecapScheduleCalculator.DEFAULT_HOUR
            var recapMinute = DailyRecapScheduleCalculator.DEFAULT_MINUTE
            var targetDay = DailyRecapTargetDay.YESTERDAY
            var lastSentDate: String? = null
            text.lineSequence().forEach { line ->
                val separator = line.indexOf('=')
                if (separator > 0) {
                    val key = line.substring(0, separator).trim()
                    val value = line.substring(separator + 1).trim()
                    when (key) {
                        KEY_ENABLED -> enabled = !value.equals("false", ignoreCase = true)
                        KEY_RECAP_HOUR -> recapHour =
                            value.toIntOrNull()?.coerceIn(0, 23) ?: DailyRecapScheduleCalculator.DEFAULT_HOUR

                        KEY_RECAP_MINUTE -> recapMinute =
                            value.toIntOrNull()?.coerceIn(0, 59) ?: DailyRecapScheduleCalculator.DEFAULT_MINUTE

                        KEY_TARGET_DAY -> targetDay =
                            runCatching { DailyRecapTargetDay.valueOf(value) }
                                .getOrDefault(DailyRecapTargetDay.YESTERDAY)

                        KEY_LAST_SENT_DATE -> lastSentDate = value.ifBlank { null }
                    }
                }
            }
            DailyRecapState(
                enabled = enabled,
                recapHour = recapHour,
                recapMinute = recapMinute,
                targetDay = targetDay,
                lastSentDate = lastSentDate,
            )
        } catch (_: IOException) {
            DailyRecapState()
        }
    }

    override fun save(state: DailyRecapState) = synchronized(ioLock) {
        val safeHour = state.recapHour.coerceIn(0, 23)
        val safeMinute = state.recapMinute.coerceIn(0, 59)
        val encoded = buildString {
            append(KEY_ENABLED).append('=').append(state.enabled).append('\n')
            append(KEY_RECAP_HOUR).append('=').append(safeHour).append('\n')
            append(KEY_RECAP_MINUTE).append('=').append(safeMinute).append('\n')
            append(KEY_TARGET_DAY).append('=').append(state.targetDay.name).append('\n')
            append(KEY_LAST_SENT_DATE).append('=').append(state.lastSentDate.orEmpty()).append('\n')
        }.toByteArray(StandardCharsets.UTF_8)

        val atomicFile = AtomicFile(targetFile)
        val output = atomicFile.startWrite()
        try {
            output.write(encoded)
            output.flush()
            atomicFile.finishWrite(output)
        } catch (e: Exception) {
            atomicFile.failWrite(output)
            throw e
        }
    }

    companion object {
        private const val DEFAULT_FILE_NAME = "dosa_daily_recap_state.properties"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_RECAP_HOUR = "recapHour"
        private const val KEY_RECAP_MINUTE = "recapMinute"
        private const val KEY_TARGET_DAY = "targetDay"
        private const val KEY_LAST_SENT_DATE = "lastSentDate"
    }
}
