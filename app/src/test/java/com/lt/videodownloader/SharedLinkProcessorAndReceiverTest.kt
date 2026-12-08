package com.lt.videodownloader

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.lt.videodownloader.core.NetworkSecurityValidator
import com.lt.videodownloader.core.SafeHttpExecutor
import com.lt.videodownloader.core.UrlValidationResult
import com.lt.videodownloader.data.local.AppDatabase
import com.lt.videodownloader.data.local.SettingsDataStore
import com.lt.videodownloader.data.repository.SharedLinkRepository
import com.lt.videodownloader.domain.model.AppSettings
import com.lt.videodownloader.domain.model.SharedLinkState
import com.lt.videodownloader.domain.model.SourceSupportStatus
import com.lt.videodownloader.domain.share.SharedLinkProcessor
import com.lt.videodownloader.domain.share.SharedLinkReceiver
import com.lt.videodownloader.source.AuthorizedWebsiteAdapter
import com.lt.videodownloader.source.DirectMediaAdapter
import com.lt.videodownloader.source.OfficialApiAdapter
import com.lt.videodownloader.source.RestrictedSourceAdapter
import com.lt.videodownloader.source.SourceAdapterRegistry
import com.lt.videodownloader.source.SourceCategory
import com.lt.videodownloader.source.SourceDetectionManager
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SharedLinkProcessorAndReceiverTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var mockServer: MockWebServer
    private lateinit var testSecurityValidator: NetworkSecurityValidator
    private lateinit var productionSecurityValidator: NetworkSecurityValidator
    private lateinit var processor: SharedLinkProcessor
    private lateinit var detectionManager: SourceDetectionManager
    private lateinit var registry: SourceAdapterRegistry

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        mockServer = MockWebServer()
        mockServer.start()

        productionSecurityValidator = NetworkSecurityValidator(allowLoopbackForTesting = false)
        testSecurityValidator = NetworkSecurityValidator(allowLoopbackForTesting = true)
        val executor = SafeHttpExecutor(testSecurityValidator)

        val direct = DirectMediaAdapter(executor)
        val officialApi = OfficialApiAdapter(executor, testSecurityValidator)
        val website = AuthorizedWebsiteAdapter(executor, testSecurityValidator, direct)
        val restricted = RestrictedSourceAdapter(
            httpExecutor = executor,
            youtubeOEmbedEndpoint = mockServer.url("/oembed").toString(),
        )

        registry = SourceAdapterRegistry(direct, officialApi, website, restricted, executor)
        detectionManager = SourceDetectionManager(registry)
        processor = SharedLinkProcessor(testSecurityValidator, detectionManager)
    }

    @After
    fun tearDown() {
        mockServer.shutdown()
        database.close()
    }

    @Test
    fun `app name matches LT Video Downloader`() {
        assertEquals("LT Video Downloader", context.getString(R.string.app_name))
    }

    @Test
    fun `receiver extracts ACTION_SEND, ACTION_SEND_MULTIPLE, ACTION_VIEW and blocks replay`() {
        val receiver = SharedLinkReceiver()
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "Watch this clip https://cdn.example.org/demo_1080p.mp4")
        }

        val first = receiver.extractFromIntent(sendIntent)
        assertNotNull(first)
        assertTrue(first!!.rawText.contains("demo_1080p.mp4"))

        // Same intent instance should not be processed twice
        assertNull(receiver.extractFromIntent(sendIntent))

        // History flag intent must be ignored
        val historyIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "https://cdn.example.org/old.mp4")
            addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)
        }
        assertNull(receiver.extractFromIntent(historyIntent))

        // ACTION_SEND_MULTIPLE works
        val multiIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "text/plain"
            putStringArrayListExtra(Intent.EXTRA_TEXT, arrayListOf("https://cdn.example.org/multi_clip.mp4"))
        }
        val multi = receiver.extractFromIntent(multiIntent)
        assertNotNull(multi)
        assertEquals("https://cdn.example.org/multi_clip.mp4", multi!!.rawText)

        // ACTION_VIEW URL intent works
        val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://cdn.example.org/clip.mp4"))
        val viewed = receiver.extractFromIntent(viewIntent)
        assertNotNull(viewed)
        assertEquals("https://cdn.example.org/clip.mp4", viewed!!.rawText)
    }

    @Test
    fun `production validator blocks private networks and invalid schemes`() {
        assertTrue(
            productionSecurityValidator.validateAndNormalize("file:///etc/passwd") is UrlValidationResult.Invalid
        )
        assertTrue(
            productionSecurityValidator.validateAndNormalize("javascript:alert(1)") is UrlValidationResult.Invalid
        )
        val loopback = productionSecurityValidator.validateAndNormalize("http://127.0.0.1/video.mp4")
        assertTrue(loopback is UrlValidationResult.Invalid && loopback.isPrivateNetworkBlocked)

        val metadata = productionSecurityValidator.validateAndNormalize("http://169.254.169.254/latest/meta-data")
        assertTrue(metadata is UrlValidationResult.Invalid && metadata.isPrivateNetworkBlocked)

        val lan = productionSecurityValidator.validateAndNormalize("https://192.168.1.50/movie.mp4")
        assertTrue(lan is UrlValidationResult.Invalid && lan.isPrivateNetworkBlocked)

        val publicHttps = productionSecurityValidator.validateAndNormalize("https://media.example.org/sample.mp4")
        assertTrue(publicHttps is UrlValidationResult.Valid)
    }

    @Test
    fun `youtube urls fetch permitted oEmbed info and explain download restriction`() = runTest {
        val oEmbedThumb = mockServer.url("/thumb/dQw4w9WgXcQ.jpg").toString()
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(
                    """
                    {
                      "title": "Public Creative Commons Showcase",
                      "author_name": "LT Channel",
                      "thumbnail_url": "$oEmbedThumb"
                    }
                    """.trimIndent()
                )
        )

        val ytUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
        assertEquals(SourceCategory.RESTRICTED_SOURCE, detectionManager.detectCategory(ytUrl))

        val state = processor.processSharedInput("Check out $ytUrl")
        assertTrue(state is SharedLinkState.Restricted)
        val restricted = state as SharedLinkState.Restricted
        assertTrue(restricted.videoInfo.sourceName.startsWith("YouTube"))
        assertEquals("Public Creative Commons Showcase", restricted.videoInfo.title)
        assertEquals(oEmbedThumb, restricted.videoInfo.thumbnailUrl)
        assertEquals(SourceSupportStatus.RESTRICTED_YOUTUBE, restricted.videoInfo.supportStatus)
        assertFalse(restricted.videoInfo.isDownloadable)
        assertTrue(restricted.videoInfo.qualities.isEmpty())
    }

    @Test
    fun `direct media endpoint returns authorized qualities`() = runTest {
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "video/mp4")
                .setHeader("Content-Length", "1048576")
                .setHeader("Accept-Ranges", "bytes")
        )

        val url = mockServer.url("/videos/ocean_1080p.mp4").toString()
        val state = processor.processSharedInput("Shared video: $url")

        assertTrue(state is SharedLinkState.Ready)
        val ready = state as SharedLinkState.Ready
        assertEquals("DirectMediaAdapter", ready.videoInfo.adapterType)
        assertTrue(ready.videoInfo.isDownloadable)
        assertEquals(1, ready.videoInfo.qualities.size)
        assertEquals("1080p Full HD", ready.videoInfo.qualities.first().label)
        assertEquals(1048576L, ready.videoInfo.qualities.first().fileSizeBytes)
    }

    @Test
    fun `authorized website detects HTML5 download link and filters protected manifests`() = runTest {
        val mp4Url = mockServer.url("/public/trailer_720.mp4").toString()
        val drmManifestUrl = mockServer.url("/protected/stream.m3u8").toString()
        val html = """
            <html>
              <head>
                <meta property="og:title" content="Open Source Documentary" />
                <meta property="og:video" content="$drmManifestUrl" />
              </head>
              <body>
                <a download href="$mp4Url">Download MP4</a>
              </body>
            </html>
        """.trimIndent()

        // HEAD check from AuthorizedWebsiteAdapter.canHandle
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/html; charset=utf-8")
        )
        // GET HTML page
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/html; charset=utf-8")
                .setBody(html)
        )
        // DirectMediaAdapter probe for mp4Url
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "video/mp4")
                .setHeader("Content-Length", "2097152")
                .setHeader("Accept-Ranges", "bytes")
        )

        val pageUrl = mockServer.url("/watch/doc").toString()
        val state = processor.processSharedInput(pageUrl)

        assertTrue(state is SharedLinkState.Ready)
        val ready = state as SharedLinkState.Ready
        assertEquals("AuthorizedWebsiteAdapter", ready.videoInfo.adapterType)
        assertEquals("Open Source Documentary", ready.videoInfo.title)
        assertEquals(1, ready.videoInfo.qualities.size)
        assertEquals(mp4Url, ready.videoInfo.qualities.first().downloadUrl)
    }

    @Test
    fun `official api endpoint returns multi-quality selection`() = runTest {
        val q720 = mockServer.url("/files/clip_720.mp4").toString()
        val q1080 = mockServer.url("/files/clip_1080.mp4").toString()
        val jsonPayload = """
            {
              "title": "Sample Creative Commons Reel",
              "sourceName": "Authorized Studio API",
              "durationSeconds": 95,
              "downloadable": true,
              "qualities": [
                {"id": "720p", "label": "720p HD", "resolution": "1280x720", "format": "MP4", "url": "$q720", "sizeBytes": 5242880},
                {"id": "1080p", "label": "1080p Full HD", "resolution": "1920x1080", "format": "MP4", "url": "$q1080", "sizeBytes": 12582912}
              ]
            }
        """.trimIndent()

        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "application/json")
                .setBody(jsonPayload)
        )

        val apiUrl = mockServer.url("/api/video/123").toString()
        val state = processor.processSharedInput(apiUrl)

        assertTrue(state is SharedLinkState.Ready)
        val ready = state as SharedLinkState.Ready
        assertEquals("OfficialApiAdapter", ready.videoInfo.adapterType)
        assertEquals("Sample Creative Commons Reel", ready.videoInfo.title)
        assertEquals(2, ready.videoInfo.qualities.size)
        assertEquals("720p HD", ready.selectedQuality?.label)
    }

    @Test
    fun `shared link repository persists pending input and restores across restart`() = runTest {
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "video/mp4")
                .setHeader("Content-Length", "524288")
        )

        val settingsDataStore = SettingsDataStore(context)
        val repo1 = SharedLinkRepository(processor, testSecurityValidator, database.downloadDao(), settingsDataStore)
        val url = mockServer.url("/videos/restore_clip.mp4").toString()

        val initialState = repo1.analyzeSharedText(url)
        assertTrue(initialState is SharedLinkState.Ready)

        // Simulate new process instance using a fresh SharedLinkRepository backed by same DataStore
        val repo2 = SharedLinkRepository(processor, testSecurityValidator, database.downloadDao(), settingsDataStore)
        val restored = repo2.restorePendingSessionIfIdle()
        assertTrue(restored is SharedLinkState.Ready)
        assertEquals(url, (restored as SharedLinkState.Ready).videoInfo.sourceUrl)

        repo2.clearCurrentAnalysis()
        assertNull(repo2.restorePendingSessionIfIdle())
    }

    @Test
    fun `lowEndDeviceMode disables heavy visuals and limits simultaneous downloads to 1`() {
        val standard = AppSettings(
            simultaneousDownloads = 3,
            enable3DEffects = true,
            enableLightingEffects = true,
            lowEndDeviceMode = false,
        )
        assertTrue(standard.effective3DEnabled)
        assertTrue(standard.effectiveLightingEnabled)
        assertTrue(standard.effectiveAnimationsEnabled)
        assertEquals(3, standard.effectiveSimultaneousDownloads)

        val lowEnd = standard.copy(lowEndDeviceMode = true)
        assertFalse(lowEnd.effective3DEnabled)
        assertFalse(lowEnd.effectiveLightingEnabled)
        assertFalse(lowEnd.effectiveAnimationsEnabled)
        assertEquals(1, lowEnd.effectiveSimultaneousDownloads)
    }
}
