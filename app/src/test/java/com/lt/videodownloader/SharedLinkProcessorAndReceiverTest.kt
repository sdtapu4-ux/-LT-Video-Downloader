package com.lt.videodownloader

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.lt.videodownloader.core.NetworkSecurityValidator
import com.lt.videodownloader.core.SafeHttpExecutor
import com.lt.videodownloader.core.UrlValidationResult
import com.lt.videodownloader.domain.model.SharedLinkState
import com.lt.videodownloader.domain.model.SourceSupportStatus
import com.lt.videodownloader.domain.share.SharedLinkProcessor
import com.lt.videodownloader.domain.share.SharedLinkReceiver
import com.lt.videodownloader.source.AuthorizedWebsiteAdapter
import com.lt.videodownloader.source.DirectMediaAdapter
import com.lt.videodownloader.source.OfficialApiAdapter
import com.lt.videodownloader.source.UnsupportedSourceAdapter
import com.lt.videodownloader.source.VideoSourceRegistry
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

    private lateinit var mockServer: MockWebServer
    private lateinit var testSecurityValidator: NetworkSecurityValidator
    private lateinit var productionSecurityValidator: NetworkSecurityValidator
    private lateinit var processor: SharedLinkProcessor
    private lateinit var registry: VideoSourceRegistry

    @Before
    fun setUp() {
        mockServer = MockWebServer()
        mockServer.start()

        productionSecurityValidator = NetworkSecurityValidator(allowLoopbackForTesting = false)
        testSecurityValidator = NetworkSecurityValidator(allowLoopbackForTesting = true)
        val executor = SafeHttpExecutor(testSecurityValidator)

        val direct = DirectMediaAdapter(executor)
        val officialApi = OfficialApiAdapter(executor, testSecurityValidator)
        val website = AuthorizedWebsiteAdapter(executor, testSecurityValidator, direct)
        val unsupported = UnsupportedSourceAdapter()

        registry = VideoSourceRegistry(direct, officialApi, website, unsupported)
        processor = SharedLinkProcessor(testSecurityValidator, registry)
    }

    @After
    fun tearDown() {
        mockServer.shutdown()
    }

    @Test
    fun `app name matches LT Video Downloader`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("LT Video Downloader", context.getString(R.string.app_name))
    }

    @Test
    fun `receiver extracts ACTION_SEND and prevents duplicate and history replay`() {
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
    fun `youtube urls are recognized and restricted cleanly`() = runTest {
        val state = processor.processSharedInput("Check out https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        assertTrue(state is SharedLinkState.Restricted)
        val restricted = state as SharedLinkState.Restricted
        assertEquals("YouTube", restricted.videoInfo.sourceName)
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
}
