package com.lt.videodownloader.data.repository

import com.lt.videodownloader.data.local.DownloadDao
import com.lt.videodownloader.data.local.DownloadEntity
import com.lt.videodownloader.data.local.DownloadQueueEntity
import com.lt.videodownloader.data.local.SettingsEntity
import com.lt.videodownloader.data.local.SettingsDataStore
import com.lt.videodownloader.data.local.VideoEntity
import com.lt.videodownloader.domain.model.AppSettings
import com.lt.videodownloader.domain.model.DownloadStatus
import kotlinx.coroutines.flow.Flow

class SettingsRepository(
    private val dataStore: SettingsDataStore,
    private val downloadDao: DownloadDao,
) {
    val settings: Flow<AppSettings> = dataStore.settingsFlow

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        var latest = AppSettings()
        dataStore.updateSettings { current ->
            latest = transform(current)
            latest
        }
        downloadDao.upsertSettings(
            SettingsEntity(
                id = 1,
                themeMode = latest.themeMode.name,
                language = latest.language.name,
                downloadFolderUri = latest.downloadFolderUri,
                wifiOnly = latest.wifiOnly,
                simultaneousDownloads = latest.simultaneousDownloads,
                notificationsEnabled = latest.notificationsEnabled,
                autoRetry = latest.autoRetry,
                enable3DEffects = latest.enable3DEffects,
                animationQuality = latest.animationQuality.name,
                enableLightingEffects = latest.enableLightingEffects,
                reducedMotion = latest.reducedMotion,
                batterySaverMode = latest.batterySaverMode,
                lowEndDeviceMode = latest.lowEndDeviceMode,
            )
        )
    }
}

class VideoLibraryRepository(
    private val downloadDao: DownloadDao,
) {
    val allVideos: Flow<List<VideoEntity>> = downloadDao.observeAllVideos()

    fun recentVideos(limit: Int = 5): Flow<List<VideoEntity>> = downloadDao.observeRecentVideos(limit)

    suspend fun getVideoById(id: String): VideoEntity? = downloadDao.getVideoById(id)

    suspend fun upsertVideo(video: VideoEntity) = downloadDao.upsertVideo(video)

    suspend fun deleteVideo(id: String) = downloadDao.deleteVideoById(id)
}

class DownloadRepository(
    private val downloadDao: DownloadDao,
) {
    val allDownloads: Flow<List<DownloadEntity>> = downloadDao.observeAllDownloads()
    val activeDownloads: Flow<List<DownloadEntity>> = downloadDao.observeActiveDownloads()
    val pausedDownloads: Flow<List<DownloadEntity>> = downloadDao.observeDownloadsByStatus(DownloadStatus.PAUSED)
    val completedDownloads: Flow<List<DownloadEntity>> = downloadDao.observeDownloadsByStatus(DownloadStatus.COMPLETED)
    val failedDownloads: Flow<List<DownloadEntity>> = downloadDao.observeDownloadsByStatus(DownloadStatus.FAILED)
    val queueItems: Flow<List<DownloadQueueEntity>> = downloadDao.observeQueue()

    suspend fun getDownload(id: String): DownloadEntity? = downloadDao.getDownloadById(id)

    suspend fun upsertDownload(entity: DownloadEntity) = downloadDao.upsertDownload(entity)

    suspend fun updateProgress(
        id: String,
        downloadedBytes: Long,
        totalBytes: Long,
        progress: Float,
        speedBytesPerSec: Long,
        status: DownloadStatus,
    ) {
        downloadDao.updateProgress(id, downloadedBytes, totalBytes, progress, speedBytesPerSec, status)
    }

    suspend fun updateStatus(id: String, status: DownloadStatus, errorMessage: String? = null) {
        downloadDao.updateStatus(id, status, errorMessage)
    }

    suspend fun getActiveDownloadsList(): List<DownloadEntity> = downloadDao.getActiveDownloadsList()

    suspend fun getPausedDownloadsList(): List<DownloadEntity> = downloadDao.getPausedDownloads()

    suspend fun enqueueQueueItem(downloadId: String, priority: Int = 0, state: String = "PENDING") {
        downloadDao.upsertQueueItem(
            DownloadQueueEntity(
                downloadId = downloadId,
                priority = priority,
                queueState = state,
            )
        )
    }

    suspend fun updateQueueState(downloadId: String, state: String) {
        downloadDao.updateQueueState(downloadId, state)
    }

    suspend fun getPendingQueueItems(): List<DownloadQueueEntity> = downloadDao.getPendingQueue()

    suspend fun removeQueueItem(downloadId: String) = downloadDao.deleteQueueItem(downloadId)

    suspend fun deleteDownload(id: String) {
        downloadDao.deleteQueueItem(id)
        downloadDao.deleteDownloadById(id)
        downloadDao.deleteVideoByDownloadId(id)
    }
}
