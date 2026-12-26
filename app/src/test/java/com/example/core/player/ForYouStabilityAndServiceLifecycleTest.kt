package com.example.core.player

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.feature.foryou.ForYouScreen
import com.example.feature.foryou.PodcastRecommendation
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class ForYouStabilityAndServiceLifecycleTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private val storesToClear = mutableListOf<ViewModelStore>()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        if (FirebaseApp.getApps(app).isEmpty()) {
            FirebaseApp.initializeApp(
                app,
                FirebaseOptions.Builder()
                    .setApplicationId("1:123456789012:android:test")
                    .setApiKey("test-api-key")
                    .setProjectId("test-project")
                    .build()
            )
        }
        runBlocking {
            val prefs = UserPreferencesRepository(app)
            prefs.updateDataSaverEnabled(true)
            prefs.saveForYouSelectedCategory("Todos")
        }
    }

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
        storesToClear.forEach { it.clear() }
        storesToClear.clear()
        PlaybackManager.cancelSleepTimer()
        PlaybackManager.stopPlayback(app)
        PlaybackManager.resetForTest()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun createViewModel(): CastViewModel {
        val store = ViewModelStore().also { storesToClear.add(it) }
        return ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[CastViewModel::class.java]
    }

    @Test
    fun `service onDestroy preserves active session episode and handles rapid ForYou sheet switching without crash`() {
        val ep = PodcastEpisode(
            id = "srv_active_1",
            title = "Episódio Estável",
            description = "Descrição completa para folha.",
            creatorName = "Canal Estável",
            creatorAvatar = "",
            topic = "Tecnologia & Inovação",
            audioUrl = "https://example.com/srv.mp3",
            cutStartMs = 0L,
            cutEndMs = 0L,
            fullDuration = "10:00",
            fullDurationMs = 600_000L,
            cutDuration = "10:00",
            youtubeUrl = "",
            likesCount = 0,
            sharesCount = 0,
            tipsCount = 0,
            summaryText = null
        )
        PlaybackManager.restoreSessionIfIdle(app, ep, positionMs = 30_000L)
        shadowOf(Looper.getMainLooper()).idle()

        val controller = Robolectric.buildService(PodcastPlaybackService::class.java)
        controller.create().get()
        shadowOf(Looper.getMainLooper()).idle()
        controller.destroy()
        shadowOf(Looper.getMainLooper()).idle()

        // Active restored episode state must survive an out-of-order service destruction
        assertNotNull(PlaybackManager.activeEpisodeState.value)

        // Now verify ForYou description sheet opens and recovers cleanly when switching categories
        currentAppTheme = AppTheme.DARK
        val viewModel = createViewModel()
        val recs = listOf(
            PodcastRecommendation(
                id = "fy_s1",
                title = "Card Estável Um",
                author = "Autor Um",
                category = "Tecnologia & Inovação",
                theme = "Tecnologia & Inovação",
                lang = "pt",
                region = "PT",
                audio = "https://example.com/1.mp3",
                imageUrl = "",
                description = "Descrição detalhada 1",
                fullDurationMs = 600_000L
            ),
            PodcastRecommendation(
                id = "fy_s2",
                title = "Card Estável Dois",
                author = "Autor Dois",
                category = "Finanças",
                theme = "Finanças",
                lang = "pt",
                region = "PT",
                audio = "https://example.com/2.mp3",
                imageUrl = "",
                description = "Descrição detalhada 2",
                fullDurationMs = 600_000L
            )
        )
        viewModel.setTestRecommendations(recs)

        composeRule.setContent {
            MyApplicationTheme {
                ForYouScreen(
                    viewModel = viewModel,
                    activeTab = "feed",
                    onOpenFullPlayer = {},
                    onNavigateToPodcast = {}
                )
            }
        }

        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("Card Estável Um").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Card Estável Um").performClick()
        shadowOf(Looper.getMainLooper()).idle()

        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("foryou_description_play_pause_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("foryou_description_play_pause_btn").assertIsDisplayed()

        // Rapid category switch while UI is active
        viewModel.updateSelectedCategory("Finanças")
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("Card Estável Dois").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Card Estável Dois").assertIsDisplayed()

        PlaybackManager.stopPlayback(app)
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(PlaybackManager.activeEpisodeState.value)
    }
}
