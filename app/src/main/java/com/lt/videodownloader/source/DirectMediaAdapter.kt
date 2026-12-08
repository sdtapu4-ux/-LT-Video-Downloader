package com.lt.videodownloader.source

import com.lt.videodownloader.core.FormatUtils
import com.lt.videodownloader.core.NetworkSecurityValidator
import com.lt.videodownloader.core.SafeHttpExecutor
import com.lt.videodownloader.domain.model.SourceSupportStatus
import com.lt.videodownloader.domain.model.VideoInformation
import com.lt.videodownloader.domain.model.VideoQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI

class DirectMediaAdapter(
    private val httpExecutor: SafeHttpExecutor,
) : VideoSourceAdapter {

    private data class ProbedMedia(
        val finalUrl: String,
        val contentType: String,
        val contentLength: Long?,
        val supportsRange: Boolean,
        val fileName: String,
    )

    private data class CachedProbe(
        val value: ProbedMedia,
        val timestampMillis: Long,
    )

    private val probeCache = java.util.concurrent.ConcurrentHashMap<String, CachedProbe>()

    override fun getSourceName(): String = "Direct Media Host"

    override suspend fun canHandle(url: String): Boolean = withContext(Dispatchers.IO) {
        val path = runCatching { URI(url).path?.lowercase() ?: "" }.getOrDefault("")
        if (path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".m4v") || path.endsWith(".mov")) {
            return@withContext true
        }
        if (path.endsWith(".json") || path.contains("/api/") || path.endsWith(".m3u8") || path.endsWith(".mpd")) {
            return@withContext false
        }
        val probed = probeUrl(url) ?: return@withContext false
        isSupportedVideoMime(probed.contentType)
    }

    override suspend fun validateSource(url: String): SourceValidationResult = withContext(Dispatchers.IO) {
        val probed = probeUrl(url)
            ?: return@withContext SourceValidationResult(
                isSupported = false,
                isAuthorized = false,
                reason = "Unable to verify direct media headers from host.",
            )
        if (!isSupportedVideoMime(probed.contentType) && !hasVideoExtension(probed.finalUrl)) {
            return@withContext SourceValidationResult(
                isSupported = false,
                isAuthorized = false,
                reason = "URL does not serve a supported MP4 or WEBM video stream (${probed.contentType}).",
            )
        }
        SourceValidationResult(
            isSupported = true,
            isAuthorized = true,
            reason = "Direct downloadable media verified.",
        )
    }

    override suspend fun getVideoInformation(url: String): VideoInformation = withContext(Dispatchers.IO) {
        val probed = probeUrl(url)
        if (probed == null) {
            return@withContext VideoInformation(
                sourceUrl = url,
                normalizedUrl = url,
                title = inferTitleFromUrl(url),
                sourceName = extractHostName(url),
                adapterType = "DirectMediaAdapter",
                supportStatus = SourceSupportStatus.NETWORK_ERROR,
                statusMessage = "Could not reach media host to inspect stream metadata.",
                qualities = emptyList(),
                isDownloadable = false,
            )
        }

        if (!isSupportedVideoMime(probed.contentType) && !hasVideoExtension(probed.finalUrl)) {
            return@withContext VideoInformation(
                sourceUrl = url,
                normalizedUrl = probed.finalUrl,
                title = inferTitleFromUrl(probed.finalUrl),
                sourceName = extractHostName(probed.finalUrl),
                adapterType = "DirectMediaAdapter",
                supportStatus = SourceSupportStatus.UNSUPPORTED,
                statusMessage = "Endpoint returned '${probed.contentType}' instead of a downloadable video format.",
                qualities = emptyList(),
                isDownloadable = false,
            )
        }

        val format = resolveFormat(probed.contentType, probed.finalUrl)
        val mime = resolveMime(probed.contentType, format)
        val qualityLabel = inferQualityLabel(probed.finalUrl)
        val quality = VideoQuality(
            id = "direct_${qualityLabel.lowercase().replace(" ", "_")}",
            label = qualityLabel,
            resolution = inferResolution(qualityLabel),
            format = format,
            mimeType = mime,
            fileSizeBytes = probed.contentLength,
            estimatedTimeSeconds = FormatUtils.estimateDownloadSeconds(probed.contentLength),
            downloadUrl = probed.finalUrl,
            supportsRange = probed.supportsRange,
        )

        VideoInformation(
            sourceUrl = url,
            normalizedUrl = probed.finalUrl,
            title = probed.fileName.substringBeforeLast('.').replace('_', ' ').ifBlank { "Shared Video" },
            sourceName = extractHostName(probed.finalUrl),
            adapterType = "DirectMediaAdapter",
            thumbnailUrl = null,
            durationSeconds = null,
            fileSizeBytes = probed.contentLength,
            format = format,
            supportStatus = SourceSupportStatus.AUTHORIZED,
            statusMessage = "Authorized direct $format file ready for download.",
            qualities = listOf(quality),
            isDownloadable = true,
        )
    }

    override suspend fun getAvailableQualities(url: String): List<VideoQuality> {
        return getVideoInformation(url).qualities
    }

    override suspend fun getAuthorizedDownloadUrl(url: String, quality: VideoQuality): String {
        return quality.downloadUrl
    }

    private fun probeUrl(url: String): ProbedMedia? {
        val cached = probeCache[url]
        val now = System.currentTimeMillis()
        if (cached != null && (now - cached.timestampMillis) < 10_000L) {
            return cached.value
        }

        try {
            val (finalUrl, headResponse) = httpExecutor.executeWithSafeRedirects(url, method = "HEAD")
            headResponse.use { resp ->
                if (resp.isSuccessful) {
                    val ct = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase() ?: ""
                    val len = resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                    val ranges = resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                    val disposition = resp.header("Content-Disposition")
                    val name = extractFileName(disposition, finalUrl, resolveFormat(ct, finalUrl))
                    if (isSupportedVideoMime(ct) || hasVideoExtension(finalUrl)) {
                        val probed = ProbedMedia(finalUrl, ct, len, ranges, name)
                        probeCache[url] = CachedProbe(probed, now)
                        return probed
                    }
                }
            }
        } catch (_: SecurityException) {
            return null
        } catch (_: Exception) {
            // Some servers reject HEAD (405/403); fall back to Range GET 0-0
        }

        return try {
            val (finalUrl, getResponse) = httpExecutor.executeWithSafeRedirects(
                url,
                method = "GET",
                extraHeaders = mapOf("Range" to "bytes=0-0"),
            )
            getResponse.use { resp ->
                if (!resp.isSuccessful && resp.code != 206) return null
                val ct = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase() ?: ""
                val contentRangeTotal = resp.header("Content-Range")
                    ?.substringAfter('/', "")
                    ?.toLongOrNull()
                val len = contentRangeTotal ?: resp.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0L }
                val ranges = resp.code == 206 || resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                val disposition = resp.header("Content-Disposition")
                val name = extractFileName(disposition, finalUrl, resolveFormat(ct, finalUrl))
                val probed = ProbedMedia(finalUrl, ct, len, ranges, name)
                probeCache[url] = CachedProbe(probed, now)
                probed
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun isSupportedVideoMime(mime: String): Boolean {
        return mime == "video/mp4" ||
            mime == "video/webm" ||
            mime == "video/quicktime" ||
            mime == "video/x-m4v"
    }

    private fun hasVideoExtension(url: String): Boolean {
        val path = runCatching { URI(url).path?.lowercase() ?: "" }.getOrDefault("")
        return path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".m4v") || path.endsWith(".mov")
    }

    private fun resolveFormat(mime: String, url: String): String {
        val path = runCatching { URI(url).path?.lowercase() ?: "" }.getOrDefault("")
        return when {
            mime.contains("webm") || path.endsWith(".webm") -> "WEBM"
            mime.contains("quicktime") || path.endsWith(".mov") -> "MOV"
            else -> "MP4"
        }
    }

    private fun resolveMime(mime: String, format: String): String {
        if (mime.startsWith("video/")) return mime
        return when (format) {
            "WEBM" -> "video/webm"
            "MOV" -> "video/quicktime"
            else -> "video/mp4"
        }
    }

    private fun extractFileName(contentDisposition: String?, url: String, format: String): String {
        val raw = contentDisposition
            ?.let { Regex("""filename="?([^";]+)"?""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.getOrNull(1) }
            ?: runCatching { URI(url).path?.substringAfterLast('/') }.getOrNull()
            ?: "shared_video"
        return NetworkSecurityValidator.sanitizeFilename(raw, format.lowercase())
    }

    private fun inferTitleFromUrl(url: String): String {
        val raw = runCatching { URI(url).path?.substringAfterLast('/') }.getOrNull().orEmpty()
        return raw.substringBeforeLast('.').replace('_', ' ').replace('-', ' ').ifBlank { "Shared Media" }
    }

    private fun inferQualityLabel(url: String): String {
        val lower = url.lowercase()
        return when {
            "1080" in lower -> "1080p Full HD"
            "720" in lower -> "720p HD"
            "480" in lower -> "480p"
            "360" in lower -> "360p"
            "240" in lower -> "240p"
            "144" in lower -> "144p"
            else -> "Original Quality"
        }
    }

    private fun inferResolution(label: String): String = when {
        "1080" in label -> "1920x1080"
        "720" in label -> "1280x720"
        "480" in label -> "854x480"
        "360" in label -> "640x360"
        "240" in label -> "426x240"
        "144" in label -> "256x144"
        else -> "Original"
    }

    private fun extractHostName(url: String): String {
        return runCatching { URI(url).host?.removePrefix("www.") ?: "Direct Host" }.getOrDefault("Direct Host")
    }
}
