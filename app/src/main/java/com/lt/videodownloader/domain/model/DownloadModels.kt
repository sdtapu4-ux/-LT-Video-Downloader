package com.lt.videodownloader.domain.model

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED,
}

enum class SourceSupportStatus {
    AUTHORIZED,
    RESTRICTED_YOUTUBE,
    UNSUPPORTED,
    INVALID_URL,
    PRIVATE_NETWORK_BLOCKED,
    NETWORK_ERROR,
}

sealed class DownloadError(
    val title: String,
    open val message: String,
    val recoverable: Boolean = true,
) {
    data class InvalidUrl(
        override val message: String = "The shared text does not contain a valid web video link.",
    ) : DownloadError("Invalid URL", message, recoverable = false)

    data class UnsupportedSource(
        override val message: String = "This source does not provide an authorized downloadable video stream.",
    ) : DownloadError("Unsupported Source", message, recoverable = false)

    data class DownloadNotPermitted(
        override val message: String = "Downloading is restricted by the source platform or requires authorization.",
    ) : DownloadError("Download Not Permitted", message, recoverable = false)

    data class NetworkUnavailable(
        override val message: String = "No active internet connection or Wi-Fi required by your settings.",
    ) : DownloadError("Network Unavailable", message, recoverable = true)

    data class ServerError(
        val code: Int,
        override val message: String = "The media server returned HTTP $code.",
    ) : DownloadError("Server Error ($code)", message, recoverable = true)

    data class StorageFull(
        override val message: String = "Insufficient device storage space available for this video.",
    ) : DownloadError("Storage Full", message, recoverable = false)

    data class PermissionDenied(
        override val message: String = "Required permission was denied. Please enable it in system settings.",
    ) : DownloadError("Permission Denied", message, recoverable = true)

    data class DownloadInterrupted(
        override val message: String = "The download connection was interrupted before completion.",
    ) : DownloadError("Download Interrupted", message, recoverable = true)

    data class ResumeUnavailable(
        override val message: String = "The server does not support resumable range requests. Restarting from the beginning.",
    ) : DownloadError("Resume Unavailable", message, recoverable = true)

    data class InvalidFile(
        override val message: String = "Downloaded file failed integrity verification or appeared corrupted.",
    ) : DownloadError("Invalid File", message, recoverable = true)

    data class UnsupportedFormat(
        override val message: String = "Only authorized MP4, WEBM, or supported media container formats can be saved.",
    ) : DownloadError("Unsupported Format", message, recoverable = false)
}

data class VideoQuality(
    val id: String,
    val label: String,
    val resolution: String,
    val format: String,
    val mimeType: String,
    val fileSizeBytes: Long?,
    val estimatedTimeSeconds: Long?,
    val downloadUrl: String,
    val supportsRange: Boolean = true,
)

data class VideoInformation(
    val sourceUrl: String,
    val normalizedUrl: String,
    val title: String,
    val sourceName: String,
    val adapterType: String,
    val thumbnailUrl: String? = null,
    val durationSeconds: Long? = null,
    val fileSizeBytes: Long? = null,
    val format: String = "MP4",
    val supportStatus: SourceSupportStatus,
    val statusMessage: String,
    val qualities: List<VideoQuality> = emptyList(),
    val isDownloadable: Boolean = false,
)

sealed interface SharedLinkState {
    data object Idle : SharedLinkState
    data class Analyzing(
        val rawInput: String,
        val normalizedUrl: String,
    ) : SharedLinkState

    data class Ready(
        val videoInfo: VideoInformation,
        val selectedQuality: VideoQuality?,
    ) : SharedLinkState

    data class Restricted(
        val videoInfo: VideoInformation,
    ) : SharedLinkState

    data class Error(
        val error: DownloadError,
        val rawInput: String,
    ) : SharedLinkState
}
