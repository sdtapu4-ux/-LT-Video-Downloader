package com.lt.videodownloader.source

import com.lt.videodownloader.domain.model.SourceSupportStatus
import com.lt.videodownloader.domain.model.VideoInformation
import com.lt.videodownloader.domain.model.VideoQuality
import java.net.URI

class UnsupportedSourceAdapter : VideoSourceAdapter {

    override fun getSourceName(): String = "Restricted / Unsupported Source"

    override suspend fun canHandle(url: String): Boolean = true

    override suspend fun validateSource(url: String): SourceValidationResult {
        return if (isYouTubeUrl(url)) {
            SourceValidationResult(
                isSupported = true,
                isAuthorized = false,
                reason = "YouTube URL recognized. Direct stream downloading is unavailable under YouTube platform policies.",
            )
        } else {
            SourceValidationResult(
                isSupported = false,
                isAuthorized = false,
                reason = "This source does not provide an authorized direct video download.",
            )
        }
    }

    override suspend fun getVideoInformation(url: String): VideoInformation {
        if (isYouTubeUrl(url)) {
            val videoId = extractYouTubeId(url)
            val displayTitle = if (videoId != null) "YouTube Video ($videoId)" else "YouTube Shared Link"
            return VideoInformation(
                sourceUrl = url,
                normalizedUrl = url,
                title = displayTitle,
                sourceName = "YouTube",
                adapterType = "UnsupportedSourceAdapter (YouTube Policy Guard)",
                thumbnailUrl = videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" },
                supportStatus = SourceSupportStatus.RESTRICTED_YOUTUBE,
                statusMessage = "YouTube link recognized. Direct stream downloading is unavailable because LT Video Downloader respects YouTube Terms of Service, DRM protections, and official platform controls.",
                qualities = emptyList(),
                isDownloadable = false,
            )
        }

        val host = runCatching { URI(url).host?.removePrefix("www.") ?: "Unknown Source" }.getOrDefault("Unknown Source")
        return VideoInformation(
            sourceUrl = url,
            normalizedUrl = url,
            title = "Unsupported Media Link",
            sourceName = host,
            adapterType = "UnsupportedSourceAdapter",
            supportStatus = SourceSupportStatus.UNSUPPORTED,
            statusMessage = "No authorized downloadable MP4 or WEBM media file was detected at this link. Protected streams and private pages are not downloaded.",
            qualities = emptyList(),
            isDownloadable = false,
        )
    }

    override suspend fun getAvailableQualities(url: String): List<VideoQuality> = emptyList()

    override suspend fun getAuthorizedDownloadUrl(url: String, quality: VideoQuality): String? = null

    companion object {
        private val youtubeHosts = setOf(
            "youtube.com",
            "www.youtube.com",
            "m.youtube.com",
            "music.youtube.com",
            "youtu.be",
            "www.youtu.be",
            "youtube-nocookie.com",
            "www.youtube-nocookie.com",
        )

        fun isYouTubeUrl(url: String): Boolean {
            val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: return false
            return host in youtubeHosts || host.endsWith(".youtube.com")
        }

        fun extractYouTubeId(url: String): String? {
            return try {
                val uri = URI(url)
                val host = uri.host?.lowercase() ?: return null
                if (host.contains("youtu.be")) {
                    uri.path?.trim('/')?.substringBefore('/')?.takeIf { it.isNotBlank() }
                } else {
                    val query = uri.query.orEmpty()
                    val vParam = query.split('&')
                        .firstOrNull { it.startsWith("v=") }
                        ?.substringAfter("v=")
                        ?.takeIf { it.isNotBlank() }
                    if (vParam != null) return vParam

                    val pathSegments = uri.path?.trim('/')?.split('/').orEmpty()
                    if (pathSegments.size >= 2 && (pathSegments[0] == "shorts" || pathSegments[0] == "embed" || pathSegments[0] == "live")) {
                        pathSegments[1].takeIf { it.isNotBlank() }
                    } else null
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
