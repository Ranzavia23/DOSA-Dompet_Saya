package id.dosa.app.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockManagerTest {

    private class FakeMonotonicClock(var nowMs: Long = 10_000L) : MonotonicClock {
        override fun elapsedRealtimeMs(): Long = nowMs
    }

    private class InMemoryAppLockSettingsStore(
        private var current: AppLockSettings = AppLockSettings(),
    ) : AppLockSettingsStore {
        var saveCount: Int = 0
            private set

        override fun load(): AppLockSettings = current

        override fun save(settings: AppLockSettings) {
            current = settings
            saveCount += 1
        }
    }

    @Test
    fun defaultDisabled_startsUnlockedAndNeverLocksAfterLongBackground() {
        val clock = FakeMonotonicClock(nowMs = 100_000L)
        val store = InMemoryAppLockSettingsStore()
        val manager = AppLockManager(settingsStore = store, clock = clock)

        assertFalse(manager.lockState.value.isAppLockEnabled)
        assertFalse(manager.lockState.value.isLocked)
        assertFalse(manager.lockState.value.shouldAutoPrompt)

        manager.onAppBackgrounded()
        clock.nowMs += 60_000L
        manager.onAppForegrounded()

        assertFalse(manager.lockState.value.isLocked)

        // lockNow() saat fitur nonaktif tidak boleh mengunci aplikasi
        manager.lockNow()
        assertFalse(manager.lockState.value.isLocked)
    }

    @Test
    fun enabledInStore_startsLockedWithAutoPromptAndRestoresMethod() {
        val clock = FakeMonotonicClock()
        val store = InMemoryAppLockSettingsStore(
            AppLockSettings(
                enabled = true,
                method = AppLockMethod.BIOMETRIC_ONLY,
            ),
        )
        val manager = AppLockManager(settingsStore = store, clock = clock)

        assertTrue(manager.lockState.value.isAppLockEnabled)
        assertEquals(AppLockMethod.BIOMETRIC_ONLY, manager.lockState.value.lockMethod)
        assertTrue(manager.lockState.value.isLocked)
        assertTrue(manager.lockState.value.shouldAutoPrompt)
    }

    @Test
    fun toggleOnOffAndMethodSwitch_persistSettingsAndUpdateState() {
        val clock = FakeMonotonicClock(nowMs = 50_000L)
        val store = InMemoryAppLockSettingsStore()
        val manager = AppLockManager(settingsStore = store, clock = clock)

        manager.enableAppLock(AppLockMethod.DEVICE_CREDENTIAL_ONLY)
        assertTrue(manager.lockState.value.isAppLockEnabled)
        assertEquals(AppLockMethod.DEVICE_CREDENTIAL_ONLY, manager.lockState.value.lockMethod)
        assertFalse(manager.lockState.value.isLocked)
        assertEquals(AppLockSettings(true, AppLockMethod.DEVICE_CREDENTIAL_ONLY), store.load())

        manager.updateLockMethod(AppLockMethod.BIOMETRIC_ONLY)
        assertEquals(AppLockMethod.BIOMETRIC_ONLY, manager.lockState.value.lockMethod)
        assertEquals(AppLockSettings(true, AppLockMethod.BIOMETRIC_ONLY), store.load())

        manager.disableAppLock()
        assertFalse(manager.lockState.value.isAppLockEnabled)
        assertFalse(manager.lockState.value.isLocked)
        assertEquals(AppLockSettings(false, AppLockMethod.BIOMETRIC_ONLY), store.load())
    }

    @Test
    fun backgroundBelowTimeoutWhenEnabled_keepsAppUnlocked() {
        val clock = FakeMonotonicClock(nowMs = 100_000L)
        val store = InMemoryAppLockSettingsStore(AppLockSettings(enabled = true))
        val manager = AppLockManager(settingsStore = store, clock = clock)
        manager.onAuthenticated()

        manager.onAppBackgrounded()
        clock.nowMs += 29_999L
        manager.onAppForegrounded()

        assertFalse(manager.lockState.value.isLocked)
    }

    @Test
    fun backgroundAtAndAboveTimeoutWhenEnabled_locksAppWithAutoPrompt() {
        val clock = FakeMonotonicClock(nowMs = 100_000L)
        val store = InMemoryAppLockSettingsStore(AppLockSettings(enabled = true))
        val manager = AppLockManager(settingsStore = store, clock = clock)
        manager.onAuthenticated()

        manager.onAppBackgrounded()
        clock.nowMs += 30_000L
        manager.onAppForegrounded()

        assertTrue(manager.lockState.value.isLocked)
        assertTrue(manager.lockState.value.shouldAutoPrompt)

        manager.onAuthenticated()
        manager.onAppBackgrounded()
        clock.nowMs += 45_000L
        manager.onAppForegrounded()

        assertTrue(manager.lockState.value.isLocked)
    }

    @Test
    fun repeatedShortBackgroundsWhenEnabled_doNotAccumulateElapsedTime() {
        val clock = FakeMonotonicClock(nowMs = 50_000L)
        val store = InMemoryAppLockSettingsStore(AppLockSettings(enabled = true))
        val manager = AppLockManager(settingsStore = store, clock = clock)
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
        val store = InMemoryAppLockSettingsStore(AppLockSettings(enabled = true))
        val manager = AppLockManager(settingsStore = store, clock = clock)
        assertTrue(manager.lockState.value.isLocked)

        manager.onAppBackgrounded()
        clock.nowMs += 45_000L

        manager.onAuthenticated()
        manager.onAppForegrounded()

        assertFalse(manager.lockState.value.isLocked)
    }

    @Test
    fun inAppSettingsVerificationDuringLongPinEntry_doesNotTriggerFalseLock() {
        val clock = FakeMonotonicClock(nowMs = 200_000L)
        val store = InMemoryAppLockSettingsStore(AppLockSettings(enabled = true))
        val manager = AppLockManager(settingsStore = store, clock = clock)
        manager.onAuthenticated()

        // Pengguna mengetik PIN selama 40 detik saat mengganti metode kunci dari sheet pengaturan
        manager.beginInAppVerification()
        manager.onAppBackgrounded()
        clock.nowMs += 40_000L
        manager.onAppForegrounded()
        manager.updateLockMethod(AppLockMethod.DEVICE_CREDENTIAL_ONLY)
        manager.endInAppVerification()

        assertFalse(manager.lockState.value.isLocked)
        assertEquals(AppLockMethod.DEVICE_CREDENTIAL_ONLY, manager.lockState.value.lockMethod)
    }

    @Test
    fun manualLockNowWhenEnabled_locksImmediatelyWithoutAutoPromptSpam() {
        val clock = FakeMonotonicClock(nowMs = 100_000L)
        val store = InMemoryAppLockSettingsStore(AppLockSettings(enabled = true))
        val manager = AppLockManager(settingsStore = store, clock = clock)
        manager.onAuthenticated()

        manager.lockNow()

        assertTrue(manager.lockState.value.isLocked)
        assertFalse(manager.lockState.value.shouldAutoPrompt)
    }

    @Test
    fun defensiveNegativeElapsedClockWhenEnabled_locksAppSafely() {
        val clock = FakeMonotonicClock(nowMs = 100_000L)
        val store = InMemoryAppLockSettingsStore(AppLockSettings(enabled = true))
        val manager = AppLockManager(settingsStore = store, clock = clock)
        manager.onAuthenticated()

        manager.onAppBackgrounded()
        clock.nowMs = 50_000L
        manager.onAppForegrounded()

        assertTrue(manager.lockState.value.isLocked)
    }
}
