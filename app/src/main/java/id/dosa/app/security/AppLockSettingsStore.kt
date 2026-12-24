package id.dosa.app.security

import android.content.Context
import androidx.core.util.AtomicFile
import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets

enum class AppLockMethod(
    val label: String,
    val description: String,
) {
    BIOMETRIC_ONLY(
        label = "Sidik Jari / Biometrik",
        description = "Gunakan sidik jari atau biometrik kuat perangkat",
    ),
    DEVICE_CREDENTIAL_ONLY(
        label = "Password / PIN HP",
        description = "Gunakan PIN, pola, atau sandi kunci layar perangkat",
    ),
    BIOMETRIC_OR_DEVICE_CREDENTIAL(
        label = "Sidik Jari atau Password HP",
        description = "Bisa menggunakan biometrik maupun kunci layar perangkat",
    ),
}

data class AppLockSettings(
    val enabled: Boolean = false,
    val method: AppLockMethod = AppLockMethod.BIOMETRIC_OR_DEVICE_CREDENTIAL,
)

interface AppLockSettingsStore {
    fun load(): AppLockSettings
    fun save(settings: AppLockSettings)
}

class FileAppLockSettingsStore(
    context: Context,
    fileName: String = DEFAULT_FILE_NAME,
) : AppLockSettingsStore {

    private val targetFile = File(context.applicationContext.noBackupFilesDir, fileName)

    override fun load(): AppLockSettings {
        if (!targetFile.exists()) return AppLockSettings()
        return try {
            val text = String(AtomicFile(targetFile).readFully(), StandardCharsets.UTF_8)
            var enabled = false
            var method = AppLockMethod.BIOMETRIC_OR_DEVICE_CREDENTIAL
            text.lineSequence().forEach { line ->
                val separator = line.indexOf('=')
                if (separator > 0) {
                    val key = line.substring(0, separator).trim()
                    val value = line.substring(separator + 1).trim()
                    when (key) {
                        KEY_ENABLED -> enabled = value.equals("true", ignoreCase = true)
                        KEY_METHOD -> method = runCatching { AppLockMethod.valueOf(value) }
                            .getOrDefault(AppLockMethod.BIOMETRIC_OR_DEVICE_CREDENTIAL)
                    }
                }
            }
            AppLockSettings(enabled = enabled, method = method)
        } catch (_: IOException) {
            AppLockSettings()
        }
    }

    override fun save(settings: AppLockSettings) {
        val content = buildString {
            append(KEY_ENABLED).append('=').append(settings.enabled).append('\n')
            append(KEY_METHOD).append('=').append(settings.method.name).append('\n')
        }.toByteArray(StandardCharsets.UTF_8)

        val atomicFile = AtomicFile(targetFile)
        val output = atomicFile.startWrite()
        try {
            output.write(content)
            output.flush()
            atomicFile.finishWrite(output)
        } catch (e: Exception) {
            atomicFile.failWrite(output)
            throw e
        }
    }

    companion object {
        private const val DEFAULT_FILE_NAME = "dosa_lock_settings.properties"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_METHOD = "method"
    }
}
