package com.lt.videodownloader.domain.share

import com.lt.videodownloader.core.NetworkSecurityValidator
import com.lt.videodownloader.core.UrlValidationResult
import com.lt.videodownloader.domain.model.DownloadError
import com.lt.videodownloader.domain.model.SharedLinkState
import com.lt.videodownloader.domain.model.SourceSupportStatus
import com.lt.videodownloader.source.SourceDetectionManager

class SharedLinkProcessor(
    private val securityValidator: NetworkSecurityValidator,
    private val sourceDetectionManager: SourceDetectionManager,
) {
    fun extractAndValidateUrl(rawInput: String): UrlValidationResult {
        val extracted = securityValidator.extractUrlFromText(rawInput)
            ?: return UrlValidationResult.Invalid("No valid HTTP or HTTPS video URL found in shared text.")
        return securityValidator.validateAndNormalize(extracted, resolveDns = false)
    }

    suspend fun processSharedInput(rawInput: String): SharedLinkState {
        val extracted = securityValidator.extractUrlFromText(rawInput)
            ?: return SharedLinkState.Error(
                error = DownloadError.InvalidUrl("No valid HTTP or HTTPS link found in shared content."),
                rawInput = rawInput,
            )

        when (val validation = securityValidator.validateAndNormalize(extracted, resolveDns = true)) {
            is UrlValidationResult.Invalid -> {
                val error = if (validation.isPrivateNetworkBlocked) {
                    DownloadError.DownloadNotPermitted(validation.reason)
                } else {
                    DownloadError.InvalidUrl(validation.reason)
                }
                return SharedLinkState.Error(error = error, rawInput = rawInput)
            }
            is UrlValidationResult.Valid -> {
                val info = sourceDetectionManager.analyzeSource(validation.normalizedUrl)
                return when (info.supportStatus) {
                    SourceSupportStatus.AUTHORIZED -> {
                        val defaultQuality = info.qualities.firstOrNull()
                        SharedLinkState.Ready(
                            videoInfo = info,
                            selectedQuality = defaultQuality,
                        )
                    }
                    SourceSupportStatus.RESTRICTED_YOUTUBE -> {
                        SharedLinkState.Restricted(videoInfo = info)
                    }
                    SourceSupportStatus.PRIVATE_NETWORK_BLOCKED -> {
                        SharedLinkState.Error(
                            error = DownloadError.DownloadNotPermitted(info.statusMessage),
                            rawInput = rawInput,
                        )
                    }
                    SourceSupportStatus.NETWORK_ERROR -> {
                        SharedLinkState.Error(
                            error = DownloadError.NetworkUnavailable(info.statusMessage),
                            rawInput = rawInput,
                        )
                    }
                    SourceSupportStatus.INVALID_URL -> {
                        SharedLinkState.Error(
                            error = DownloadError.InvalidUrl(info.statusMessage),
                            rawInput = rawInput,
                        )
                    }
                    SourceSupportStatus.UNSUPPORTED -> {
                        SharedLinkState.Error(
                            error = DownloadError.UnsupportedSource(info.statusMessage),
                            rawInput = rawInput,
                        )
                    }
                }
            }
        }
    }
}
