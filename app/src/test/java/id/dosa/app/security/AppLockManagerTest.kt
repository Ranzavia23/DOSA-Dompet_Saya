package id.dosa.app.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockManagerTest {

    private class FakeMonotonicClock(var nowMs: Long = 10_000L) : MonotonicClock {
        override fun elapsedRealtimeMs(): Long = nowMs
    }

    @Test
    fun initialState_isLockedWithAutoPromptEnabled() {
        val clock = FakeMonotonicClock()
        val manager = AppLockManager(clock = clock)

        assertTrue(manager.lockState.value.isLocked)
        assertTrue(manager.lockState.value.shouldAutoPrompt)
    }

    @Test
    fun onAuthenticated_unlocksApp() {
        val clock = FakeMonotonicClock()
        val manager = AppLockManager(clock = clock)

        manager.onAuthenticated()

        assertFalse(manager.lockState.value.isLocked)
    }

    @Test
    fun backgroundBelowTimeout_keepsAppUnlocked() {
        val clock = FakeMonotonicClock(nowMs = 100_000L)
        val manager = AppLockManager(clock = clock)
        manager.onAuthenticated()

        manager.onAppBackgrounded()
        clock.nowMs += 29_999L
        manager.onAppForegrounded()

        assertFalse(manager.lockState.value.isLocked)
    }

    @Test
    fun backgroundAtExactTimeout_locksAppWithAutoPrompt() {
        val clock = FakeMonotonicClock(nowMs = 100_000L)
        val manager = AppLockManager(clock = clock)
        manager.onAuthenticated()

        manager.onAppBackgrounded()
        clock.nowMs += 30_000L
        manager.onAppForegrounded()

        assertTrue(manager.lockState.value.isLocked)
        assertTrue(manager.lockState.value.shouldAutoPrompt)
    }

    @Test
    fun backgroundAboveTimeout_locksApp() {
        val clock = FakeMonotonicClock(nowMs = 100_000L)
        val manager = AppLockManager(clock = clock)
        manager.onAuthenticated()

        manager.onAppBackgrounded()
        clock.nowMs += 45_000L
        manager.onAppForegrounded()

        assertTrue(manager.lockState.value.isLocked)
    }

    @Test
    fun repeatedShortBackgrounds_doNotAccumulateElapsedTime() {
        val clock = FakeMonotonicClock(nowMs = 50_000L)
        val manager = AppLockManager(clock = clock)
        manager.onAuthenticated()

        manager.onAppBackgrounded()
        clock.nowMs += 20_000L
        manager.onAppForegrounded()
        assertFalse(manager.lockState.value.isLocked)

        manager.onAppBackgrounded()
        clock.nowMs += 20_000L
        manager.onAppForegrounded()
        assertFalse(manager.lockState.value.isLocked)
    }

    @Test
    fun backgroundWhileLockedDuringPinEntry_doesNotCauseFalseRelockAfterAuthentication() {
        val clock = FakeMonotonicClock(nowMs = 200_000L)
        val manager = AppLockManager(clock = clock)
        assertTrue(manager.lockState.value.isLocked)

        // Simulasi OS memicu ON_STOP sementara pengguna mengetik PIN perangkat selama 45 detik
        manager.onAppBackgrounded()
        clock.nowMs += 45_000L

        // Autentikasi berhasil lalu proses kembali ke foreground
        manager.onAuthenticated()
        manager.onAppForegrounded()

        assertFalse(manager.lockState.value.isLocked)
    }

    @Test
    fun manualLockNow_locksImmediatelyWithoutAutoPromptSpam() {
        val clock = FakeMonotonicClock(nowMs = 100_000L)
        val manager = AppLockManager(clock = clock)
        manager.onAuthenticated()

        manager.lockNow()

        assertTrue(manager.lockState.value.isLocked)
        assertFalse(manager.lockState.value.shouldAutoPrompt)
    }

    @Test
    fun defensiveNegativeElapsedClock_locksAppSafely() {
        val clock = FakeMonotonicClock(nowMs = 100_000L)
        val manager = AppLockManager(clock = clock)
        manager.onAuthenticated()

        manager.onAppBackgrounded()
        clock.nowMs = 50_000L
        manager.onAppForegrounded()

        assertTrue(manager.lockState.value.isLocked)
    }
}
