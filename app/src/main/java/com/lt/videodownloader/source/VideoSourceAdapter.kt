package com.lt.videodownloader.source

import com.lt.videodownloader.domain.model.VideoInformation
import com.lt.videodownloader.domain.model.VideoQuality

data class SourceValidationResult(
    val isSupported: Boolean,
    val isAuthorized: Boolean,
    val reason: String,
)

interface VideoSourceAdapter {
    fun getSourceName(): String
    suspend fun canHandle(url: String): Boolean
    suspend fun validateSource(url: String): SourceValidationResult
    suspend fun getVideoInformation(url: String): VideoInformation
    suspend fun getAvailableQualities(url: String): List<VideoQuality>
    suspend fun getAuthorizedDownloadUrl(url: String, quality: VideoQuality): String?
}
