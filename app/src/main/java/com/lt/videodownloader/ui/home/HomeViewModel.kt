package com.lt.videodownloader.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lt.videodownloader.core.AppContainer
import com.lt.videodownloader.data.local.DownloadEntity
import com.lt.videodownloader.data.local.DownloadHistoryEntity
import com.lt.videodownloader.data.local.VideoEntity
import com.lt.videodownloader.data.repository.DownloadRepository
import com.lt.videodownloader.data.repository.SharedLinkRepository
import com.lt.videodownloader.data.repository.VideoLibraryRepository
import com.lt.videodownloader.domain.model.DownloadStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val activeDownloads: List<DownloadEntity> = emptyList(),
    val recentVideos: List<VideoEntity> = emptyList(),
    val recentHistory: List<DownloadHistoryEntity> = emptyList(),
    val activeCount: Int = 0,
    val pausedCount: Int = 0,
    val completedCount: Int = 0,
    val failedCount: Int = 0,
    val totalDownloadedBytes: Long = 0L,
)

class HomeViewModel(
    downloadRepository: DownloadRepository,
    videoLibraryRepository: VideoLibraryRepository,
    sharedLinkRepository: SharedLinkRepository,
) : ViewModel() {

    val uiState: StateFlow<HomeUiState> = combine(
        downloadRepository.allDownloads,
        videoLibraryRepository.allVideos,
        sharedLinkRepository.recentHistory,
    ) { allDownloads, allVideos, history ->
        val active = allDownloads.filter {
            it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
        }
        val pausedCount = allDownloads.count { it.status == DownloadStatus.PAUSED }
        val failedCount = allDownloads.count { it.status == DownloadStatus.FAILED }
        val totalBytes = allVideos.sumOf { it.fileSizeBytes }

        HomeUiState(
            activeDownloads = active.take(4),
            recentVideos = allVideos.take(4),
            recentHistory = history.take(5),
            activeCount = active.size,
            pausedCount = pausedCount,
            completedCount = allVideos.size,
            failedCount = failedCount,
            totalDownloadedBytes = totalBytes,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState(),
    )

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return HomeViewModel(
                downloadRepository = container.downloadRepository,
                videoLibraryRepository = container.videoLibraryRepository,
                sharedLinkRepository = container.sharedLinkRepository,
            ) as T
        }
    }
}
