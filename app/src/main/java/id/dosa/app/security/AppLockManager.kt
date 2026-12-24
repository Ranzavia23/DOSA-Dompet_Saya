package id.dosa.app.security

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

fun interface MonotonicClock {
    fun elapsedRealtimeMs(): Long
}

class SystemMonotonicClock : MonotonicClock {
    override fun elapsedRealtimeMs(): Long = SystemClock.elapsedRealtime()
}

data class AppLockState(
    val isAppLockEnabled: Boolean = false,
    val lockMethod: AppLockMethod = AppLockMethod.BIOMETRIC_OR_DEVICE_CREDENTIAL,
    val isLocked: Boolean = false,
    val shouldAutoPrompt: Boolean = false,
)

class AppLockManager(
    private val settingsStore: AppLockSettingsStore,
    private val clock: MonotonicClock = SystemMonotonicClock(),
    private val timeoutMs: Long = DEFAULT_LOCK_TIMEOUT_MS,
) {
    private val stateLock = Any()
    private var backgroundedAtMs: Long? = null
    private var isVerifyingInApp: Boolean = false

    private val _lockState: MutableStateFlow<AppLockState>

    init {
        val initial = settingsStore.load()
        _lockState = MutableStateFlow(
            AppLockState(
                isAppLockEnabled = initial.enabled,
                lockMethod = initial.method,
                isLocked = initial.enabled,
                shouldAutoPrompt = initial.enabled,
            ),
        )
    }

    val lockState: StateFlow<AppLockState> = _lockState.asStateFlow()

    fun onAppBackgrounded() {
        synchronized(stateLock) {
            val current = _lockState.value
            // Hanya catat waktu background saat fitur kunci aktif, aplikasi sedang terbuka,
            // dan tidak sedang menjalankan verifikasi pengaturan di dalam aplikasi.
            if (current.isAppLockEnabled && !current.isLocked && !isVerifyingInApp && backgroundedAtMs == null) {
                backgroundedAtMs = clock.elapsedRealtimeMs()
            }
        }
    }

    fun onAppForegrounded() {
        synchronized(stateLock) {
            val recordedAt = backgroundedAtMs
            backgroundedAtMs = null
            val current = _lockState.value
            if (current.isAppLockEnabled && !current.isLocked && !isVerifyingInApp && recordedAt != null) {
                val elapsed = clock.elapsedRealtimeMs() - recordedAt
                if (elapsed < 0L || elapsed >= timeoutMs) {
                    _lockState.value = current.copy(isLocked = true, shouldAutoPrompt = true)
                }
            }
        }
    }

    fun onAuthenticated() {
        synchronized(stateLock) {
            backgroundedAtMs = null
            val current = _lockState.value
            _lockState.value = current.copy(isLocked = false, shouldAutoPrompt = false)
        }
    }

    fun lockNow() {
        synchronized(stateLock) {
            val current = _lockState.value
            if (!current.isAppLockEnabled) return
            backgroundedAtMs = null
            isVerifyingInApp = false
            _lockState.value = current.copy(isLocked = true, shouldAutoPrompt = false)
        }
    }

    fun consumeAutoPrompt() {
        synchronized(stateLock) {
            val current = _lockState.value
            if (current.shouldAutoPrompt) {
                _lockState.value = current.copy(shouldAutoPrompt = false)
            }
        }
    }

    fun beginInAppVerification() {
        synchronized(stateLock) {
            isVerifyingInApp = true
            backgroundedAtMs = null
        }
    }

    fun endInAppVerification() {
        synchronized(stateLock) {
            isVerifyingInApp = false
            backgroundedAtMs = null
        }
    }

    fun enableAppLock(method: AppLockMethod) {
        synchronized(stateLock) {
            settingsStore.save(AppLockSettings(enabled = true, method = method))
            backgroundedAtMs = null
            _lockState.value = AppLockState(
                isAppLockEnabled = true,
                lockMethod = method,
                isLocked = false,
                shouldAutoPrompt = false,
            )
        }
    }

    fun updateLockMethod(method: AppLockMethod) {
        synchronized(stateLock) {
            val current = _lockState.value
            settingsStore.save(AppLockSettings(enabled = current.isAppLockEnabled, method = method))
            backgroundedAtMs = null
            _lockState.value = current.copy(lockMethod = method)
        }
    }

    fun disableAppLock() {
        synchronized(stateLock) {
            val current = _lockState.value
            settingsStore.save(AppLockSettings(enabled = false, method = current.lockMethod))
            backgroundedAtMs = null
            _lockState.value = AppLockState(
                isAppLockEnabled = false,
                lockMethod = current.lockMethod,
                isLocked = false,
                shouldAutoPrompt = false,
            )
        }
    }

    companion object {
        const val DEFAULT_LOCK_TIMEOUT_MS: Long = 30_000L
    }
}
