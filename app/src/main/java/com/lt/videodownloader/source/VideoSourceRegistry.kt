package com.lt.videodownloader.source

import com.lt.videodownloader.domain.model.VideoInformation

class VideoSourceRegistry(
    private val directMediaAdapter: DirectMediaAdapter,
    private val officialApiAdapter: OfficialApiAdapter,
    private val authorizedWebsiteAdapter: AuthorizedWebsiteAdapter,
    private val unsupportedSourceAdapter: UnsupportedSourceAdapter,
) {
    private val orderedAdapters: List<VideoSourceAdapter> = listOf(
        directMediaAdapter,
        officialApiAdapter,
        authorizedWebsiteAdapter,
        unsupportedSourceAdapter,
    )

    suspend fun selectAdapter(url: String): VideoSourceAdapter {
        if (UnsupportedSourceAdapter.isYouTubeUrl(url)) {
            return unsupportedSourceAdapter
        }
        for (adapter in orderedAdapters) {
            if (adapter.canHandle(url)) {
                return adapter
            }
        }
        return unsupportedSourceAdapter
    }

    suspend fun analyzeSource(url: String): VideoInformation {
        val adapter = selectAdapter(url)
        val info = adapter.getVideoInformation(url)
        if (!info.isDownloadable && adapter !== unsupportedSourceAdapter && adapter !== authorizedWebsiteAdapter) {
            return info
        }
        return info
    }
}
