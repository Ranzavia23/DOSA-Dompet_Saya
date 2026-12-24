package id.dosa.app.schedule

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import id.dosa.app.MainActivity
import id.dosa.app.R

class ScheduledTransferNotifier(
    context: Context,
) {
    private val appContext = context.applicationContext

    fun ensureChannel() {
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Transfer Terjadwal",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Pemberitahuan hasil eksekusi dan peringatan saldo transfer terjadwal."
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }

    fun hasPermission(): Boolean {
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(appContext).areNotificationsEnabled()
    }

    fun notify(event: ScheduledExecutionEvent): Boolean {
        val content = ScheduledTransferNotificationFormatter.format(event)
        return notifyContent(content)
    }

    @SuppressLint("MissingPermission")
    fun notifyContent(content: ScheduledTransferNotificationContent): Boolean {
        if (!hasPermission()) return false
        ensureChannel()

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            appContext,
            REQUEST_CODE_OPEN_APP,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val publicVersion = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_recap)
            .setContentTitle(content.publicTitle)
            .setContentText(content.publicText)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()

        val privateNotification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_recap)
            .setContentTitle(content.privateTitle)
            .setContentText(content.privateText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(content.privateText))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        val notificationId = notificationIdFor(content.scheduleId, content.executionDate)
        NotificationManagerCompat.from(appContext).notify(notificationId, privateNotification)
        return true
    }

    companion object {
        const val CHANNEL_ID = "dosa_scheduled_transfer"
        private const val REQUEST_CODE_OPEN_APP = 4000
        private const val NOTIFICATION_ID_BASE = 4000
        private const val NOTIFICATION_ID_RANGE = 500_000

        fun notificationIdFor(scheduleId: String, executionDate: String): Int {
            val positiveHash = "$scheduleId|$executionDate".hashCode() and 0x7FFFFFFF
            return NOTIFICATION_ID_BASE + (positiveHash % NOTIFICATION_ID_RANGE)
        }
    }
}
