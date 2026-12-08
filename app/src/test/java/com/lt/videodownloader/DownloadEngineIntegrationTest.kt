package com.lt.videodownloader

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowNetworkCapabilities
import com.lt.videodownloader.core.NetworkSecurityValidator
import com.lt.videodownloader.core.NotificationHelper
import com.lt.videodownloader.core.SafeHttpExecutor
import com.lt.videodownloader.core.StorageHelper
import com.lt.videodownloader.data.local.AppDatabase
import com.lt.videodownloader.data.local.SettingsDataStore
import com.lt.videodownloader.data.repository.DownloadRepository
import com.lt.videodownloader.data.repository.SettingsRepository
import com.lt.videodownloader.data.repository.VideoLibraryRepository
import com.lt.videodownloader.domain.model.DownloadStatus
import com.lt.videodownloader.domain.model.SourceSupportStatus
import com.lt.videodownloader.domain.model.VideoInformation
import com.lt.videodownloader.domain.model.VideoQuality
import com.lt.videodownloader.downloader.DownloadEngine
import com.lt.videodownloader.downloader.DownloadExecutionOutcome
import com.lt.videodownloader.downloader.DownloadScheduler
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

private class FakeDownloadScheduler(context: Context) : DownloadScheduler(context) {
    val enqueuedIds = mutableListOf<String>()
    val cancelledIds = mutableListOf<String>()

    override fun enqueue(downloadId: String, wifiOnly: Boolean) {
        enqueuedIds.add(downloadId)
    }

    override fun cancel(downloadId: String) {
        cancelledIds.add(downloadId)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DownloadEngineIntegrationTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var mockServer: MockWebServer
    private lateinit var fakeScheduler: FakeDownloadScheduler
    private lateinit var storageHelper: StorageHelper
    private lateinit var downloadRepository: DownloadRepository
    private lateinit var videoLibraryRepository: VideoLibraryRepository
    private lateinit var engine: DownloadEngine

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val networkCapabilities = ShadowNetworkCapabilities.newInstance()
        Shadows.shadowOf(networkCapabilities).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        Shadows.shadowOf(networkCapabilities).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        Shadows.shadowOf(cm).setNetworkCapabilities(cm.activeNetwork, networkCapabilities)

        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        mockServer = MockWebServer()
        mockServer.start()

        fakeScheduler = FakeDownloadScheduler(context)
        storageHelper = StorageHelper(context)
        downloadRepository = DownloadRepository(database.downloadDao())
        videoLibraryRepository = VideoLibraryRepository(database.downloadDao())
        val settingsRepo = SettingsRepository(SettingsDataStore(context), database.downloadDao())
        val security = NetworkSecurityValidator(allowLoopbackForTesting = true)
        val executor = SafeHttpExecutor(security)

        engine = DownloadEngine(
            context = context,
            downloadRepository = downloadRepository,
            videoLibraryRepository = videoLibraryRepository,
            settingsRepository = settingsRepo,
            storageHelper = storageHelper,
            notificationHelper = NotificationHelper(context),
            httpExecutor = executor,
            scheduler = fakeScheduler,
        )
    }

    @After
    fun tearDown() {
        mockServer.shutdown()
        database.close()
    }

    @Test
    fun `download start, execution, DB persistence, and completion create local video`() = runTest {
        val payloadBytes = ByteArray(16 * 1024) { (it % 127).toByte() }
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "video/mp4")
                .setHeader("Content-Length", payloadBytes.size.toString())
                .setBody(Buffer().write(payloadBytes))
        )

        val videoUrl = mockServer.url("/media/sample_720p.mp4").toString()
        val quality = VideoQuality(
            id = "720p",
            label = "720p HD",
            resolution = "1280x720",
            format = "MP4",
            mimeType = "video/mp4",
            fileSizeBytes = payloadBytes.size.toLong(),
            estimatedTimeSeconds = 1L,
            downloadUrl = videoUrl,
            supportsRange = true,
        )
        val info = VideoInformation(
            sourceUrl = videoUrl,
            normalizedUrl = videoUrl,
            title = "Sample 720p Video",
            sourceName = "Mock Host",
            adapterType = "DirectMediaAdapter",
            supportStatus = SourceSupportStatus.AUTHORIZED,
            statusMessage = "Authorized",
            qualities = listOf(quality),
            isDownloadable = true,
        )

        val enqueueResult = engine.startNewDownload(info, quality)
        assertTrue(enqueueResult.isSuccess)
        val downloadId = enqueueResult.getOrThrow()
        assertTrue(fakeScheduler.enqueuedIds.contains(downloadId))

        val outcome = engine.executeDownload(downloadId)
        assertEquals(DownloadExecutionOutcome.COMPLETED, outcome)

        val savedDownload = downloadRepository.getDownload(downloadId)
        assertNotNull(savedDownload)
        assertEquals(DownloadStatus.COMPLETED, savedDownload!!.status)
        assertEquals(1f, savedDownload.downloadProgress)
        assertNotNull(savedDownload.localFilePath)

        val completedFile = File(savedDownload.localFilePath!!)
        assertTrue(completedFile.exists())
        assertArrayEquals(payloadBytes, completedFile.readBytes())

        val videos = videoLibraryRepository.allVideos.first()
        assertEquals(1, videos.size)
        assertEquals("1280x720", videos.first().resolution)
    }

    @Test
    fun `pause and resume with HTTP Range produces intact completed file`() = runTest {
        val fullPayload = ByteArray(2048) { (it % 97).toByte() }
        val firstHalf = fullPayload.copyOfRange(0, 1024)
        val secondHalf = fullPayload.copyOfRange(1024, 2048)

        val videoUrl = mockServer.url("/media/resumable.mp4").toString()
        val quality = VideoQuality(
            id = "1080p",
            label = "1080p Full HD",
            resolution = "1920x1080",
            format = "MP4",
            mimeType = "video/mp4",
            fileSizeBytes = fullPayload.size.toLong(),
            estimatedTimeSeconds = 1L,
            downloadUrl = videoUrl,
            supportsRange = true,
        )
        val info = VideoInformation(
            sourceUrl = videoUrl,
            normalizedUrl = videoUrl,
            title = "Resumable Video",
            sourceName = "Mock Host",
            adapterType = "DirectMediaAdapter",
            supportStatus = SourceSupportStatus.AUTHORIZED,
            statusMessage = "Authorized",
            qualities = listOf(quality),
            isDownloadable = true,
        )

        val downloadId = engine.startNewDownload(info, quality).getOrThrow()
        val entity = downloadRepository.getDownload(downloadId)!!

        // Simulate partial file saved before pause
        val partialFile = storageHelper.createUniquePartialFile(downloadId, entity.fileName)
        partialFile.writeBytes(firstHalf)
        downloadRepository.updateProgress(
            id = downloadId,
            downloadedBytes = firstHalf.size.toLong(),
            totalBytes = fullPayload.size.toLong(),
            progress = 0.5f,
            speedBytesPerSec = 1024L,
            status = DownloadStatus.DOWNLOADING,
        )

        // Pause
        engine.pauseDownload(downloadId)
        assertEquals(DownloadStatus.PAUSED, downloadRepository.getDownload(downloadId)?.status)

        // Resume and serve 206 Partial Content
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(206)
                .setHeader("Content-Type", "video/mp4")
                .setHeader("Content-Range", "bytes 1024-2047/${fullPayload.size}")
                .setHeader("Content-Length", secondHalf.size.toString())
                .setBody(Buffer().write(secondHalf))
        )

        engine.resumeDownload(downloadId)
        val outcome = engine.executeDownload(downloadId)
        assertEquals(DownloadExecutionOutcome.COMPLETED, outcome)

        val recordedReq = mockServer.takeRequest()
        assertEquals("bytes=1024-", recordedReq.getHeader("Range"))

        val finalEntity = downloadRepository.getDownload(downloadId)!!
        val finalFile = File(finalEntity.localFilePath!!)
        assertArrayEquals(fullPayload, finalFile.readBytes())
    }

    @Test
    fun `cancel download removes partial file and database entry`() = runTest {
        val videoUrl = mockServer.url("/media/cancel_me.mp4").toString()
        val quality = VideoQuality(
            id = "480p",
            label = "480p",
            resolution = "854x480",
            format = "MP4",
            mimeType = "video/mp4",
            fileSizeBytes = 4096L,
            estimatedTimeSeconds = 1L,
            downloadUrl = videoUrl,
        )
        val info = VideoInformation(
            sourceUrl = videoUrl,
            normalizedUrl = videoUrl,
            title = "Cancel Test",
            sourceName = "Mock Host",
            adapterType = "DirectMediaAdapter",
            supportStatus = SourceSupportStatus.AUTHORIZED,
            statusMessage = "Authorized",
            qualities = listOf(quality),
            isDownloadable = true,
        )

        val downloadId = engine.startNewDownload(info, quality).getOrThrow()
        val entity = downloadRepository.getDownload(downloadId)!!
        val partialFile = storageHelper.createUniquePartialFile(downloadId, entity.fileName)
        partialFile.writeBytes(byteArrayOf(1, 2, 3, 4))
        assertTrue(partialFile.exists())

        engine.cancelDownload(downloadId)
        assertFalse(partialFile.exists())
        assertNull(downloadRepository.getDownload(downloadId))
        assertTrue(fakeScheduler.cancelledIds.contains(downloadId))
    }

    @Test
    fun `server 500 error marks download failed cleanly`() = runTest {
        mockServer.enqueue(MockResponse().setResponseCode(500))
        val videoUrl = mockServer.url("/media/broken.mp4").toString()
        val quality = VideoQuality(
            id = "orig",
            label = "Original Quality",
            resolution = "Original",
            format = "MP4",
            mimeType = "video/mp4",
            fileSizeBytes = 1024L,
            estimatedTimeSeconds = 1L,
            downloadUrl = videoUrl,
        )
        val info = VideoInformation(
            sourceUrl = videoUrl,
            normalizedUrl = videoUrl,
            title = "Server Error Video",
            sourceName = "Mock Host",
            adapterType = "DirectMediaAdapter",
            supportStatus = SourceSupportStatus.AUTHORIZED,
            statusMessage = "Authorized",
            qualities = listOf(quality),
            isDownloadable = true,
        )

        val downloadId = engine.startNewDownload(info, quality).getOrThrow()
        val outcome = engine.executeDownload(downloadId)
        assertEquals(DownloadExecutionOutcome.RETRYABLE_FAILURE, outcome)

        val failedEntity = downloadRepository.getDownload(downloadId)!!
        assertEquals(DownloadStatus.FAILED, failedEntity.status)
        assertTrue(failedEntity.errorMessage?.contains("500") == true)
    }
}
