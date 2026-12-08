package com.lt.videodownloader.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.lt.videodownloader.core.AppContainer
import com.lt.videodownloader.data.repository.SharedLinkRepository
import com.lt.videodownloader.domain.model.SharedLinkState
import com.lt.videodownloader.downloader.DownloadEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

class SharedLinkViewModel(
    private val sharedLinkRepository: SharedLinkRepository,
    private val downloadEngine: DownloadEngine,
) : ViewModel() {

    val state: StateFlow<SharedLinkState> = sharedLinkRepository.state

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val events = _events.asSharedFlow()

    fun processSharedPayload(rawInput: String) {
        viewModelScope.launch {
            sharedLinkRepository.analyzeSharedText(rawInput)
        }
    }

    fun restorePendingShareIfNeeded() {
        viewModelScope.launch {
            sharedLinkRepository.restorePendingSessionIfIdle()
        }
    }

    fun selectQuality(qualityId: String) {
        sharedLinkRepository.selectQuality(qualityId)
    }

    fun startSelectedDownload(onStarted: () -> Unit = {}) {
        val current = state.value
        if (current !is SharedLinkState.Ready) return
        val quality = current.selectedQuality ?: current.videoInfo.qualities.firstOrNull() ?: return

        viewModelScope.launch {
            val result = downloadEngine.startNewDownload(current.videoInfo, quality)
            result.onSuccess {
                _events.tryEmit("Download started: ${current.videoInfo.title} (${quality.label})")
                sharedLinkRepository.clearCurrentAnalysis()
                onStarted()
            }.onFailure { err ->
                _events.tryEmit(err.message ?: "Unable to start download.")
            }
        }
    }

    fun dismissAnalysis() {
        viewModelScope.launch {
            sharedLinkRepository.clearCurrentAnalysis()
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SharedLinkViewModel(
                sharedLinkRepository = container.sharedLinkRepository,
                downloadEngine = container.downloadEngine,
            ) as T
        }
    }
}
