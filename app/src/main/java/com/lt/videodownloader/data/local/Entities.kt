package com.lt.videodownloader.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.lt.videodownloader.domain.model.DownloadStatus

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val sourceUrl: String,
    val downloadUrl: String,
    val fileName: String,
    val title: String,
    val sourceName: String,
    val resolution: String,
    val qualityLabel: String,
    val format: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val downloadedBytes: Long,
    val downloadProgress: Float,
    val speedBytesPerSec: Long,
    val status: DownloadStatus,
    val errorMessage: String? = null,
    val supportsRange: Boolean = true,
    val thumbnailUrl: String? = null,
    val localFileUri: String? = null,
    val localFilePath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "download_history")
data class DownloadHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceUrl: String,
    val normalizedUrl: String,
    val title: String,
    val sourceName: String,
    val resolution: String,
    val status: String,
    val timestamp: Long = System.currentTimeMillis(),
)

@Entity(tableName = "videos")
data class VideoEntity(
    @PrimaryKey val id: String,
    val downloadId: String,
    val title: String,
    val fileName: String,
    val resolution: String,
    val format: String,
    val fileSizeBytes: Long,
    val durationMillis: Long = 0L,
    val localFileUri: String,
    val localFilePath: String? = null,
    val thumbnailUrl: String? = null,
    val sourceName: String,
    val completedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "download_queue")
data class DownloadQueueEntity(
    @PrimaryKey val downloadId: String,
    val priority: Int = 0,
    val queueState: String = "PENDING",
    val enqueuedAt: Long = System.currentTimeMillis(),
    val lastAttemptAt: Long = 0L,
)

@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey val id: Int = 1,
    val themeMode: String,
    val language: String,
    val downloadFolderUri: String,
    val wifiOnly: Boolean,
    val simultaneousDownloads: Int,
    val notificationsEnabled: Boolean,
    val autoRetry: Boolean,
    val enable3DEffects: Boolean,
    val animationQuality: String,
    val enableLightingEffects: Boolean,
    val reducedMotion: Boolean,
    val batterySaverMode: Boolean,
    val lowEndDeviceMode: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis(),
)
