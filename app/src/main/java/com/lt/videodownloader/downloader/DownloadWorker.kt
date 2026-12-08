package com.lt.videodownloader.downloader

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.lt.videodownloader.LTVideoDownloaderApp

class DownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val downloadId = inputData.getString(KEY_DOWNLOAD_ID) ?: return Result.failure()
        val app = applicationContext as LTVideoDownloaderApp
        val engine = app.container.downloadEngine

        val outcome = engine.executeDownload(
            downloadId = downloadId,
            onForegroundUpdate = { foregroundInfo ->
                runCatching { setForeground(foregroundInfo) }
            },
        )

        return when (outcome) {
            DownloadExecutionOutcome.COMPLETED,
            DownloadExecutionOutcome.PAUSED,
            DownloadExecutionOutcome.CANCELLED -> Result.success()
            DownloadExecutionOutcome.RETRYABLE_FAILURE -> {
                if (runAttemptCount < 3) Result.retry() else Result.failure()
            }
            DownloadExecutionOutcome.PERMANENT_FAILURE -> Result.failure()
        }
    }

    companion object {
        const val KEY_DOWNLOAD_ID = "download_id"
    }
}
