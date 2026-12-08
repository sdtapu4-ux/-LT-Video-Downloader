package com.lt.videodownloader.core

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream

data class StorageStats(
    val usedByAppBytes: Long,
    val availableBytes: Long,
    val totalBytes: Long,
    val cacheBytes: Long,
)

class StorageHelper(private val context: Context) {

    fun getPartialDir(): File {
        val dir = File(context.filesDir, "partial_downloads")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun getCompletedDir(): File {
        val externalMovies = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
        val dir = if (externalMovies != null) {
            File(externalMovies, "LTVideoDownloader")
        } else {
            File(context.filesDir, "videos")
        }
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun createUniquePartialFile(downloadId: String, fileName: String): File {
        val safeName = NetworkSecurityValidator.sanitizeFilename(fileName)
        return File(getPartialDir(), "${downloadId}_$safeName.part")
    }

    fun createUniqueCompletedFile(fileName: String): File {
        val safeName = NetworkSecurityValidator.sanitizeFilename(fileName)
        val dir = getCompletedDir()
        var candidate = File(dir, safeName)
        if (!candidate.exists()) return candidate

        val dotIdx = safeName.lastIndexOf('.')
        val stem = if (dotIdx > 0) safeName.substring(0, dotIdx) else safeName
        val ext = if (dotIdx > 0) safeName.substring(dotIdx) else ".mp4"
        var index = 1
        while (candidate.exists()) {
            candidate = File(dir, "${stem}_$index$ext")
            index++
        }
        return candidate
    }

    fun hasEnoughStorage(requiredBytes: Long): Boolean {
        val available = getAvailableStorageBytes()
        val safetyBuffer = 25L * 1024L * 1024L // Keep 25 MB safety margin
        return if (requiredBytes <= 0L) {
            available > safetyBuffer
        } else {
            available > (requiredBytes + safetyBuffer)
        }
    }

    fun getAvailableStorageBytes(): Long {
        return try {
            val targetDir = getCompletedDir()
            val stat = StatFs(targetDir.absolutePath)
            val bytes = stat.availableBytes
            if (bytes > 0L) bytes else targetDir.usableSpace
        } catch (_: Exception) {
            runCatching { getCompletedDir().usableSpace }.getOrDefault(0L)
        }
    }

    fun getStorageStats(): StorageStats {
        val completedDir = getCompletedDir()
        val partialDir = getPartialDir()
        val used = folderSize(completedDir) + folderSize(partialDir)
        val cache = folderSize(context.cacheDir)
        return try {
            val stat = StatFs(completedDir.absolutePath)
            val avail = if (stat.availableBytes > 0L) stat.availableBytes else completedDir.usableSpace
            val total = if (stat.totalBytes > 0L) stat.totalBytes else completedDir.totalSpace
            StorageStats(
                usedByAppBytes = used,
                availableBytes = avail,
                totalBytes = total,
                cacheBytes = cache,
            )
        } catch (_: Exception) {
            StorageStats(
                usedByAppBytes = used,
                availableBytes = completedDir.usableSpace,
                totalBytes = completedDir.totalSpace,
                cacheBytes = cache,
            )
        }
    }

    fun clearCache(): Long {
        val before = folderSize(context.cacheDir)
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        return before
    }

    fun exportToMediaStoreIfPossible(sourceFile: File, displayName: String, mimeType: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return getShareableUriForFile(sourceFile)
        }
        return try {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MOVIES}/LT Video Downloader",
                )
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } catch (_: Exception) {
            null
        }
    }

    fun extractVideoDurationMillis(file: File): Long {
        if (!file.exists() || file.length() == 0L) return 0L
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun getShareableUriForFile(file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
    }

    fun createShareVideoIntent(uriString: String, localFilePath: String?, title: String): Intent {
        val uri = resolvePlayableUri(uriString, localFilePath)
        return Intent(Intent.ACTION_SEND).apply {
            type = "video/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun resolvePlayableUri(uriString: String, localFilePath: String?): Uri {
        if (!localFilePath.isNullOrBlank()) {
            val file = File(localFilePath)
            if (file.exists()) {
                return getShareableUriForFile(file)
            }
        }
        return Uri.parse(uriString)
    }

    fun deleteLocalFile(localFileUri: String?, localFilePath: String?) {
        if (!localFilePath.isNullOrBlank()) {
            runCatching { File(localFilePath).delete() }
        }
        if (!localFileUri.isNullOrBlank() && localFileUri.startsWith("content://")) {
            runCatching {
                context.contentResolver.delete(Uri.parse(localFileUri), null, null)
            }
        }
    }

    private fun folderSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var sum = 0L
        dir.listFiles()?.forEach { file ->
            sum += if (file.isDirectory) folderSize(file) else file.length()
        }
        return sum
    }
}
