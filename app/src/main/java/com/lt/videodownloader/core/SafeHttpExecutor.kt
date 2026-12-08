package com.lt.videodownloader.core

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

class SafeHttpExecutor(
    private val securityValidator: NetworkSecurityValidator,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build(),
) {
    fun executeWithSafeRedirects(
        initialUrl: String,
        method: String = "GET",
        extraHeaders: Map<String, String> = emptyMap(),
        maxRedirects: Int = 5,
    ): Pair<String, Response> {
        var currentUrl = initialUrl
        var redirects = 0

        while (true) {
            val validation = securityValidator.validateAndNormalize(currentUrl, resolveDns = true)
            if (validation is UrlValidationResult.Invalid) {
                throw SecurityException(validation.reason)
            }

            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "LTVideoDownloader/1.0 (Android)")
            extraHeaders.forEach { (k, v) -> reqBuilder.header(k, v) }

            when (method.uppercase()) {
                "HEAD" -> reqBuilder.head()
                else -> reqBuilder.get()
            }

            val response = client.newCall(reqBuilder.build()).execute()
            if (response.code in listOf(301, 302, 303, 307, 308)) {
                val location = response.header("Location")
                response.close()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect response missing Location header.")
                }
                if (redirects >= maxRedirects) {
                    throw IOException("Too many redirects (exceeded $maxRedirects).")
                }
                val resolved = resolveRelativeUrl(currentUrl, location)
                val redirectValidation = securityValidator.isSafeRedirectTarget(resolved)
                if (redirectValidation is UrlValidationResult.Invalid) {
                    throw SecurityException("Unsafe redirect blocked: ${redirectValidation.reason}")
                }
                currentUrl = (redirectValidation as UrlValidationResult.Valid).normalizedUrl
                redirects++
                continue
            }
            return currentUrl to response
        }
    }

    private fun resolveRelativeUrl(baseUrl: String, location: String): String {
        return try {
            java.net.URI(baseUrl).resolve(location).toString()
        } catch (_: Exception) {
            location
        }
    }
}
