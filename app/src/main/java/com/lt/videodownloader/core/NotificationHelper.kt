package com.lt.videodownloader.core

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.lt.videodownloader.MainActivity
import com.lt.videodownloader.R

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_DOWNLOADS = "lt_video_downloads"
        const val CHANNEL_STATUS = "lt_video_status"
    }

    init {
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val progressChannel = NotificationChannel(
                CHANNEL_DOWNLOADS,
                context.getString(R.string.notif_channel_downloads_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = context.getString(R.string.notif_channel_downloads_desc)
                setShowBadge(false)
            }

            val statusChannel = NotificationChannel(
                CHANNEL_STATUS,
                "Download Alerts",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Completion and failure notifications for video downloads."
            }

            manager.createNotificationChannel(progressChannel)
            manager.createNotificationChannel(statusChannel)
        }
    }

    fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildProgressNotification(
        downloadId: String,
        title: String,
        progressPercent: Int,
        speedText: String,
        indeterminate: Boolean = false,
    ): Notification {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_tab", "downloads")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            downloadId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val statusLine = if (indeterminate) "Starting download…" else "$progressPercent% • $speedText"

        return NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(statusLine)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, progressPercent.coerceIn(0, 100), indeterminate)
            .setContentIntent(pendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun safeNotify(notificationId: Int, notification: Notification, enabled: Boolean) {
        if (!enabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
    }

    fun notifyStarted(downloadId: String, title: String, enabled: Boolean) {
        val notification = buildProgressNotification(
            downloadId = downloadId,
            title = title,
            progressPercent = 0,
            speedText = "Connecting…",
            indeterminate = true,
        )
        safeNotify(downloadId.hashCode(), notification, enabled)
    }

    fun notifyPaused(downloadId: String, title: String, progressPercent: Int, enabled: Boolean) {
        val notification = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(android.R.drawable.ic_media_pause)
            .setContentTitle("Download Paused")
            .setContentText("$title ($progressPercent%)")
            .setAutoCancel(true)
            .build()
        safeNotify(downloadId.hashCode(), notification, enabled)
    }

    fun notifyCompleted(downloadId: String, title: String, enabled: Boolean) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("navigate_tab", "completed")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            downloadId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Download Completed")
            .setContentText(title)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        safeNotify(downloadId.hashCode(), notification, enabled)
    }

    fun notifyFailed(downloadId: String, title: String, reason: String, enabled: Boolean) {
        val notification = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Download Failed")
            .setContentText("$title: $reason")
            .setStyle(NotificationCompat.BigTextStyle().bigText("$title: $reason"))
            .setAutoCancel(true)
            .build()
        safeNotify(downloadId.hashCode(), notification, enabled)
    }

    fun cancelNotification(downloadId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(downloadId.hashCode())
        }
    }
}
