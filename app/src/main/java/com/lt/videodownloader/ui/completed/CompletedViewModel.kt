package com.lt.videodownloader.ui.completed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lt.videodownloader.core.AppContainer
import com.lt.videodownloader.core.StorageHelper
import com.lt.videodownloader.data.local.VideoEntity
import com.lt.videodownloader.data.repository.DownloadRepository
import com.lt.videodownloader.data.repository.VideoLibraryRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class VideoSortOption(val label: String) {
    DATE_DESC("Date"),
    NAME_ASC("Name"),
    SIZE_DESC("Size"),
}

data class CompletedUiState(
    val videos: List<VideoEntity> = emptyList(),
    val sortOption: VideoSortOption = VideoSortOption.DATE_DESC,
    val searchQuery: String = "",
    val totalSizeBytes: Long = 0L,
)

class CompletedViewModel(
    private val videoLibraryRepository: VideoLibraryRepository,
    private val downloadRepository: DownloadRepository,
    private val storageHelper: StorageHelper,
) : ViewModel() {

    private val _sortOption = MutableStateFlow(VideoSortOption.DATE_DESC)
    private val _searchQuery = MutableStateFlow("")

    val uiState: StateFlow<CompletedUiState> = combine(
        videoLibraryRepository.allVideos,
        _sortOption,
        _searchQuery,
    ) { videos, sort, query ->
        val trimmed = query.trim().lowercase()
        val filtered = if (trimmed.isBlank()) {
            videos
        } else {
            videos.filter {
                it.title.lowercase().contains(trimmed) ||
                    it.fileName.lowercase().contains(trimmed) ||
                    it.sourceName.lowercase().contains(trimmed)
            }
        }
        val sorted = when (sort) {
            VideoSortOption.DATE_DESC -> filtered.sortedByDescending { it.completedAt }
            VideoSortOption.NAME_ASC -> filtered.sortedBy { it.fileName.lowercase() }
            VideoSortOption.SIZE_DESC -> filtered.sortedByDescending { it.fileSizeBytes }
        }
        CompletedUiState(
            videos = sorted,
            sortOption = sort,
            searchQuery = query,
            totalSizeBytes = filtered.sumOf { it.fileSizeBytes },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CompletedUiState(),
    )

    fun setSortOption(option: VideoSortOption) {
        _sortOption.value = option
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun deleteVideo(video: VideoEntity) {
        viewModelScope.launch {
            storageHelper.deleteLocalFile(video.localFileUri, video.localFilePath)
            videoLibraryRepository.deleteVideo(video.id)
            downloadRepository.deleteDownload(video.downloadId)
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CompletedViewModel(
                videoLibraryRepository = container.videoLibraryRepository,
                downloadRepository = container.downloadRepository,
                storageHelper = container.storageHelper,
            ) as T
        }
    }
}
