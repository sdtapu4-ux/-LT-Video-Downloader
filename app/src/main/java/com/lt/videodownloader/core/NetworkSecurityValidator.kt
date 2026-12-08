package com.lt.videodownloader.core

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

sealed interface UrlValidationResult {
    data class Valid(
        val normalizedUrl: String,
        val host: String,
        val scheme: String,
    ) : UrlValidationResult

    data class Invalid(
        val reason: String,
        val isPrivateNetworkBlocked: Boolean = false,
        val isUnsupportedScheme: Boolean = false,
    ) : UrlValidationResult
}

class NetworkSecurityValidator(
    private val allowLoopbackForTesting: Boolean = false,
    private val dnsResolver: (String) -> List<InetAddress> = { host ->
        InetAddress.getAllByName(host).toList()
    },
) {
    private val urlRegex = Regex(
        pattern = """(https?://[^\s<>"'\)\]]+)""",
        option = RegexOption.IGNORE_CASE,
    )

    fun extractUrlFromText(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val trimmed = rawText.trim()
        val match = urlRegex.find(trimmed) ?: return null
        return match.value.trimEnd('.', ',', ';', '!', '?', ')', ']', '>')
    }

    fun validateAndNormalize(rawUrl: String?, resolveDns: Boolean = false): UrlValidationResult {
        if (rawUrl.isNullOrBlank()) {
            return UrlValidationResult.Invalid("Shared input is empty.")
        }

        val candidate = rawUrl.trim()
        if (candidate.any { it.isISOControl() || it.isWhitespace() }) {
            return UrlValidationResult.Invalid("URL contains invalid whitespace or control characters.")
        }

        val uri = try {
            URI(candidate)
        } catch (_: Exception) {
            return UrlValidationResult.Invalid("Malformed URL syntax.")
        }

        val scheme = uri.scheme?.lowercase()
        if (scheme == null) {
            return UrlValidationResult.Invalid("Missing URL scheme. Only HTTPS/HTTP links are supported.", isUnsupportedScheme = true)
        }
        if (scheme != "https" && scheme != "http") {
            return UrlValidationResult.Invalid(
                reason = "Unsupported URL scheme '$scheme'. Only HTTPS and authorized HTTP links are permitted.",
                isUnsupportedScheme = true,
            )
        }

        if (!uri.userInfo.isNullOrBlank()) {
            return UrlValidationResult.Invalid("Embedded URL credentials are not allowed for security.")
        }

        val host = uri.host?.lowercase()?.trimEnd('.')
        if (host.isNullOrBlank()) {
            return UrlValidationResult.Invalid("URL is missing a valid hostname.")
        }

        if (!isValidHostName(host)) {
            return UrlValidationResult.Invalid("Invalid hostname format.")
        }

        if (isBlockedHostnameOrLiteralIp(host)) {
            if (!allowLoopbackForTesting || !isLoopbackHost(host)) {
                return UrlValidationResult.Invalid(
                    reason = "Access to local or private network addresses ($host) is blocked.",
                    isPrivateNetworkBlocked = true,
                )
            }
        }

        if (resolveDns) {
            try {
                val addresses = dnsResolver(host)
                for (address in addresses) {
                    if (isPrivateOrUnsafeInetAddress(address)) {
                        if (!allowLoopbackForTesting || !address.isLoopbackAddress) {
                            return UrlValidationResult.Invalid(
                                reason = "Resolved address for $host points to a restricted private or loopback network.",
                                isPrivateNetworkBlocked = true,
                            )
                        }
                    }
                }
            } catch (_: Exception) {
                // DNS resolution failure will be surfaced cleanly as network error during fetch
            }
        }

        val normalized = uri.normalize().toString()
        return UrlValidationResult.Valid(
            normalizedUrl = normalized,
            host = host,
            scheme = scheme,
        )
    }

    fun isSafeRedirectTarget(targetUrl: String): UrlValidationResult {
        return validateAndNormalize(targetUrl, resolveDns = true)
    }

    private fun isValidHostName(host: String): Boolean {
        if (host.length > 253) return false
        if (host.startsWith("[") && host.endsWith("]")) return true
        val hostRegex = Regex("""^[a-z0-9.-]+$""")
        if (!hostRegex.matches(host)) return false
        return !host.startsWith(".") && !host.startsWith("-") && !host.contains("..")
    }

    private fun isLoopbackHost(host: String): Boolean {
        return host == "localhost" || host == "127.0.0.1" || host == "::1" || host == "[::1]"
    }

    private fun isBlockedHostnameOrLiteralIp(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal") || host == "metadata.google.internal") {
            return true
        }
        val bareHost = host.removePrefix("[").removeSuffix("]")
        val ipv4 = parseIpv4OrNull(bareHost)
        if (ipv4 != null) {
            return isUnsafeIpv4Bytes(ipv4)
        }
        if (bareHost.contains(":")) {
            return try {
                val addr = InetAddress.getByName(bareHost)
                isPrivateOrUnsafeInetAddress(addr)
            } catch (_: Exception) {
                true
            }
        }
        return false
    }

    private fun isPrivateOrUnsafeInetAddress(address: InetAddress): Boolean {
        if (address.isAnyLocalAddress ||
            address.isLoopbackAddress ||
            address.isLinkLocalAddress ||
            address.isSiteLocalAddress ||
            address.isMulticastAddress
        ) {
            return true
        }
        if (address is Inet4Address) {
            return isUnsafeIpv4Bytes(address.address)
        }
        if (address is Inet6Address) {
            val bytes = address.address
            val firstByte = bytes[0].toInt() and 0xFF
            // Unique Local IPv6 fc00::/7
            if ((firstByte and 0xFE) == 0xFC) return true
        }
        return false
    }

    private fun parseIpv4OrNull(host: String): ByteArray? {
        val parts = host.split('.')
        if (parts.size != 4) return null
        val bytes = ByteArray(4)
        for (i in 0 until 4) {
            val num = parts[i].toIntOrNull() ?: return null
            if (num !in 0..255) return null
            bytes[i] = num.toByte()
        }
        return bytes
    }

    private fun isUnsafeIpv4Bytes(bytes: ByteArray): Boolean {
        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        return when {
            b0 == 0 -> true // 0.0.0.0/8
            b0 == 10 -> true // 10.0.0.0/8
            b0 == 127 -> true // 127.0.0.0/8
            b0 == 169 && b1 == 254 -> true // 169.254.0.0/16 link-local / metadata
            b0 == 172 && b1 in 16..31 -> true // 172.16.0.0/12
            b0 == 192 && b1 == 168 -> true // 192.168.0.0/16
            b0 == 100 && b1 in 64..127 -> true // CGNAT 100.64.0.0/10
            b0 >= 224 -> true // Multicast / Reserved
            else -> false
        }
    }

    companion object {
        fun sanitizeFilename(rawName: String, defaultExtension: String = "mp4"): String {
            val decoded = try {
                URLDecoder.decode(rawName, StandardCharsets.UTF_8.name())
            } catch (_: Exception) {
                rawName
            }
            val baseName = decoded
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .substringBefore('?')
                .substringBefore('#')
                .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
                .replace(Regex("""_+"""), "_")
                .trim('.', '_', '-')

            val cleanExt = defaultExtension.lowercase().trimStart('.').ifBlank { "mp4" }
            val safeBase = baseName.ifBlank { "lt_video_${System.currentTimeMillis()}" }
            val truncated = if (safeBase.length > 96) safeBase.take(96) else safeBase

            return if (truncated.endsWith(".mp4", ignoreCase = true) ||
                truncated.endsWith(".webm", ignoreCase = true) ||
                truncated.endsWith(".m4v", ignoreCase = true) ||
                truncated.endsWith(".mov", ignoreCase = true)
            ) {
                truncated
            } else {
                "$truncated.$cleanExt"
            }
        }
    }
}
