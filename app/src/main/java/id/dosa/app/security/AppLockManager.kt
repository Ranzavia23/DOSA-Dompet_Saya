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
    val isLocked: Boolean = true,
    val shouldAutoPrompt: Boolean = true,
)

class AppLockManager(
    private val clock: MonotonicClock = SystemMonotonicClock(),
    private val timeoutMs: Long = DEFAULT_LOCK_TIMEOUT_MS,
) {
    private val stateLock = Any()
    private var backgroundedAtMs: Long? = null

    private val _lockState = MutableStateFlow(
        AppLockState(isLocked = true, shouldAutoPrompt = true),
    )
    val lockState: StateFlow<AppLockState> = _lockState.asStateFlow()

    fun onAppBackgrounded() {
        synchronized(stateLock) {
            // Hanya catat waktu background saat aplikasi benar-benar terbuka (!isLocked)
            // agar waktu mengetik PIN/biometrik tidak memicu false-lock.
            if (!_lockState.value.isLocked && backgroundedAtMs == null) {
                backgroundedAtMs = clock.elapsedRealtimeMs()
            }
        }
    }

    fun onAppForegrounded() {
        synchronized(stateLock) {
            val recordedAt = backgroundedAtMs
            backgroundedAtMs = null
            if (!_lockState.value.isLocked && recordedAt != null) {
                val elapsed = clock.elapsedRealtimeMs() - recordedAt
                if (elapsed < 0L || elapsed >= timeoutMs) {
                    _lockState.value = AppLockState(isLocked = true, shouldAutoPrompt = true)
                }
            }
        }
    }

    fun onAuthenticated() {
        synchronized(stateLock) {
            backgroundedAtMs = null
            _lockState.value = AppLockState(isLocked = false, shouldAutoPrompt = false)
        }
    }

    fun lockNow() {
        synchronized(stateLock) {
            backgroundedAtMs = null
            _lockState.value = AppLockState(isLocked = true, shouldAutoPrompt = false)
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

    companion object {
        const val DEFAULT_LOCK_TIMEOUT_MS: Long = 30_000L
    }
}
