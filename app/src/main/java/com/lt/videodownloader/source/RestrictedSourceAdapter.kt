package com.lt.videodownloader.source

import com.lt.videodownloader.core.SafeHttpExecutor
import com.lt.videodownloader.domain.model.SourceSupportStatus
import com.lt.videodownloader.domain.model.VideoInformation
import com.lt.videodownloader.domain.model.VideoQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI
import java.net.URLEncoder

@Serializable
private data class YouTubeOEmbedResponse(
    val title: String = "",
    val author_name: String = "",
    val thumbnail_url: String? = null,
)

class RestrictedSourceAdapter(
    private val httpExecutor: SafeHttpExecutor? = null,
    private val youtubeOEmbedEndpoint: String = "https://www.youtube.com/oembed",
) : VideoSourceAdapter {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    override fun getSourceName(): String = "Restricted / Unsupported Source"

    override suspend fun canHandle(url: String): Boolean = true

    override suspend fun validateSource(url: String): SourceValidationResult {
        return when {
            isYouTubeUrl(url) -> SourceValidationResult(
                isSupported = true,
                isAuthorized = false,
                reason = "YouTube URL recognized. External downloading is not available for this source.",
            )
            isRestrictedStreamingHost(url) -> SourceValidationResult(
                isSupported = false,
                isAuthorized = false,
                reason = "External downloading is not available for DRM or protected streaming platforms.",
            )
            else -> SourceValidationResult(
                isSupported = false,
                isAuthorized = false,
                reason = "This source is not supported yet.",
            )
        }
    }

    override suspend fun getVideoInformation(url: String): VideoInformation = withContext(Dispatchers.IO) {
        if (isYouTubeUrl(url)) {
            val videoId = extractYouTubeId(url)
            val canonicalUrl = videoId?.let { "https://www.youtube.com/watch?v=$it" } ?: url
            val oEmbed = fetchPermittedYouTubeOEmbed(canonicalUrl)

            val fallbackTitle = if (videoId != null) "YouTube Video ($videoId)" else "YouTube Shared Link"
            val title = oEmbed?.title?.takeIf { it.isNotBlank() } ?: fallbackTitle
            val sourceLabel = if (!oEmbed?.author_name.isNullOrBlank()) {
                "YouTube • ${oEmbed?.author_name}"
            } else {
                "YouTube"
            }
            val thumb = oEmbed?.thumbnail_url?.takeIf { it.isNotBlank() }
                ?: videoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }

            return@withContext VideoInformation(
                sourceUrl = url,
                normalizedUrl = canonicalUrl,
                title = title,
                sourceName = sourceLabel,
                adapterType = "RestrictedSourceAdapter (YouTube Policy Guard)",
                thumbnailUrl = thumb,
                supportStatus = SourceSupportStatus.RESTRICTED_YOUTUBE,
                statusMessage = "External downloading is not available for YouTube links. " +
                    "LT Video Downloader displays permitted public information and lets you open the video in the official YouTube app.",
                qualities = emptyList(),
                isDownloadable = false,
            )
        }

        val host = runCatching { URI(url).host?.removePrefix("www.") ?: "Unknown Source" }.getOrDefault("Unknown Source")
        val isRestrictedHost = isRestrictedStreamingHost(url)
        VideoInformation(
            sourceUrl = url,
            normalizedUrl = url,
            title = if (isRestrictedHost) "Protected Streaming Source" else "Unsupported Media Link",
            sourceName = host,
            adapterType = "RestrictedSourceAdapter",
            supportStatus = SourceSupportStatus.UNSUPPORTED,
            statusMessage = if (isRestrictedHost) {
                "External downloading is not available for this protected streaming service."
            } else {
                "This source is not supported yet. No authorized MP4, WEBM, or MOV download stream was found."
            },
            qualities = emptyList(),
            isDownloadable = false,
        )
    }

    override suspend fun getAvailableQualities(url: String): List<VideoQuality> = emptyList()

    override suspend fun getAuthorizedDownloadUrl(url: String, quality: VideoQuality): String? = null

    private fun fetchPermittedYouTubeOEmbed(canonicalUrl: String): YouTubeOEmbedResponse? {
        val executor = httpExecutor ?: return null
        return try {
            val encoded = URLEncoder.encode(canonicalUrl, "UTF-8")
            val queryUrl = "$youtubeOEmbedEndpoint?url=$encoded&format=json"
            val (_, response) = executor.executeWithSafeRedirects(queryUrl, method = "GET")
            response.use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string()?.take(32_000).orEmpty()
                if (body.isBlank()) return null
                json.decodeFromString<YouTubeOEmbedResponse>(body)
            }
        } catch (_: Exception) {
            null
        }
    }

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

        private val restrictedStreamingHosts = setOf(
            "netflix.com",
            "primevideo.com",
            "amazon.com",
            "disneyplus.com",
            "hulu.com",
            "max.com",
            "hbomax.com",
            "appletv.apple.com",
            "tv.apple.com",
            "peacocktv.com",
            "paramountplus.com",
            "hotstar.com",
            "jiocinema.com",
            "sonyliv.com",
            "zee5.com",
        )

        fun isYouTubeUrl(url: String): Boolean {
            val host = runCatching { URI(url).host?.lowercase() }.getOrNull() ?: return false
            return host in youtubeHosts || host.endsWith(".youtube.com")
        }

        fun isRestrictedStreamingHost(url: String): Boolean {
            val host = runCatching { URI(url).host?.lowercase()?.removePrefix("www.") }.getOrNull()
                ?: return false
            return restrictedStreamingHosts.any { host == it || host.endsWith(".$it") }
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
                        ?.substringBefore('&')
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
