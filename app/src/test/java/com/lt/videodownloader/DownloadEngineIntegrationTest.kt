package com.lt.videodownloader

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lt.videodownloader.core.NetworkSecurityValidator
import com.lt.videodownloader.core.NotificationHelper
import com.lt.videodownloader.core.SafeHttpExecutor
import com.lt.videodownloader.core.StorageHelper
import com.lt.videodownloader.data.local.AppDatabase
import com.lt.videodownloader.data.local.SettingsDataStore
import com.lt.videodownloader.data.local.VideoEntity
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
import com.lt.videodownloader.ui.completed.CompletedViewModel
import com.lt.videodownloader.ui.completed.VideoSortOption
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities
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
    private lateinit var settingsRepository: SettingsRepository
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
        settingsRepository = SettingsRepository(SettingsDataStore(context), database.downloadDao())
        val security = NetworkSecurityValidator(allowLoopbackForTesting = true)
        val executor = SafeHttpExecutor(security)

        engine = DownloadEngine(
            context = context,
            downloadRepository = downloadRepository,
            videoLibraryRepository = videoLibraryRepository,
            settingsRepository = settingsRepository,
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

    private fun buildSampleVideo(url: String, title: String = "Sample 720p Video", size: Long = 1024L): Pair<VideoInformation, VideoQuality> {
        val quality = VideoQuality(
            id = "720p",
            label = "720p HD",
            resolution = "1280x720",
            format = "MP4",
            mimeType = "video/mp4",
            fileSizeBytes = size,
            estimatedTimeSeconds = 1L,
            downloadUrl = url,
            supportsRange = true,
        )
        val info = VideoInformation(
            sourceUrl = url,
            normalizedUrl = url,
            title = title,
            sourceName = "Mock Host",
            adapterType = "DirectMediaAdapter",
            supportStatus = SourceSupportStatus.AUTHORIZED,
            statusMessage = "Authorized",
            qualities = listOf(quality),
            isDownloadable = true,
        )
        return info to quality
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
        val (info, quality) = buildSampleVideo(videoUrl, size = payloadBytes.size.toLong())

        val enqueueResult = engine.startNewDownload(info, quality)
        assertTrue(enqueueResult.isSuccess)
        val downloadId = enqueueResult.getOrThrow()
        assertTrue(fakeScheduler.enqueuedIds.contains(downloadId))
        assertEquals(1, downloadRepository.getPendingQueueItems().size)

        val outcome = engine.executeDownload(downloadId)
        assertEquals(DownloadExecutionOutcome.COMPLETED, outcome)
        assertEquals(0, downloadRepository.getPendingQueueItems().size)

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
        val (info, quality) = buildSampleVideo(videoUrl, title = "Resumable Video", size = fullPayload.size.toLong())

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
    fun `resume when server ignores Range and returns HTTP 200 restarts cleanly without file corruption`() = runTest {
        val fullPayload = ByteArray(2048) { (it % 61).toByte() }
        val stalePartial = ByteArray(512) { 0x7F }

        val videoUrl = mockServer.url("/media/no_range_restart.mp4").toString()
        val (info, quality) = buildSampleVideo(videoUrl, title = "No Range Restart", size = fullPayload.size.toLong())

        val downloadId = engine.startNewDownload(info, quality).getOrThrow()
        val entity = downloadRepository.getDownload(downloadId)!!
        val partialFile = storageHelper.createUniquePartialFile(downloadId, entity.fileName)
        partialFile.writeBytes(stalePartial)

        engine.pauseDownload(downloadId)

        // Server returns 200 full body instead of 206 Partial Content
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "video/mp4")
                .setHeader("Content-Length", fullPayload.size.toString())
                .setBody(Buffer().write(fullPayload))
        )

        engine.resumeDownload(downloadId)
        val outcome = engine.executeDownload(downloadId)
        assertEquals(DownloadExecutionOutcome.COMPLETED, outcome)

        val completed = downloadRepository.getDownload(downloadId)!!
        val finalBytes = File(completed.localFilePath!!).readBytes()
        assertArrayEquals(fullPayload, finalBytes)
        assertFalse(completed.supportsRange)
    }

    @Test
    fun `queue respects concurrency cap and restores pending items after restart`() = runTest {
        settingsRepository.updateSettings { it.copy(simultaneousDownloads = 1) }

        val (info1, q1) = buildSampleVideo(mockServer.url("/media/q1.mp4").toString(), title = "First Queued")
        val (info2, q2) = buildSampleVideo(mockServer.url("/media/q2.mp4").toString(), title = "Second Queued")

        val id1 = engine.startNewDownload(info1, q1).getOrThrow()
        val id2 = engine.startNewDownload(info2, q2).getOrThrow()

        // Only first download should be dispatched immediately due to concurrency = 1
        assertEquals(listOf(id1), fakeScheduler.enqueuedIds)

        val queueItems = downloadRepository.getPendingQueueItems()
        assertEquals(2, queueItems.size)
        assertEquals("ACTIVE", queueItems.first { it.downloadId == id1 }.queueState)
        assertEquals("PENDING", queueItems.first { it.downloadId == id2 }.queueState)

        // Simulate app restart when id1 was mid-download
        downloadRepository.updateStatus(id1, DownloadStatus.DOWNLOADING, null)
        fakeScheduler.enqueuedIds.clear()

        engine.restorePendingDownloadsOnStartup()
        assertEquals(DownloadStatus.QUEUED, downloadRepository.getDownload(id1)?.status)
        assertEquals(listOf(id1), fakeScheduler.enqueuedIds)
    }

    @Test
    fun `cancel download removes partial file and database entry`() = runTest {
        val videoUrl = mockServer.url("/media/cancel_me.mp4").toString()
        val (info, quality) = buildSampleVideo(videoUrl, title = "Cancel Test", size = 4096L)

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
        val (info, quality) = buildSampleVideo(videoUrl, title = "Server Error Video", size = 1024L)

        val downloadId = engine.startNewDownload(info, quality).getOrThrow()
        val outcome = engine.executeDownload(downloadId)
        assertEquals(DownloadExecutionOutcome.RETRYABLE_FAILURE, outcome)

        val failedEntity = downloadRepository.getDownload(downloadId)!!
        assertEquals(DownloadStatus.FAILED, failedEntity.status)
        assertTrue(failedEntity.errorMessage?.contains("500") == true)
    }

    @Test
    fun `completed view model filters by search query and sorts correctly`() = runTest {
        @Suppress("OPT_IN_USAGE")
        kotlinx.coroutines.Dispatchers.setMain(kotlinx.coroutines.Dispatchers.Unconfined)
        try {
            videoLibraryRepository.upsertVideo(
                VideoEntity(
                    id = "v1",
                    downloadId = "d1",
                    title = "Alpha Nature",
                    fileName = "alpha_nature.mp4",
                    resolution = "1080p",
                    format = "MP4",
                    fileSizeBytes = 5000L,
                    localFileUri = "content://media/1",
                    sourceName = "NatureHost",
                    completedAt = 100L,
                )
            )
            videoLibraryRepository.upsertVideo(
                VideoEntity(
                    id = "v2",
                    downloadId = "d2",
                    title = "Beta City Drone",
                    fileName = "beta_city.mp4",
                    resolution = "720p",
                    format = "MP4",
                    fileSizeBytes = 9000L,
                    localFileUri = "content://media/2",
                    sourceName = "DroneHost",
                    completedAt = 200L,
                )
            )

            val viewModel = CompletedViewModel(videoLibraryRepository, downloadRepository, storageHelper)

            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                // Default DATE_DESC: Beta (200) before Alpha (100)
                val initial = kotlinx.coroutines.withTimeout(3000) {
                    viewModel.uiState.first { it.videos.size == 2 }
                }
                assertEquals("v2", initial.videos.first().id)

                // Sort by NAME_ASC: Alpha before Beta
                viewModel.setSortOption(VideoSortOption.NAME_ASC)
                val sortedByName = kotlinx.coroutines.withTimeout(3000) {
                    viewModel.uiState.first { it.sortOption == VideoSortOption.NAME_ASC && it.videos.size == 2 }
                }
                assertEquals("v1", sortedByName.videos.first().id)

                // Search filters down to matching item
                viewModel.setSearchQuery("Drone")
                val filtered = kotlinx.coroutines.withTimeout(3000) {
                    viewModel.uiState.first { it.searchQuery == "Drone" && it.videos.size == 1 }
                }
                assertEquals("v2", filtered.videos.first().id)
            }
        } finally {
            @Suppress("OPT_IN_USAGE")
            kotlinx.coroutines.Dispatchers.resetMain()
        }
    }
}
