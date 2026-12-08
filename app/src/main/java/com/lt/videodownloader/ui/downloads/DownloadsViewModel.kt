package com.lt.videodownloader.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lt.videodownloader.core.AppContainer
import com.lt.videodownloader.data.local.DownloadEntity
import com.lt.videodownloader.data.repository.DownloadRepository
import com.lt.videodownloader.domain.model.DownloadStatus
import com.lt.videodownloader.downloader.DownloadEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class DownloadManagerTab(val label: String) {
    DOWNLOADING("Downloading"),
    PAUSED("Paused"),
    COMPLETED("Completed"),
    FAILED("Failed"),
}

data class DownloadsUiState(
    val selectedTab: DownloadManagerTab = DownloadManagerTab.DOWNLOADING,
    val downloading: List<DownloadEntity> = emptyList(),
    val paused: List<DownloadEntity> = emptyList(),
    val completed: List<DownloadEntity> = emptyList(),
    val failed: List<DownloadEntity> = emptyList(),
)

class DownloadsViewModel(
    downloadRepository: DownloadRepository,
    private val downloadEngine: DownloadEngine,
) : ViewModel() {

    private val _selectedTab = MutableStateFlow(DownloadManagerTab.DOWNLOADING)
    val selectedTab = _selectedTab.asStateFlow()

    val uiState: StateFlow<DownloadsUiState> = combine(
        _selectedTab,
        downloadRepository.allDownloads,
    ) { tab, all ->
        DownloadsUiState(
            selectedTab = tab,
            downloading = all.filter { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED },
            paused = all.filter { it.status == DownloadStatus.PAUSED },
            completed = all.filter { it.status == DownloadStatus.COMPLETED },
            failed = all.filter { it.status == DownloadStatus.FAILED },
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DownloadsUiState(),
    )

    fun selectTab(tab: DownloadManagerTab) {
        _selectedTab.value = tab
    }

    fun pause(id: String) {
        viewModelScope.launch { downloadEngine.pauseDownload(id) }
    }

    fun resume(id: String) {
        viewModelScope.launch { downloadEngine.resumeDownload(id) }
    }

    fun retry(id: String) {
        viewModelScope.launch { downloadEngine.retryDownload(id) }
    }

    fun cancel(id: String) {
        viewModelScope.launch { downloadEngine.cancelDownload(id) }
    }

    fun delete(entity: DownloadEntity) {
        viewModelScope.launch { downloadEngine.deleteDownload(entity) }
    }

    fun pauseAll() {
        viewModelScope.launch { downloadEngine.pauseAll() }
    }

    fun resumeAll() {
        viewModelScope.launch { downloadEngine.resumeAll() }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DownloadsViewModel(
                downloadRepository = container.downloadRepository,
                downloadEngine = container.downloadEngine,
            ) as T
        }
    }
}
