package com.lt.videodownloader.source

import com.lt.videodownloader.core.SafeHttpExecutor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI

enum class SourceCategory {
    DIRECT_VIDEO,
    OFFICIAL_API,
    AUTHORIZED_WEBSITE,
    RESTRICTED_SOURCE,
}

class SourceAdapterRegistry(
    val directMediaAdapter: DirectMediaAdapter,
    val officialApiAdapter: OfficialApiAdapter,
    val authorizedWebsiteAdapter: AuthorizedWebsiteAdapter,
    val restrictedSourceAdapter: RestrictedSourceAdapter,
    private val httpExecutor: SafeHttpExecutor? = null,
) {
    private val orderedAdapters: List<Pair<SourceCategory, VideoSourceAdapter>> = listOf(
        SourceCategory.DIRECT_VIDEO to directMediaAdapter,
        SourceCategory.OFFICIAL_API to officialApiAdapter,
        SourceCategory.AUTHORIZED_WEBSITE to authorizedWebsiteAdapter,
        SourceCategory.RESTRICTED_SOURCE to restrictedSourceAdapter,
    )

    fun getAllAdapters(): List<VideoSourceAdapter> = orderedAdapters.map { it.second }

    suspend fun findAdapter(url: String): Pair<SourceCategory, VideoSourceAdapter> = withContext(Dispatchers.IO) {
        if (RestrictedSourceAdapter.isYouTubeUrl(url) ||
            RestrictedSourceAdapter.isRestrictedStreamingHost(url)
        ) {
            return@withContext SourceCategory.RESTRICTED_SOURCE to restrictedSourceAdapter
        }

        val path = runCatching { URI(url).path?.lowercase().orEmpty() }.getOrDefault("")
        if (path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".m4v") || path.endsWith(".mov")) {
            return@withContext SourceCategory.DIRECT_VIDEO to directMediaAdapter
        }
        if (path.endsWith(".json") || path.contains("/api/")) {
            return@withContext SourceCategory.OFFICIAL_API to officialApiAdapter
        }

        // Single HEAD probe to route cleanly by Content-Type without redundant requests
        if (httpExecutor != null) {
            val contentType = runCatching {
                val (_, resp) = httpExecutor.executeWithSafeRedirects(url, method = "HEAD")
                resp.use { it.header("Content-Type")?.lowercase().orEmpty() }
            }.getOrNull().orEmpty()

            when {
                contentType.contains("video/mp4") ||
                    contentType.contains("video/webm") ||
                    contentType.contains("video/quicktime") ||
                    contentType.contains("video/x-m4v") ->
                    return@withContext SourceCategory.DIRECT_VIDEO to directMediaAdapter
                contentType.contains("application/json") ->
                    return@withContext SourceCategory.OFFICIAL_API to officialApiAdapter
                contentType.contains("text/html") || contentType.contains("application/xhtml") ->
                    return@withContext SourceCategory.AUTHORIZED_WEBSITE to authorizedWebsiteAdapter
            }
        }

        for ((category, adapter) in orderedAdapters) {
            if (adapter.canHandle(url)) {
                return@withContext category to adapter
            }
        }
        SourceCategory.RESTRICTED_SOURCE to restrictedSourceAdapter
    }
}
