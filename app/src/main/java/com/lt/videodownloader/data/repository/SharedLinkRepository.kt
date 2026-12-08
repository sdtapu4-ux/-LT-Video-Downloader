package com.lt.videodownloader.data.repository

import com.lt.videodownloader.core.NetworkSecurityValidator
import com.lt.videodownloader.core.UrlValidationResult
import com.lt.videodownloader.data.local.DownloadDao
import com.lt.videodownloader.data.local.DownloadHistoryEntity
import com.lt.videodownloader.domain.model.SharedLinkState
import com.lt.videodownloader.domain.share.SharedLinkProcessor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class SharedLinkRepository(
    private val processor: SharedLinkProcessor,
    private val securityValidator: NetworkSecurityValidator,
    private val downloadDao: DownloadDao,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow<SharedLinkState>(SharedLinkState.Idle)
    val state = _state.asStateFlow()

    private var activeNormalizedUrl: String? = null

    val recentHistory: Flow<List<DownloadHistoryEntity>> = downloadDao.observeHistory()

    suspend fun analyzeSharedText(rawInput: String): SharedLinkState = mutex.withLock {
        val extracted = securityValidator.extractUrlFromText(rawInput) ?: rawInput.trim()
        val preCheck = securityValidator.validateAndNormalize(extracted, resolveDns = false)
        val displayUrl = (preCheck as? UrlValidationResult.Valid)?.normalizedUrl ?: extracted

        // Avoid duplicate re-analysis while identical URL is already displayed
        if (displayUrl == activeNormalizedUrl && _state.value is SharedLinkState.Ready) {
            return _state.value
        }

        activeNormalizedUrl = displayUrl
        _state.value = SharedLinkState.Analyzing(rawInput = rawInput, normalizedUrl = displayUrl)

        val result = processor.processSharedInput(rawInput)
        _state.value = result

        val title = when (result) {
            is SharedLinkState.Ready -> result.videoInfo.title
            is SharedLinkState.Restricted -> result.videoInfo.title
            is SharedLinkState.Error -> result.error.title
            else -> displayUrl
        }
        val sourceName = when (result) {
            is SharedLinkState.Ready -> result.videoInfo.sourceName
            is SharedLinkState.Restricted -> result.videoInfo.sourceName
            else -> "Shared Link"
        }
        val statusLabel = when (result) {
            is SharedLinkState.Ready -> "AUTHORIZED"
            is SharedLinkState.Restricted -> "RESTRICTED"
            is SharedLinkState.Error -> "ERROR"
            else -> "ANALYZED"
        }

        downloadDao.insertHistory(
            DownloadHistoryEntity(
                sourceUrl = rawInput.take(300),
                normalizedUrl = displayUrl,
                title = title,
                sourceName = sourceName,
                resolution = (result as? SharedLinkState.Ready)?.selectedQuality?.label ?: "-",
                status = statusLabel,
            )
        )
        return result
    }

    fun selectQuality(qualityId: String) {
        val current = _state.value
        if (current is SharedLinkState.Ready) {
            val found = current.videoInfo.qualities.firstOrNull { it.id == qualityId }
            if (found != null) {
                _state.value = current.copy(selectedQuality = found)
            }
        }
    }

    fun clearCurrentAnalysis() {
        activeNormalizedUrl = null
        _state.value = SharedLinkState.Idle
    }
}
