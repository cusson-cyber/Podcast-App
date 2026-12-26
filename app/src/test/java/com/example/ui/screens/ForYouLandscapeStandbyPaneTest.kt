package com.example.ui.screens

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w960dp-h600dp")
class ForYouLandscapeStandbyPaneTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var userPrefs: UserPreferencesRepository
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
        userPrefs = UserPreferencesRepository(app)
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

    private fun sampleEpisode(id: String = "ep_land_1") = PodcastEpisode(
        id = id,
        title = "Episódio Preservado",
        description = "Descrição curta",
        creatorName = "LydraCast Show",
        creatorAvatar = "",
        topic = "Tecnologia",
        audioUrl = "https://example.com/land.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "25:00",
        fullDurationMs = 1_500_000L,
        cutDuration = "25:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null
    )

    @Test
    fun standbyPane_lightMode_displaysPreservedEpisodeAndReturnButton() {
        verifyStandbyPaneWithEpisode(AppTheme.LIGHT)
    }

    @Test
    fun standbyPane_darkMode_displaysPreservedEpisodeAndReturnButton() {
        verifyStandbyPaneWithEpisode(AppTheme.DARK)
    }

    private fun verifyStandbyPaneWithEpisode(theme: AppTheme) {
        currentAppTheme = theme
        var returned = 0
        composeRule.setContent {
            MyApplicationTheme {
                ForYouLandscapeStandbyPane(
                    preservedEpisode = sampleEpisode(),
                    isCompactHeight = false,
                    onReturnToPlayer = { returned++ }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("foryou_landscape_standby_pane").assertIsDisplayed()
        composeRule.onNodeWithText("PLAYER PRINCIPAL PAUSADO").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("Episódio Preservado").fetchSemanticsNodes().isNotEmpty()
        )
        composeRule.onNodeWithText("LydraCast Show").assertIsDisplayed()
        val btnBounds = composeRule.onNodeWithTag("foryou_standby_return_to_player_btn")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue((btnBounds.bottom - btnBounds.top) >= 48.dp)
        composeRule.onNodeWithTag("foryou_standby_return_to_player_btn").performClick()
        assertEquals(1, returned)
    }

    @Test
    fun standbyPane_withoutEpisode_showsModeLabelAndExploreCta() {
        currentAppTheme = AppTheme.DARK
        var returned = 0
        composeRule.setContent {
            MyApplicationTheme {
                ForYouLandscapeStandbyPane(
                    preservedEpisode = null,
                    isCompactHeight = true,
                    onReturnToPlayer = { returned++ }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("MODO PARA VOCÊ").assertIsDisplayed()
        composeRule.onNodeWithText("Explorar Podcasts").assertIsDisplayed()
        composeRule.onNodeWithTag("foryou_standby_return_to_player_btn").performClick()
        assertEquals(1, returned)
    }

    @Test
    fun landscapeSplitMode_enteringForYouReplacesRightPlayerAndPreservesEpisode() {
        currentAppTheme = AppTheme.DARK
        val ep = sampleEpisode("ep_keep_1")
        PlaybackManager.restoreSessionIfIdle(app, ep, positionMs = 45_000L)
        val store = ViewModelStore().also { storesToClear.add(it) }
        val viewModel = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[CastViewModel::class.java]

        composeRule.setContent {
            MyApplicationTheme {
                MainCastFlowApp(
                    viewModel = viewModel,
                    initialTab = "podcasts",
                    userPreferencesRepository = userPrefs
                )
            }
        }
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("rail_tab_feed").fetchSemanticsNodes().isNotEmpty()
        }

        // Entering For You replaces right-pane PlayerScreen with standby pane and preserves episode
        composeRule.onNodeWithTag("rail_tab_feed").performClick()
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("foryou_landscape_standby_pane").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("foryou_landscape_standby_pane").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithText("Episódio Preservado").fetchSemanticsNodes().isNotEmpty()
        )
        assertNotNull(viewModel.activeEpisode.value)
        assertEquals(ep.id, viewModel.activeEpisode.value?.id)
        assertFalse(PlaybackManager.isPlaying.value)

        // Returning to player restores right pane cleanly with preserved episode intact
        composeRule.onNodeWithTag("foryou_standby_return_to_player_btn").performClick()
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("foryou_landscape_standby_pane").fetchSemanticsNodes().isEmpty()
        }
        assertEquals(ep.id, viewModel.activeEpisode.value?.id)
    }
}
