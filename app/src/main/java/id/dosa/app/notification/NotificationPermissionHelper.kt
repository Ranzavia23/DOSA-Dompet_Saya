package id.dosa.app.notification

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object NotificationPermissionHelper {
    const val RUNTIME_PERMISSION_MIN_SDK = Build.VERSION_CODES.TIRAMISU

    fun requiresRuntimePermission(sdkInt: Int = Build.VERSION.SDK_INT): Boolean =
        sdkInt >= RUNTIME_PERMISSION_MIN_SDK

    fun evaluateNotificationAccess(
        sdkInt: Int,
        areNotificationsEnabled: Boolean,
        checkPostNotificationsGranted: () -> Boolean,
    ): Boolean {
        if (!areNotificationsEnabled) return false
        return if (requiresRuntimePermission(sdkInt)) {
            checkPostNotificationsGranted()
        } else {
            true
        }
    }

    fun shouldShowRuntimeRequestAction(
        sdkInt: Int,
        hasNotificationPermission: Boolean,
        isSettingsFallbackRequired: Boolean,
    ): Boolean {
        if (hasNotificationPermission) return false
        if (!requiresRuntimePermission(sdkInt)) return false
        return !isSettingsFallbackRequired
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val appContext = context.applicationContext
        val areEnabled = NotificationManagerCompat.from(appContext).areNotificationsEnabled()
        if (!areEnabled) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val runtimeGranted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            evaluateNotificationAccess(
                sdkInt = Build.VERSION.SDK_INT,
                areNotificationsEnabled = true,
                checkPostNotificationsGranted = { runtimeGranted },
            )
        } else {
            evaluateNotificationAccess(
                sdkInt = Build.VERSION.SDK_INT,
                areNotificationsEnabled = true,
                checkPostNotificationsGranted = { false },
            )
        }
    }

    fun isRuntimePostNotificationsGranted(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context.applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
}
