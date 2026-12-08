package com.lt.videodownloader.source

import com.lt.videodownloader.domain.model.VideoInformation

class SourceDetectionManager(
    private val registry: SourceAdapterRegistry,
) {
    suspend fun detectCategory(url: String): SourceCategory {
        return registry.findAdapter(url).first
    }

    suspend fun selectAdapter(url: String): VideoSourceAdapter {
        return registry.findAdapter(url).second
    }

    suspend fun analyzeSource(url: String): VideoInformation {
        val adapter = selectAdapter(url)
        return adapter.getVideoInformation(url)
    }
}
