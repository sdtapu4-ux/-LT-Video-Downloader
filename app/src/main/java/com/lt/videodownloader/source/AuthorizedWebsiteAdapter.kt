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
import java.net.URI

class AuthorizedWebsiteAdapter(
    private val httpExecutor: SafeHttpExecutor,
    private val securityValidator: NetworkSecurityValidator,
    private val directMediaAdapter: DirectMediaAdapter,
) : VideoSourceAdapter {

    override fun getSourceName(): String = "Authorized Public Webpage"

    override suspend fun canHandle(url: String): Boolean = withContext(Dispatchers.IO) {
        if (RestrictedSourceAdapter.isYouTubeUrl(url) ||
            RestrictedSourceAdapter.isRestrictedStreamingHost(url)
        ) return@withContext false
        try {
            val (_, resp) = httpExecutor.executeWithSafeRedirects(url, method = "HEAD")
            resp.use {
                val ct = it.header("Content-Type")?.lowercase() ?: ""
                ct.contains("text/html") || ct.contains("application/xhtml")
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
            val (finalUrl, resp) = httpExecutor.executeWithSafeRedirects(url, method = "GET")
            resp.use { response ->
                if (!response.isSuccessful) {
                    return@withContext VideoInformation(
                        sourceUrl = url,
                        normalizedUrl = finalUrl,
                        title = "Page Unavailable (${response.code})",
                        sourceName = extractHost(finalUrl),
                        adapterType = "AuthorizedWebsiteAdapter",
                        supportStatus = SourceSupportStatus.NETWORK_ERROR,
                        statusMessage = "Webpage returned HTTP ${response.code}.",
                        isDownloadable = false,
                    )
                }

                val contentType = response.header("Content-Type")?.lowercase() ?: ""
                if (!contentType.contains("html")) {
                    return@withContext directMediaAdapter.getVideoInformation(finalUrl)
                }

                val html = response.body?.string()?.take(512_000).orEmpty()
                val title = extractMetaContent(html, "og:title")
                    ?: extractHtmlTitle(html)
                    ?: extractHost(finalUrl)
                val thumbnail = extractMetaContent(html, "og:image")?.let { resolveSafeUrl(finalUrl, it) }

                val candidateUrls = linkedSetOf<String>()
                extractMetaContent(html, "og:video:secure_url")?.let { candidateUrls.add(it) }
                extractMetaContent(html, "og:video:url")?.let { candidateUrls.add(it) }
                extractMetaContent(html, "og:video")?.let { candidateUrls.add(it) }

                // Standard HTML5 <video src="..."> and <source src="..." type="video/mp4">
                val videoTagRegex = Regex("""<(?:video|source)[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                videoTagRegex.findAll(html).forEach { match ->
                    match.groupValues.getOrNull(1)?.let { candidateUrls.add(it) }
                }

                // Explicit <a download href="..."> direct download links
                val anchorDownloadRegex = Regex("""<a[^>]+download[^>]+href=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                anchorDownloadRegex.findAll(html).forEach { match ->
                    match.groupValues.getOrNull(1)?.let { candidateUrls.add(it) }
                }

                // JSON-LD VideoObject "contentUrl"
                val contentUrlRegex = Regex(""""contentUrl"\s*:\s*"([^"]+)"""")
                contentUrlRegex.findAll(html).forEach { match ->
                    match.groupValues.getOrNull(1)?.let { candidateUrls.add(it) }
                }

                val filteredCandidates = candidateUrls.filterNot { candidate ->
                    val lower = candidate.lowercase()
                    lower.contains(".m3u8") || lower.contains(".mpd")
                }

                val qualities = mutableListOf<VideoQuality>()
                for (rawCandidate in filteredCandidates) {
                    val resolved = resolveSafeUrl(finalUrl, rawCandidate) ?: continue
                    val directInfo = directMediaAdapter.getVideoInformation(resolved)
                    if (directInfo.isDownloadable) {
                        qualities.addAll(directInfo.qualities)
                    }
                }

                if (qualities.isEmpty()) {
                    return@withContext VideoInformation(
                        sourceUrl = url,
                        normalizedUrl = finalUrl,
                        title = title,
                        sourceName = extractHost(finalUrl),
                        adapterType = "AuthorizedWebsiteAdapter",
                        thumbnailUrl = thumbnail,
                        supportStatus = SourceSupportStatus.UNSUPPORTED,
                        statusMessage = "External downloading is not available for this webpage because no public MP4, WEBM, or MOV file was exposed.",
                        isDownloadable = false,
                    )
                }

                val distinctQualities = qualities.distinctBy { it.downloadUrl }
                VideoInformation(
                    sourceUrl = url,
                    normalizedUrl = finalUrl,
                    title = title,
                    sourceName = extractHost(finalUrl),
                    adapterType = "AuthorizedWebsiteAdapter",
                    thumbnailUrl = thumbnail,
                    fileSizeBytes = distinctQualities.first().fileSizeBytes,
                    format = distinctQualities.first().format,
                    supportStatus = SourceSupportStatus.AUTHORIZED,
                    statusMessage = "Found ${distinctQualities.size} authorized public HTML5 media stream(s).",
                    qualities = distinctQualities.mapIndexed { idx, q ->
                        if (distinctQualities.size > 1 && q.label == "Original Quality") {
                            q.copy(
                                label = "Stream ${idx + 1} (${q.format})",
                                estimatedTimeSeconds = FormatUtils.estimateDownloadSeconds(q.fileSizeBytes),
                            )
                        } else q
                    },
                    isDownloadable = true,
                )
            }
        } catch (se: SecurityException) {
            VideoInformation(
                sourceUrl = url,
                normalizedUrl = url,
                title = "Blocked Source",
                sourceName = extractHost(url),
                adapterType = "AuthorizedWebsiteAdapter",
                supportStatus = SourceSupportStatus.PRIVATE_NETWORK_BLOCKED,
                statusMessage = se.message ?: "Access to private network blocked.",
                isDownloadable = false,
            )
        } catch (_: Exception) {
            VideoInformation(
                sourceUrl = url,
                normalizedUrl = url,
                title = extractHost(url),
                sourceName = extractHost(url),
                adapterType = "AuthorizedWebsiteAdapter",
                supportStatus = SourceSupportStatus.NETWORK_ERROR,
                statusMessage = "Unable to inspect webpage metadata.",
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

    private fun extractMetaContent(html: String, propertyName: String): String? {
        val regex = Regex(
            """<meta[^>]+(?:property|name)=["']$propertyName["'][^>]+content=["']([^"']+)["']""",
            RegexOption.IGNORE_CASE,
        )
        val reverseRegex = Regex(
            """<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']$propertyName["']""",
            RegexOption.IGNORE_CASE,
        )
        return regex.find(html)?.groupValues?.getOrNull(1)?.trim()
            ?: reverseRegex.find(html)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun extractHtmlTitle(html: String): String? {
        return Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun resolveSafeUrl(baseUrl: String, candidate: String): String? {
        val resolved = try {
            URI(baseUrl).resolve(candidate).toString()
        } catch (_: Exception) {
            return null
        }
        return when (val check = securityValidator.validateAndNormalize(resolved, resolveDns = false)) {
            is UrlValidationResult.Valid -> check.normalizedUrl
            is UrlValidationResult.Invalid -> null
        }
    }

    private fun extractHost(url: String): String {
        return runCatching { URI(url).host?.removePrefix("www.") ?: "Website" }.getOrDefault("Website")
    }
}
