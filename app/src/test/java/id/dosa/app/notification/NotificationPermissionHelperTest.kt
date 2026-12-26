package id.dosa.app.notification

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationPermissionHelperTest {

    @Test
    fun requiresRuntimePermission_falseForApi30To32_andTrueForApi33To36() {
        for (api in listOf(30, 31, 32)) {
            assertFalse("API $api tidak membutuhkan runtime permission POST_NOTIFICATIONS", NotificationPermissionHelper.requiresRuntimePermission(api))
        }
        for (api in listOf(33, 34, 35, 36)) {
            assertTrue("API $api membutuhkan runtime permission POST_NOTIFICATIONS", NotificationPermissionHelper.requiresRuntimePermission(api))
        }
    }

    @Test
    fun evaluateNotificationAccess_api30To32_usesOsSettingOnlyAndNeverChecksPostNotifications() {
        for (api in listOf(30, 31, 32)) {
            val allowedWhenEnabled = NotificationPermissionHelper.evaluateNotificationAccess(
                sdkInt = api,
                areNotificationsEnabled = true,
                checkPostNotificationsGranted = {
                    throw AssertionError("POST_NOTIFICATIONS tidak boleh dicek pada API $api")
                },
            )
            assertTrue("API $api dengan notifikasi OS aktif harus diizinkan", allowedWhenEnabled)

            val allowedWhenDisabled = NotificationPermissionHelper.evaluateNotificationAccess(
                sdkInt = api,
                areNotificationsEnabled = false,
                checkPostNotificationsGranted = {
                    throw AssertionError("POST_NOTIFICATIONS tidak boleh dicek pada API $api")
                },
            )
            assertFalse("API $api dengan notifikasi OS mati harus tidak diizinkan", allowedWhenDisabled)
        }
    }

    @Test
    fun evaluateNotificationAccess_api33To36_requiresBothPostNotificationsAndOsSetting() {
        for (api in listOf(33, 34, 35, 36)) {
            var checkedCount = 0
            val allowedWhenBothActive = NotificationPermissionHelper.evaluateNotificationAccess(
                sdkInt = api,
                areNotificationsEnabled = true,
                checkPostNotificationsGranted = {
                    checkedCount += 1
                    true
                },
            )
            assertTrue("API $api dengan izin dan notifikasi OS aktif harus diizinkan", allowedWhenBothActive)
            assertEquals(1, checkedCount)

            val deniedWhenRuntimeMissing = NotificationPermissionHelper.evaluateNotificationAccess(
                sdkInt = api,
                areNotificationsEnabled = true,
                checkPostNotificationsGranted = {
                    checkedCount += 1
                    false
                },
            )
            assertFalse("API $api tanpa POST_NOTIFICATIONS harus ditolak", deniedWhenRuntimeMissing)
            assertEquals(2, checkedCount)

            val deniedWhenOsDisabled = NotificationPermissionHelper.evaluateNotificationAccess(
                sdkInt = api,
                areNotificationsEnabled = false,
                checkPostNotificationsGranted = { true },
            )
            assertFalse("API $api dengan notifikasi OS mati harus ditolak", deniedWhenOsDisabled)
        }
    }

    @Test
    fun shouldShowRuntimeRequestAction_neverShownOnApi30To32_andFollowsFallbackOnApi33Plus() {
        for (api in listOf(30, 31, 32)) {
            assertFalse(
                NotificationPermissionHelper.shouldShowRuntimeRequestAction(
                    sdkInt = api,
                    hasNotificationPermission = false,
                    isSettingsFallbackRequired = false,
                ),
            )
            assertFalse(
                NotificationPermissionHelper.shouldShowRuntimeRequestAction(
                    sdkInt = api,
                    hasNotificationPermission = false,
                    isSettingsFallbackRequired = true,
                ),
            )
            assertFalse(
                NotificationPermissionHelper.shouldShowRuntimeRequestAction(
                    sdkInt = api,
                    hasNotificationPermission = true,
                    isSettingsFallbackRequired = false,
                ),
            )
        }

        for (api in listOf(33, 34, 35, 36)) {
            assertTrue(
                NotificationPermissionHelper.shouldShowRuntimeRequestAction(
                    sdkInt = api,
                    hasNotificationPermission = false,
                    isSettingsFallbackRequired = false,
                ),
            )
            assertFalse(
                NotificationPermissionHelper.shouldShowRuntimeRequestAction(
                    sdkInt = api,
                    hasNotificationPermission = false,
                    isSettingsFallbackRequired = true,
                ),
            )
            assertFalse(
                NotificationPermissionHelper.shouldShowRuntimeRequestAction(
                    sdkInt = api,
                    hasNotificationPermission = true,
                    isSettingsFallbackRequired = false,
                ),
            )
        }
    }
}
