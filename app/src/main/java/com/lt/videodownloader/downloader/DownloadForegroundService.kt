package com.lt.videodownloader.downloader

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.lt.videodownloader.LTVideoDownloaderApp

class DownloadForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val downloadId = intent?.getStringExtra(EXTRA_DOWNLOAD_ID) ?: "active_downloads"
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Downloading Video"
        val notificationHelper = (application as LTVideoDownloaderApp).container.notificationHelper
        val notification = notificationHelper.buildProgressNotification(
            downloadId = downloadId,
            title = title,
            progressPercent = 0,
            speedText = "Active background download",
            indeterminate = true,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                downloadId.hashCode(),
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(downloadId.hashCode(), notification)
        }
        return START_NOT_STICKY
    }

    companion object {
        const val EXTRA_DOWNLOAD_ID = "extra_download_id"
        const val EXTRA_TITLE = "extra_title"
    }
}
