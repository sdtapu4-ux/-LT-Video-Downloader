package com.lt.videodownloader.downloader

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

open class DownloadScheduler(private val context: Context) {

    open fun enqueue(downloadId: String, wifiOnly: Boolean) {
        val networkType = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkType)
            .setRequiresStorageNotLow(true)
            .build()

        val data = Data.Builder()
            .putString(DownloadWorker.KEY_DOWNLOAD_ID, downloadId)
            .build()

        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(constraints)
            .setInputData(data)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .addTag("download_$downloadId")
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            "lt_download_$downloadId",
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    open fun cancel(downloadId: String) {
        WorkManager.getInstance(context).cancelUniqueWork("lt_download_$downloadId")
    }
}
