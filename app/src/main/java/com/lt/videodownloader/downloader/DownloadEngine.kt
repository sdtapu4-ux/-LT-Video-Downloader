package com.lt.videodownloader.downloader

import android.content.Context
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.work.ForegroundInfo
import com.lt.videodownloader.core.NetworkSecurityValidator
import com.lt.videodownloader.core.NotificationHelper
import com.lt.videodownloader.core.SafeHttpExecutor
import com.lt.videodownloader.core.StorageHelper
import com.lt.videodownloader.data.local.DownloadEntity
import com.lt.videodownloader.data.local.VideoEntity
import com.lt.videodownloader.data.repository.DownloadRepository
import com.lt.videodownloader.data.repository.SettingsRepository
import com.lt.videodownloader.data.repository.VideoLibraryRepository
import com.lt.videodownloader.domain.model.DownloadError
import com.lt.videodownloader.domain.model.DownloadStatus
import com.lt.videodownloader.domain.model.VideoInformation
import com.lt.videodownloader.domain.model.VideoQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class DownloadExecutionOutcome {
    COMPLETED,
    PAUSED,
    CANCELLED,
    RETRYABLE_FAILURE,
    PERMANENT_FAILURE,
}

enum class ControlSignal {
    PAUSE,
    CANCEL,
}

class DownloadEngine(
    private val context: Context,
    private val downloadRepository: DownloadRepository,
    private val videoLibraryRepository: VideoLibraryRepository,
    private val settingsRepository: SettingsRepository,
    private val storageHelper: StorageHelper,
    private val notificationHelper: NotificationHelper,
    private val httpExecutor: SafeHttpExecutor,
    private val scheduler: DownloadScheduler,
) {
    private val activeSignals = ConcurrentHashMap<String, ControlSignal>()

    suspend fun startNewDownload(
        videoInfo: VideoInformation,
        quality: VideoQuality,
    ): Result<String> {
        val settings = settingsRepository.settings.first()
        val expectedSize = quality.fileSizeBytes ?: 0L
        if (!storageHelper.hasEnoughStorage(expectedSize)) {
            return Result.failure(IllegalStateException(DownloadError.StorageFull().message))
        }

        val id = UUID.randomUUID().toString()
        val ext = quality.format.lowercase().ifBlank { "mp4" }
        val safeFileName = NetworkSecurityValidator.sanitizeFilename("${videoInfo.title}_${quality.label}", ext)
        val now = System.currentTimeMillis()

        val entity = DownloadEntity(
            id = id,
            sourceUrl = videoInfo.sourceUrl,
            downloadUrl = quality.downloadUrl,
            fileName = safeFileName,
            title = videoInfo.title,
            sourceName = videoInfo.sourceName,
            resolution = quality.resolution,
            qualityLabel = quality.label,
            format = quality.format,
            mimeType = quality.mimeType,
            fileSizeBytes = expectedSize,
            downloadedBytes = 0L,
            downloadProgress = 0f,
            speedBytesPerSec = 0L,
            status = DownloadStatus.QUEUED,
            supportsRange = quality.supportsRange,
            thumbnailUrl = videoInfo.thumbnailUrl,
            createdAt = now,
            updatedAt = now,
        )

        downloadRepository.upsertDownload(entity)
        downloadRepository.enqueueQueueItem(id, priority = 0, state = "PENDING")
        notificationHelper.notifyStarted(id, videoInfo.title, settings.notificationsEnabled)
        dispatchNextQueuedIfCapacity()
        return Result.success(id)
    }

    suspend fun pauseDownload(id: String) {
        activeSignals[id] = ControlSignal.PAUSE
        scheduler.cancel(id)
        val current = downloadRepository.getDownload(id) ?: return
        if (current.status == DownloadStatus.DOWNLOADING || current.status == DownloadStatus.QUEUED) {
            downloadRepository.updateStatus(id, DownloadStatus.PAUSED, null)
            downloadRepository.updateQueueState(id, "PAUSED")
            val settings = settingsRepository.settings.first()
            val percent = (current.downloadProgress * 100).toInt()
            notificationHelper.notifyPaused(id, current.title, percent, settings.notificationsEnabled)
            dispatchNextQueuedIfCapacity()
        }
    }

    suspend fun resumeDownload(id: String) {
        activeSignals.remove(id)
        val current = downloadRepository.getDownload(id) ?: return
        if (current.status == DownloadStatus.PAUSED || current.status == DownloadStatus.FAILED) {
            downloadRepository.updateStatus(id, DownloadStatus.QUEUED, null)
            downloadRepository.enqueueQueueItem(id, priority = 1, state = "PENDING")
            dispatchNextQueuedIfCapacity()
        }
    }

    suspend fun retryDownload(id: String) {
        activeSignals.remove(id)
        downloadRepository.getDownload(id) ?: return
        downloadRepository.updateStatus(id, DownloadStatus.QUEUED, null)
        downloadRepository.enqueueQueueItem(id, priority = 1, state = "PENDING")
        dispatchNextQueuedIfCapacity()
    }

    suspend fun cancelDownload(id: String) {
        activeSignals[id] = ControlSignal.CANCEL
        scheduler.cancel(id)
        val current = downloadRepository.getDownload(id)
        if (current != null) {
            val partial = storageHelper.createUniquePartialFile(id, current.fileName)
            if (partial.exists()) {
                partial.delete()
            }
            downloadRepository.updateStatus(id, DownloadStatus.CANCELLED, "Cancelled by user")
            downloadRepository.deleteDownload(id)
        } else {
            downloadRepository.removeQueueItem(id)
        }
        notificationHelper.cancelNotification(id)
        dispatchNextQueuedIfCapacity()
    }

    suspend fun deleteDownload(entity: DownloadEntity) {
        activeSignals[entity.id] = ControlSignal.CANCEL
        scheduler.cancel(entity.id)
        val partial = storageHelper.createUniquePartialFile(entity.id, entity.fileName)
        if (partial.exists()) partial.delete()
        storageHelper.deleteLocalFile(entity.localFileUri, entity.localFilePath)
        downloadRepository.deleteDownload(entity.id)
        notificationHelper.cancelNotification(entity.id)
        dispatchNextQueuedIfCapacity()
    }

    suspend fun pauseAll() {
        val active = downloadRepository.getActiveDownloadsList()
        for (item in active) {
            activeSignals[item.id] = ControlSignal.PAUSE
            scheduler.cancel(item.id)
            downloadRepository.updateStatus(item.id, DownloadStatus.PAUSED, null)
            downloadRepository.updateQueueState(item.id, "PAUSED")
        }
    }

    suspend fun resumeAll() {
        val paused = downloadRepository.getPausedDownloadsList()
        for (item in paused) {
            activeSignals.remove(item.id)
            downloadRepository.updateStatus(item.id, DownloadStatus.QUEUED, null)
            downloadRepository.enqueueQueueItem(item.id, priority = 0, state = "PENDING")
        }
        dispatchNextQueuedIfCapacity()
    }

    suspend fun restorePendingDownloadsOnStartup() {
        val allActive = downloadRepository.getActiveDownloadsList()
        for (item in allActive) {
            if (item.status == DownloadStatus.DOWNLOADING) {
                downloadRepository.updateStatus(item.id, DownloadStatus.QUEUED, null)
            }
            downloadRepository.enqueueQueueItem(item.id, priority = 0, state = "PENDING")
        }
        dispatchNextQueuedIfCapacity()
    }

    suspend fun dispatchNextQueuedIfCapacity() {
        val settings = settingsRepository.settings.first()
        val limit = settings.effectiveSimultaneousDownloads
        val activeEntities = downloadRepository.getActiveDownloadsList()
        val currentlyDownloadingCount = activeEntities.count { it.status == DownloadStatus.DOWNLOADING }
        val activeQueueCount = downloadRepository.getPendingQueueItems().count { it.queueState == "ACTIVE" }
        val runningCount = maxOf(currentlyDownloadingCount, activeQueueCount)
        var availableSlots = (limit - runningCount).coerceAtLeast(0)
        if (availableSlots == 0) return

        val pendingQueue = downloadRepository.getPendingQueueItems()
            .filter { it.queueState == "PENDING" }
        for (queueItem in pendingQueue) {
            if (availableSlots <= 0) break
            val entity = downloadRepository.getDownload(queueItem.downloadId)
            if (entity == null || entity.status != DownloadStatus.QUEUED) {
                downloadRepository.removeQueueItem(queueItem.downloadId)
                continue
            }
            downloadRepository.updateQueueState(queueItem.downloadId, "ACTIVE")
            scheduler.enqueue(queueItem.downloadId, wifiOnly = settings.wifiOnly)
            availableSlots--
        }
    }

    suspend fun executeDownload(
        downloadId: String,
        onForegroundUpdate: (suspend (ForegroundInfo) -> Unit)? = null,
    ): DownloadExecutionOutcome = withContext(Dispatchers.IO) {
        val entity = downloadRepository.getDownload(downloadId)
            ?: run {
                downloadRepository.removeQueueItem(downloadId)
                return@withContext DownloadExecutionOutcome.CANCELLED
            }

        if (entity.status == DownloadStatus.CANCELLED) {
            downloadRepository.removeQueueItem(downloadId)
            return@withContext DownloadExecutionOutcome.CANCELLED
        }
        if (activeSignals[downloadId] == ControlSignal.PAUSE || entity.status == DownloadStatus.PAUSED) {
            downloadRepository.updateQueueState(downloadId, "PAUSED")
            return@withContext DownloadExecutionOutcome.PAUSED
        }

        val settings = settingsRepository.settings.first()
        if (!isNetworkSatisfied(settings.wifiOnly)) {
            val reason = DownloadError.NetworkUnavailable().message
            downloadRepository.updateStatus(downloadId, DownloadStatus.FAILED, reason)
            downloadRepository.updateQueueState(downloadId, "FAILED")
            notificationHelper.notifyFailed(downloadId, entity.title, reason, settings.notificationsEnabled)
            dispatchNextQueuedIfCapacity()
            return@withContext if (settings.autoRetry) DownloadExecutionOutcome.RETRYABLE_FAILURE else DownloadExecutionOutcome.PERMANENT_FAILURE
        }

        if (!storageHelper.hasEnoughStorage(entity.fileSizeBytes)) {
            val reason = DownloadError.StorageFull().message
            downloadRepository.updateStatus(downloadId, DownloadStatus.FAILED, reason)
            downloadRepository.updateQueueState(downloadId, "FAILED")
            notificationHelper.notifyFailed(downloadId, entity.title, reason, settings.notificationsEnabled)
            dispatchNextQueuedIfCapacity()
            return@withContext DownloadExecutionOutcome.PERMANENT_FAILURE
        }

        val partialFile = storageHelper.createUniquePartialFile(downloadId, entity.fileName)
        var existingBytes = if (partialFile.exists() && entity.supportsRange) partialFile.length() else 0L
        var effectiveSupportsRange = entity.supportsRange

        downloadRepository.updateStatus(downloadId, DownloadStatus.DOWNLOADING, null)
        downloadRepository.updateQueueState(downloadId, "ACTIVE")
        onForegroundUpdate?.invoke(
            createForegroundInfo(
                downloadId = downloadId,
                title = entity.title,
                progressPercent = 0,
                speedText = "Connecting…",
                indeterminate = true,
            )
        )

        try {
            val headers = if (existingBytes > 0L) {
                mapOf("Range" to "bytes=$existingBytes-")
            } else {
                emptyMap()
            }

            val (_, response) = httpExecutor.executeWithSafeRedirects(
                initialUrl = entity.downloadUrl,
                method = "GET",
                extraHeaders = headers,
            )

            response.use { resp ->
                if (resp.code == 416) {
                    // Range invalid/stale; restart cleanly
                    partialFile.delete()
                    existingBytes = 0L
                    throw IOException(DownloadError.ResumeUnavailable().message)
                }

                if (!resp.isSuccessful && resp.code != 206) {
                    val serverErr = DownloadError.ServerError(resp.code)
                    downloadRepository.updateStatus(downloadId, DownloadStatus.FAILED, serverErr.message)
                    downloadRepository.updateQueueState(downloadId, "FAILED")
                    notificationHelper.notifyFailed(downloadId, entity.title, serverErr.message, settings.notificationsEnabled)
                    dispatchNextQueuedIfCapacity()
                    val retryable = resp.code >= 500 || resp.code == 429
                    return@withContext if (retryable && settings.autoRetry) {
                        DownloadExecutionOutcome.RETRYABLE_FAILURE
                    } else {
                        DownloadExecutionOutcome.PERMANENT_FAILURE
                    }
                }

                val isResumed = resp.code == 206 && existingBytes > 0L
                if (!isResumed && existingBytes > 0L) {
                    // Server returned 200 instead of 206; reset partial file cleanly to prevent corruption
                    partialFile.delete()
                    existingBytes = 0L
                    effectiveSupportsRange = false
                    downloadRepository.upsertDownload(
                        entity.copy(
                            supportsRange = false,
                            downloadedBytes = 0L,
                            downloadProgress = 0f,
                            errorMessage = DownloadError.ResumeUnavailable().message,
                            status = DownloadStatus.DOWNLOADING,
                            updatedAt = System.currentTimeMillis(),
                        )
                    )
                }

                val contentLength = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val totalBytes = when {
                    isResumed && resp.header("Content-Range") != null -> {
                        resp.header("Content-Range")?.substringAfter('/', "")?.toLongOrNull()
                            ?: if (contentLength > 0) existingBytes + contentLength else entity.fileSizeBytes
                    }
                    contentLength > 0 -> contentLength
                    else -> entity.fileSizeBytes
                }

                val body = resp.body ?: throw IOException("Empty response body from media server.")
                val buffer = ByteArray(32 * 1024)
                var downloaded = existingBytes
                var lastReportTime = System.currentTimeMillis()
                var bytesSinceLastReport = 0L

                FileOutputStream(partialFile, isResumed).use { output ->
                    body.byteStream().use { input ->
                        while (true) {
                            when (activeSignals[downloadId]) {
                                ControlSignal.PAUSE -> {
                                    output.flush()
                                    val progress = computeProgress(downloaded, totalBytes)
                                    downloadRepository.updateProgress(
                                        id = downloadId,
                                        downloadedBytes = downloaded,
                                        totalBytes = totalBytes,
                                        progress = progress,
                                        speedBytesPerSec = 0L,
                                        status = DownloadStatus.PAUSED,
                                    )
                                    downloadRepository.updateQueueState(downloadId, "PAUSED")
                                    dispatchNextQueuedIfCapacity()
                                    return@withContext DownloadExecutionOutcome.PAUSED
                                }
                                ControlSignal.CANCEL -> {
                                    output.flush()
                                    partialFile.delete()
                                    downloadRepository.removeQueueItem(downloadId)
                                    dispatchNextQueuedIfCapacity()
                                    return@withContext DownloadExecutionOutcome.CANCELLED
                                }
                                null -> Unit
                            }

                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            bytesSinceLastReport += read

                            val now = System.currentTimeMillis()
                            val elapsedMs = now - lastReportTime
                            if (elapsedMs >= 350L) {
                                val speed = (bytesSinceLastReport * 1000L) / elapsedMs.coerceAtLeast(1L)
                                val progress = computeProgress(downloaded, totalBytes)
                                downloadRepository.updateProgress(
                                    id = downloadId,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes,
                                    progress = progress,
                                    speedBytesPerSec = speed,
                                    status = DownloadStatus.DOWNLOADING,
                                )
                                onForegroundUpdate?.invoke(
                                    createForegroundInfo(
                                        downloadId = downloadId,
                                        title = entity.title,
                                        progressPercent = (progress * 100).toInt(),
                                        speedText = com.lt.videodownloader.core.FormatUtils.formatSpeed(speed),
                                        indeterminate = totalBytes <= 0L,
                                    )
                                )
                                lastReportTime = now
                                bytesSinceLastReport = 0L
                            }
                        }
                        output.flush()
                    }
                }

                // Verify integrity before marking completed
                if (!partialFile.exists() || partialFile.length() == 0L) {
                    val invalidErr = DownloadError.InvalidFile("Downloaded file is empty.")
                    downloadRepository.updateStatus(downloadId, DownloadStatus.FAILED, invalidErr.message)
                    downloadRepository.updateQueueState(downloadId, "FAILED")
                    notificationHelper.notifyFailed(downloadId, entity.title, invalidErr.message, settings.notificationsEnabled)
                    dispatchNextQueuedIfCapacity()
                    return@withContext DownloadExecutionOutcome.PERMANENT_FAILURE
                }

                if (totalBytes > 0L && partialFile.length() < totalBytes) {
                    val interruptedErr = DownloadError.DownloadInterrupted(
                        "Received ${partialFile.length()} of $totalBytes bytes."
                    )
                    downloadRepository.updateProgress(
                        id = downloadId,
                        downloadedBytes = partialFile.length(),
                        totalBytes = totalBytes,
                        progress = computeProgress(partialFile.length(), totalBytes),
                        speedBytesPerSec = 0L,
                        status = DownloadStatus.FAILED,
                    )
                    downloadRepository.updateStatus(downloadId, DownloadStatus.FAILED, interruptedErr.message)
                    downloadRepository.updateQueueState(downloadId, "FAILED")
                    notificationHelper.notifyFailed(downloadId, entity.title, interruptedErr.message, settings.notificationsEnabled)
                    dispatchNextQueuedIfCapacity()
                    return@withContext if (settings.autoRetry) DownloadExecutionOutcome.RETRYABLE_FAILURE else DownloadExecutionOutcome.PERMANENT_FAILURE
                }

                val finalFile = storageHelper.createUniqueCompletedFile(entity.fileName)
                moveOrCopyFile(partialFile, finalFile)

                val finalSize = finalFile.length()
                val durationMs = storageHelper.extractVideoDurationMillis(finalFile)
                val mediaStoreUri = storageHelper.exportToMediaStoreIfPossible(
                    sourceFile = finalFile,
                    displayName = finalFile.name,
                    mimeType = entity.mimeType,
                )
                val playableUri = mediaStoreUri?.toString()
                    ?: storageHelper.getShareableUriForFile(finalFile).toString()

                val completedAt = System.currentTimeMillis()
                val completedEntity = entity.copy(
                    fileName = finalFile.name,
                    fileSizeBytes = finalSize,
                    downloadedBytes = finalSize,
                    downloadProgress = 1f,
                    speedBytesPerSec = 0L,
                    status = DownloadStatus.COMPLETED,
                    errorMessage = null,
                    supportsRange = effectiveSupportsRange,
                    localFileUri = playableUri,
                    localFilePath = finalFile.absolutePath,
                    updatedAt = completedAt,
                )
                downloadRepository.upsertDownload(completedEntity)
                downloadRepository.removeQueueItem(downloadId)

                videoLibraryRepository.upsertVideo(
                    VideoEntity(
                        id = UUID.randomUUID().toString(),
                        downloadId = downloadId,
                        title = entity.title,
                        fileName = finalFile.name,
                        resolution = entity.resolution,
                        format = entity.format,
                        fileSizeBytes = finalSize,
                        durationMillis = durationMs,
                        localFileUri = playableUri,
                        localFilePath = finalFile.absolutePath,
                        thumbnailUrl = entity.thumbnailUrl,
                        sourceName = entity.sourceName,
                        completedAt = completedAt,
                    )
                )

                activeSignals.remove(downloadId)
                notificationHelper.notifyCompleted(downloadId, entity.title, settings.notificationsEnabled)
                dispatchNextQueuedIfCapacity()
                DownloadExecutionOutcome.COMPLETED
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (se: SecurityException) {
            val reason = se.message ?: DownloadError.DownloadNotPermitted().message
            downloadRepository.updateStatus(downloadId, DownloadStatus.FAILED, reason)
            downloadRepository.updateQueueState(downloadId, "FAILED")
            notificationHelper.notifyFailed(downloadId, entity.title, reason, settings.notificationsEnabled)
            dispatchNextQueuedIfCapacity()
            DownloadExecutionOutcome.PERMANENT_FAILURE
        } catch (io: IOException) {
            if (activeSignals[downloadId] == ControlSignal.PAUSE) {
                downloadRepository.updateQueueState(downloadId, "PAUSED")
                dispatchNextQueuedIfCapacity()
                return@withContext DownloadExecutionOutcome.PAUSED
            }
            if (activeSignals[downloadId] == ControlSignal.CANCEL) {
                partialFile.delete()
                downloadRepository.removeQueueItem(downloadId)
                dispatchNextQueuedIfCapacity()
                return@withContext DownloadExecutionOutcome.CANCELLED
            }
            val reason = io.message ?: DownloadError.DownloadInterrupted().message
            downloadRepository.updateStatus(downloadId, DownloadStatus.FAILED, reason)
            downloadRepository.updateQueueState(downloadId, "FAILED")
            notificationHelper.notifyFailed(downloadId, entity.title, reason, settings.notificationsEnabled)
            dispatchNextQueuedIfCapacity()
            if (settings.autoRetry) DownloadExecutionOutcome.RETRYABLE_FAILURE else DownloadExecutionOutcome.PERMANENT_FAILURE
        } catch (e: Exception) {
            val reason = e.message ?: "Unexpected download error."
            downloadRepository.updateStatus(downloadId, DownloadStatus.FAILED, reason)
            downloadRepository.updateQueueState(downloadId, "FAILED")
            notificationHelper.notifyFailed(downloadId, entity.title, reason, settings.notificationsEnabled)
            dispatchNextQueuedIfCapacity()
            DownloadExecutionOutcome.PERMANENT_FAILURE
        }
    }

    private fun createForegroundInfo(
        downloadId: String,
        title: String,
        progressPercent: Int,
        speedText: String,
        indeterminate: Boolean,
    ): ForegroundInfo {
        val notification = notificationHelper.buildProgressNotification(
            downloadId = downloadId,
            title = title,
            progressPercent = progressPercent,
            speedText = speedText,
            indeterminate = indeterminate,
        )
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                downloadId.hashCode(),
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(downloadId.hashCode(), notification)
        }
    }

    private fun computeProgress(downloaded: Long, total: Long): Float {
        if (total <= 0L) return 0f
        return (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    private fun moveOrCopyFile(source: File, destination: File) {
        if (source.renameTo(destination)) return
        source.inputStream().use { input ->
            destination.outputStream().use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
            }
        }
        source.delete()
    }

    private fun isNetworkSatisfied(wifiOnly: Boolean): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        if (!hasInternet) return false
        return if (wifiOnly) {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } else {
            true
        }
    }
}
