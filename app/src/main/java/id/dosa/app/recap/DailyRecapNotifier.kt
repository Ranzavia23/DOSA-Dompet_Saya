package id.dosa.app.recap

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

class DailyRecapNotifier(
    context: Context,
) : DailyRecapNotificationSender {

    private val appContext = context.applicationContext

    fun ensureChannel() {
        val manager = appContext.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Rekap Harian",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Ringkasan pemasukan dan pengeluaran harian dari catatan kemarin."
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        manager.createNotificationChannel(channel)
    }

    override fun hasPermission(): Boolean {
        val granted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(appContext).areNotificationsEnabled()
    }

    override fun showDailyRecap(content: DailyRecapNotificationContent): Boolean =
        notifyInternal(NOTIFICATION_ID_DAILY, content)

    override fun showPreviewRecap(content: DailyRecapNotificationContent): Boolean =
        notifyInternal(NOTIFICATION_ID_PREVIEW, content)

    @SuppressLint("MissingPermission")
    private fun notifyInternal(
        notificationId: Int,
        content: DailyRecapNotificationContent,
    ): Boolean {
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

        NotificationManagerCompat.from(appContext).notify(notificationId, privateNotification)
        return true
    }

    companion object {
        const val CHANNEL_ID = "dosa_daily_recap"
        private const val NOTIFICATION_ID_DAILY = 3001
        private const val NOTIFICATION_ID_PREVIEW = 3002
        private const val REQUEST_CODE_OPEN_APP = 3000
    }
}
