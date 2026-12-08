package com.lt.videodownloader.source

import com.lt.videodownloader.core.FormatUtils
import com.lt.videodownloader.core.NetworkSecurityValidator
import com.lt.videodownloader.core.SafeHttpExecutor
import com.lt.videodownloader.core.UrlValidationResult
import com.lt.videodownloader.domain.model.SourceSupportStatus
import com.lt.videodownloader.domain.model.VideoInformation
import com.lt.videodownloader.domain.model.VideoQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.URI

@Serializable
data class OfficialApiVideoStream(
    val id: String = "",
    val label: String = "",
    val resolution: String = "",
    val format: String = "MP4",
    val mimeType: String = "video/mp4",
    val url: String = "",
    val sizeBytes: Long? = null,
    val supportsRange: Boolean = true,
)

@Serializable
data class OfficialApiVideoPayload(
    val title: String = "Authorized Media",
    val sourceName: String = "Official Media API",
    val thumbnailUrl: String? = null,
    val durationSeconds: Long? = null,
    val downloadable: Boolean = true,
    val qualities: List<OfficialApiVideoStream> = emptyList(),
)

class OfficialApiAdapter(
    private val httpExecutor: SafeHttpExecutor,
    private val securityValidator: NetworkSecurityValidator,
) : VideoSourceAdapter {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    override fun getSourceName(): String = "Official Media API"

    override suspend fun canHandle(url: String): Boolean = withContext(Dispatchers.IO) {
        val path = runCatching { URI(url).path?.lowercase() ?: "" }.getOrDefault("")
        if (path.endsWith(".json") || path.contains("/api/")) {
            return@withContext true
        }
        try {
            val (_, resp) = httpExecutor.executeWithSafeRedirects(url, method = "HEAD")
            resp.use {
                val ct = it.header("Content-Type")?.lowercase() ?: ""
                ct.contains("application/json")
            }
        } catch (_: Exception) {
            false
        }
    }

    override suspend fun validateSource(url: String): SourceValidationResult = withContext(Dispatchers.IO) {
        val info = getVideoInformation(url)
        SourceValidationResult(
            isSupported = info.supportStatus == SourceSupportStatus.AUTHORIZED,
            isAuthorized = info.isDownloadable,
            reason = info.statusMessage,
        )
    }

    override suspend fun getVideoInformation(url: String): VideoInformation = withContext(Dispatchers.IO) {
        try {
            val (finalUrl, response) = httpExecutor.executeWithSafeRedirects(url, method = "GET")
            response.use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext VideoInformation(
                        sourceUrl = url,
                        normalizedUrl = finalUrl,
                        title = "API Request Failed (${resp.code})",
                        sourceName = extractHost(finalUrl),
                        adapterType = "OfficialApiAdapter",
                        supportStatus = SourceSupportStatus.NETWORK_ERROR,
                        statusMessage = "Authorized API returned HTTP ${resp.code}.",
                        isDownloadable = false,
                    )
                }

                val bodyString = resp.body?.string().orEmpty()
                if (bodyString.isBlank() || bodyString.length > 512_000) {
                    return@withContext VideoInformation(
                        sourceUrl = url,
                        normalizedUrl = finalUrl,
                        title = "Unsupported API Payload",
                        sourceName = extractHost(finalUrl),
                        adapterType = "OfficialApiAdapter",
                        supportStatus = SourceSupportStatus.UNSUPPORTED,
                        statusMessage = "Empty or oversized API metadata response.",
                        isDownloadable = false,
                    )
                }

                val payload = json.decodeFromString<OfficialApiVideoPayload>(bodyString)
                if (!payload.downloadable) {
                    return@withContext VideoInformation(
                        sourceUrl = url,
                        normalizedUrl = finalUrl,
                        title = payload.title,
                        sourceName = payload.sourceName,
                        adapterType = "OfficialApiAdapter",
                        thumbnailUrl = payload.thumbnailUrl,
                        durationSeconds = payload.durationSeconds,
                        supportStatus = SourceSupportStatus.UNSUPPORTED,
                        statusMessage = "The official source API marks this video as streaming-only (download not permitted).",
                        isDownloadable = false,
                    )
                }

                val validQualities = payload.qualities.mapNotNull { stream ->
                    val resolved = resolveUrl(finalUrl, stream.url)
                    val validation = securityValidator.validateAndNormalize(resolved, resolveDns = true)
                    if (validation !is UrlValidationResult.Valid) return@mapNotNull null

                    val label = stream.label.ifBlank { stream.resolution.ifBlank { "Original Quality" } }
                    VideoQuality(
                        id = stream.id.ifBlank { label.lowercase().replace(" ", "_") },
                        label = label,
                        resolution = stream.resolution.ifBlank { label },
                        format = stream.format.uppercase(),
                        mimeType = stream.mimeType.ifBlank { "video/mp4" },
                        fileSizeBytes = stream.sizeBytes,
                        estimatedTimeSeconds = FormatUtils.estimateDownloadSeconds(stream.sizeBytes),
                        downloadUrl = validation.normalizedUrl,
                        supportsRange = stream.supportsRange,
                    )
                }

                if (validQualities.isEmpty()) {
                    return@withContext VideoInformation(
                        sourceUrl = url,
                        normalizedUrl = finalUrl,
                        title = payload.title,
                        sourceName = payload.sourceName,
                        adapterType = "OfficialApiAdapter",
                        supportStatus = SourceSupportStatus.UNSUPPORTED,
                        statusMessage = "No authorized downloadable video streams were listed by this API.",
                        isDownloadable = false,
                    )
                }

                VideoInformation(
                    sourceUrl = url,
                    normalizedUrl = finalUrl,
                    title = payload.title,
                    sourceName = payload.sourceName.ifBlank { extractHost(finalUrl) },
                    adapterType = "OfficialApiAdapter",
                    thumbnailUrl = payload.thumbnailUrl,
                    durationSeconds = payload.durationSeconds,
                    fileSizeBytes = validQualities.first().fileSizeBytes,
                    format = validQualities.first().format,
                    supportStatus = SourceSupportStatus.AUTHORIZED,
                    statusMessage = "${validQualities.size} authorized quality options returned by source API.",
                    qualities = validQualities,
                    isDownloadable = true,
                )
            }
        } catch (se: SecurityException) {
            VideoInformation(
                sourceUrl = url,
                normalizedUrl = url,
                title = "Blocked Source",
                sourceName = extractHost(url),
                adapterType = "OfficialApiAdapter",
                supportStatus = SourceSupportStatus.PRIVATE_NETWORK_BLOCKED,
                statusMessage = se.message ?: "Blocked unsafe address.",
                isDownloadable = false,
            )
        } catch (e: Exception) {
            VideoInformation(
                sourceUrl = url,
                normalizedUrl = url,
                title = "Unsupported Source",
                sourceName = extractHost(url),
                adapterType = "OfficialApiAdapter",
                supportStatus = SourceSupportStatus.UNSUPPORTED,
                statusMessage = "Could not parse authorized media metadata from this endpoint.",
                isDownloadable = false,
            )
        }
    }

    override suspend fun getAvailableQualities(url: String): List<VideoQuality> {
        return getVideoInformation(url).qualities
    }

    override suspend fun getAuthorizedDownloadUrl(url: String, quality: VideoQuality): String {
        return quality.downloadUrl
    }

    private fun resolveUrl(baseUrl: String, candidate: String): String {
        return try {
            URI(baseUrl).resolve(candidate).toString()
        } catch (_: Exception) {
            candidate
        }
    }

    private fun extractHost(url: String): String {
        return runCatching { URI(url).host?.removePrefix("www.") ?: "API Source" }.getOrDefault("API Source")
    }
}
