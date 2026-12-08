package com.lt.videodownloader.core

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

object FormatUtils {
    fun formatBytes(bytes: Long?): String {
        if (bytes == null || bytes < 0L) return "Unknown size"
        if (bytes < 1024L) return "$bytes B"
        val exp = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceAtMost(4)
        val unit = "KMGT"[exp - 1]
        val value = bytes / 1024.0.pow(exp.toDouble())
        return String.format(Locale.US, "%.1f %sB", value, unit)
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatDuration(seconds: Long?): String {
        if (seconds == null || seconds < 0L) return "--:--"
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return if (hrs > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    fun formatEta(seconds: Long?): String {
        if (seconds == null || seconds <= 0L) return "Calculating"
        return when {
            seconds < 60 -> "~${seconds}s"
            seconds < 3600 -> "~${seconds / 60}m ${seconds % 60}s"
            else -> "~${seconds / 3600}h ${(seconds % 3600) / 60}m"
        }
    }

    fun formatDate(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
        return formatter.format(Date(timestampMillis))
    }

    fun formatDateTime(timestampMillis: Long): String {
        val formatter = SimpleDateFormat("MMM dd, HH:mm", Locale.getDefault())
        return formatter.format(Date(timestampMillis))
    }

    fun estimateDownloadSeconds(fileSizeBytes: Long?, assumedBytesPerSec: Long = 2_500_000L): Long? {
        if (fileSizeBytes == null || fileSizeBytes <= 0L) return null
        return (fileSizeBytes / assumedBytesPerSec).coerceAtLeast(1L)
    }
}
