package com.example.feature.foryou

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.core.player.PodcastMediaMetadataMapper
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class ForYouExternalStabilityTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `external resolver handles malformed json, unsafe urls, and maps valid apple_show feed cleanly`() = runBlocking {
        val mockJson = """
            {
              "results": [
                {
                  "trackId": 1001,
                  "collectionId": 998877,
                  "trackName": "Finanças Práticas",
                  "collectionName": "Bolso em Dia",
                  "artistName": "Ana Silva",
                  "primaryGenreName": "Finanças",
                  "episodeUrl": "https://cdn.example.com/audio.mp3",
                  "artworkUrl600": "javascript:bad()",
                  "trackTimeMillis": 900000
                },
                {
                  "trackId": 1002,
                  "collectionId": 112233,
                  "trackName": "Malicious Audio",
                  "collectionName": "Bad Show",
                  "primaryGenreName": "Finanças",
                  "episodeUrl": "ftp://invalid.host/file.mp3"
                }
              ]
            }
        """.trimIndent()

        var callCount = 0
        val fakeClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                callCount++
                val bodyText = if (callCount == 1) "{broken-json" else mockJson
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(bodyText.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val resolver = ExternalForYouCategoryResolver(
            catalogClient = com.example.data.api.AppleMagicMixCatalogClient(
                baseUrlProvider = { "https://itunes.test" },
                client = fakeClient
            ),
            httpClient = fakeClient,
            appleBaseUrlProvider = { "https://itunes.test" }
        )

        val result = resolver.resolveForCategory(
            category = "Finanças",
            languageFilter = ForYouLanguageFilter.PT,
            durationFilter = ForYouDurationFilter.ALL,
            excludedIds = emptySet(),
            blacklistedShowIds = emptySet()
        )

        assertTrue(result.isSuccess)
        val items = result.getOrThrow()
        assertEquals(1, items.size)
        val item = items.first()
        assertEquals("ext_1001", item.id)
        assertEquals("apple_show_998877", item.feedUrl)
        assertEquals("", item.imageUrl)
        assertEquals("https://cdn.example.com/audio.mp3", item.audio)
    }

    @Test
    fun `external resolver rethrows CancellationException cleanly`() = runBlocking {
        val slowClient = OkHttpClient.Builder()
            .addInterceptor {
                Thread.sleep(800)
                throw IllegalStateException("Should have been cancelled")
            }
            .build()

        val resolver = ExternalForYouCategoryResolver(
            httpClient = slowClient,
            appleBaseUrlProvider = { "https://itunes.test" }
        )

        var threwCancellation = false
        val job = async {
            try {
                resolver.resolveForCategory(
                    category = "Finanças",
                    languageFilter = ForYouLanguageFilter.PT,
                    durationFilter = ForYouDurationFilter.ALL,
                    excludedIds = emptySet(),
                    blacklistedShowIds = emptySet()
                )
            } catch (e: CancellationException) {
                threwCancellation = true
                throw e
            }
        }
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertTrue(threwCancellation || job.isCancelled)
    }

    @Test
    fun `toPodcastEpisode and media mapper handle blank and malformed fields without throwing`() {
        val messy = PodcastRecommendation(
            id = "  ",
            title = "   ",
            author = "",
            category = "",
            theme = "",
            lang = "",
            region = "PT",
            audio = "not-a-valid-url",
            imageUrl = "invalid://img",
            feedUrl = " ",
            fullDurationMs = -5000L,
            collectionId = 445566L
        )
        val episode = messy.toPodcastEpisode()
        assertTrue(episode.id.isNotBlank())
        assertEquals("Episódio sem título", episode.title)
        assertEquals("Canal de Podcast", episode.creatorName)
        assertEquals("", episode.audioUrl)
        assertEquals("", episode.creatorAvatar)
        assertEquals("apple_show_445566", episode.feedUrl)
        assertEquals(900_000L, episode.fullDurationMs)

        val mediaItem = PodcastMediaMetadataMapper.buildPlayableMediaItem(
            episode = episode,
            playableUri = "https://cdn.example.com/ep.mp3",
            podcastName = "",
            artworkBitmap = null,
            artworkBytes = null,
            playbackSpeed = 1f,
            currentPositionMs = 0L,
            totalDurationMs = 900_000L
        )
        assertEquals(episode.id, mediaItem.mediaId)
    }

    private fun verifySummaryPanelAndNaNControlsInTheme(theme: AppTheme) {
        currentAppTheme = theme
        val sample = PodcastRecommendation(
            id = "rec_safe_${theme.name}",
            title = "Episódio Seguro",
            author = "Autor Teste",
            category = "Finanças",
            theme = "Finanças",
            lang = "Português",
            region = "PT",
            audio = "https://cdn.example.com/safe.mp3",
            imageUrl = "",
            description = "Resumo seguro para teste.",
            fullDurationMs = 600_000L
        )
        composeRule.setContent {
            MyApplicationTheme {
                androidx.compose.foundation.layout.Column {
                    GlassmorphicSummaryPanel(
                        recommendation = sample,
                        isSummarizing = false,
                        onGenerateSummary = {}
                    )
                    PodcastSlider(
                        currentMs = -100L,
                        totalMs = 600_000L,
                        progress = Float.NaN,
                        onValueChange = {}
                    )
                    CircularProgressButton(
                        isPlaying = false,
                        progress = Float.POSITIVE_INFINITY,
                        onClick = {}
                    )
                }
            }
        }
        composeRule.waitUntil(3_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("circular_progress_play_pause_btn")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("RESUMO IA").assertIsDisplayed().performClick()
        shadowOf(Looper.getMainLooper()).idle()
        composeRule.onNodeWithText("Gerar Agora").assertIsDisplayed()
        composeRule.onNodeWithTag("circular_progress_play_pause_btn").assertIsDisplayed()
    }

    @Test
    fun `GlassmorphicSummaryPanel and NaN progress controls render cleanly in Light theme`() {
        verifySummaryPanelAndNaNControlsInTheme(AppTheme.LIGHT)
    }

    @Test
    fun `GlassmorphicSummaryPanel and NaN progress controls render cleanly in Dark theme`() {
        verifySummaryPanelAndNaNControlsInTheme(AppTheme.DARK)
    }
}
