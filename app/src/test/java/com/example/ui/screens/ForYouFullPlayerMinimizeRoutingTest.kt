package com.example.ui.screens

import android.app.Application
import android.os.Looper
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.feature.foryou.PodcastRecommendation
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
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
class ForYouFullPlayerMinimizeRoutingTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var userPrefs: UserPreferencesRepository
    private var activeStore: androidx.lifecycle.ViewModelStore? = null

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
        userPrefs = UserPreferencesRepository(app)
        runBlocking {
            userPrefs.updateDataSaverEnabled(true)
            userPrefs.saveLastActiveTab("feed")
        }
    }

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
        activeStore?.clear()
        activeStore = null
        PlaybackManager.cancelSleepTimer()
        PlaybackManager.stopPlayback(app)
        PlaybackManager.resetForTest()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun sampleEpisode(id: String = "fy_ep_1") = PodcastEpisode(
        id = id,
        title = "Episódio Para Você $id",
        description = "Descrição de teste",
        creatorName = "Canal Teste",
        creatorAvatar = "",
        topic = "Tecnologia",
        audioUrl = "https://example.com/$id.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "12:00",
        fullDurationMs = 720_000L,
        cutDuration = "12:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null
    )

    private fun sampleRecommendation(id: String = "fy_ep_1") = PodcastRecommendation(
        id = id,
        title = "Episódio Para Você $id",
        author = "Canal Teste",
        category = "Tecnologia",
        theme = "IA",
        lang = "pt",
        region = "Portugal",
        audio = "https://example.com/$id.mp3",
        imageUrl = "",
        description = "Descrição de teste",
        fullDurationMs = 720_000L
    )

    private fun waitForTagDisplayed(tag: String) {
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(tag).assertIsDisplayed()
    }

    private fun waitForTagGone(tag: String) {
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun `promoteForYouEpisode keeps loaded ExoPlayer session uninterrupted without resetting MediaItem`() {
        val ep = sampleEpisode("fy_seamless_1")
        val player = PlaybackManager.getOrCreateExoPlayer(app)

        PlaybackManager.playForYouPreview(app, ep)
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            player.mediaItemCount > 0 &&
                player.currentMediaItem?.mediaId == ep.id &&
                player.playbackState != Player.STATE_IDLE
        }

        val mediaItemBeforePromote = player.currentMediaItem
        assertNotNull(mediaItemBeforePromote)
        assertTrue(PlaybackManager.isForYouPreview.value)

        PlaybackManager.promoteForYouEpisode(app, ep, forceFull = true)
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(PlaybackManager.isForYouPreview.value)
        assertEquals(ep.id, PlaybackManager.mainActiveEpisode.value?.id)
        assertTrue(PlaybackManager.isPlayingFullEpisode.value)
        assertSame(mediaItemBeforePromote, player.currentMediaItem)
        assertEquals(ep.id, player.currentMediaItem?.mediaId)
        assertTrue(player.playbackState != Player.STATE_IDLE)
    }

    @Test
    fun `minimizing FullScreenPlayer opened from ForYou routes to Filters tab in Light theme`() {
        verifyMinimizeFromForYouRoutesToFilters(AppTheme.LIGHT, useSystemBack = false)
    }

    @Test
    fun `system Back on FullScreenPlayer opened from ForYou routes to Filters tab in Dark theme`() {
        verifyMinimizeFromForYouRoutesToFilters(AppTheme.DARK, useSystemBack = true)
    }

    @Test
    fun `minimizing FullScreenPlayer opened from Podcasts tab returns to Podcasts tab`() {
        currentAppTheme = AppTheme.LIGHT
        val store = androidx.lifecycle.ViewModelStore().also { activeStore = it }
        val viewModel = androidx.lifecycle.ViewModelProvider(
            store,
            androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[CastViewModel::class.java]
        val ep = sampleEpisode("main_ep_1")
        PlaybackManager.restoreSessionIfIdle(app, ep, positionMs = 30_000L)

        composeRule.setContent {
            MyApplicationTheme {
                MainCastFlowApp(
                    viewModel = viewModel,
                    initialTab = "podcasts",
                    userPreferencesRepository = userPrefs
                )
            }
        }

        waitForTagDisplayed("mini_player")
        composeRule.onNodeWithTag("bottom_tab_podcasts").assertIsSelected()

        // Open FullScreenPlayer via MiniPlayer info area
        composeRule.onNodeWithTag("mini_player_info").performClick()
        waitForTagDisplayed("player_minimize_button")
        waitForTagGone("mini_player")

        // Minimizing returns cleanly to Podcasts
        composeRule.onNodeWithTag("player_minimize_button").performClick()
        waitForTagDisplayed("bottom_tab_podcasts")
        waitForTagGone("player_minimize_button")
        composeRule.onNodeWithTag("bottom_tab_podcasts").assertIsSelected()
    }

    private fun verifyMinimizeFromForYouRoutesToFilters(
        theme: AppTheme,
        useSystemBack: Boolean
    ) {
        currentAppTheme = theme
        val store = androidx.lifecycle.ViewModelStore().also { activeStore = it }
        val viewModel = androidx.lifecycle.ViewModelProvider(
            store,
            androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[CastViewModel::class.java]
        val rec = sampleRecommendation("fy_route_${theme.name}")
        val recs = listOf(
            rec,
            sampleRecommendation("fy_route_${theme.name}_2"),
            sampleRecommendation("fy_route_${theme.name}_3")
        )
        viewModel.setTestRecommendations(recs)

        var backDispatcher: androidx.activity.OnBackPressedDispatcher? = null

        composeRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            MyApplicationTheme {
                MainCastFlowApp(
                    viewModel = viewModel,
                    initialTab = "feed",
                    userPreferencesRepository = userPrefs
                )
            }
        }

        waitForTagDisplayed("foryou_open_full_player_btn")
        composeRule.onNodeWithTag("bottom_tab_feed").assertIsSelected()

        // Open FullScreenPlayer from For You
        composeRule.onNodeWithTag("foryou_open_full_player_btn").performClick()
        waitForTagDisplayed("player_minimize_button")
        waitForTagGone("foryou_open_full_player_btn")

        assertFalse(viewModel.isForYouPreview.value)
        assertEquals(rec.id, viewModel.activeEpisode.value?.id)
        composeRule.onNodeWithTag("player_episode_title").assertTextEquals(rec.title).assertIsDisplayed()

        // Minimize via UI button or system Back
        if (useSystemBack) {
            composeRule.runOnUiThread { backDispatcher?.onBackPressed() }
        } else {
            composeRule.onNodeWithTag("player_minimize_button").performClick()
        }

        // Lands on Filtros / Biblioteca tab with MiniPlayer visible & active
        waitForTagDisplayed("mini_player")
        waitForTagGone("player_minimize_button")
        composeRule.onNodeWithTag("bottom_tab_filters").assertIsSelected()
        assertFalse(viewModel.isForYouPreview.value)
        assertEquals(rec.id, viewModel.activeEpisode.value?.id)
    }
}
