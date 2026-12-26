package com.example.feature.foryou

import android.app.Application
import android.os.Looper
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.runBlocking
import org.junit.After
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
class ForYouTabletAndGestureTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private val storesToClear = mutableListOf<ViewModelStore>()

    private val sampleRec = PodcastRecommendation(
        id = "fy_tablet_1",
        title = "Episódio de Teste Tablet",
        author = "Canal Teste",
        category = "Tecnologia & Inovação",
        theme = "Tecnologia & Inovação",
        lang = "pt",
        region = "PT",
        audio = "https://example.com/tablet.mp3",
        imageUrl = "",
        description = "Notas completas do episódio de teste.",
        fullDurationMs = 900_000L
    )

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
        )[CastViewModel::class.java].also {
            it.setTestRecommendations(listOf(sampleRec))
        }
    }

    @Test
    fun `vertical drag over artwork does not open episode notes while title tap still works`() {
        currentAppTheme = AppTheme.LIGHT
        val viewModel = createViewModel()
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
            composeRule.onAllNodesWithTag("foryou_artwork_card").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("foryou_artwork_card").performTouchInput {
            swipe(
                start = Offset(center.x, bottom * 0.8f),
                end = Offset(center.x, top + 10f),
                durationMillis = 250
            )
        }
        shadowOf(Looper.getMainLooper()).idle()
        composeRule.waitForIdle()

        assertTrue(
            "Swiping up over artwork must NOT open episode notes",
            composeRule.onAllNodesWithTag("foryou_description_play_pause_btn").fetchSemanticsNodes().isEmpty()
        )

        composeRule.onNodeWithText("Episódio de Teste Tablet").performClick()
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("foryou_description_play_pause_btn").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("foryou_description_play_pause_btn").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w800dp-h1280dp-xhdpi")
    fun `tablet portrait keeps bottom controls box visible and within viewport`() {
        currentAppTheme = AppTheme.LIGHT
        val viewModel = createViewModel()
        composeRule.setContent {
            MyApplicationTheme {
                Box(modifier = Modifier.size(width = 800.dp, height = 1156.dp)) {
                    ForYouScreen(
                        viewModel = viewModel,
                        activeTab = "feed",
                        onOpenFullPlayer = {},
                        onNavigateToPodcast = {},
                        inSplitMode = false
                    )
                }
            }
        }

        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("foryou_bottom_controls_box").fetchSemanticsNodes().isNotEmpty()
        }

        val controlsBounds = composeRule.onNodeWithTag("foryou_bottom_controls_box").getUnclippedBoundsInRoot()
        assertTrue("Bottom controls must remain inside 1156dp height (bottom=${controlsBounds.bottom})", controlsBounds.bottom <= 1156.dp)
        composeRule.onNodeWithTag("circular_progress_play_pause_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("foryou_transcript_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("foryou_chapters_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("foryou_share_btn").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1024dp-h600dp-mdpi")
    fun `tablet landscape split pane keeps bottom controls accessible in dark theme`() {
        currentAppTheme = AppTheme.DARK
        val viewModel = createViewModel()
        composeRule.setContent {
            MyApplicationTheme {
                Box(modifier = Modifier.size(width = 412.dp, height = 600.dp)) {
                    ForYouScreen(
                        viewModel = viewModel,
                        activeTab = "feed",
                        onOpenFullPlayer = {},
                        onNavigateToPodcast = {},
                        inSplitMode = true
                    )
                }
            }
        }

        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("Episódio de Teste Tablet").fetchSemanticsNodes().isNotEmpty()
        }

        val controlsBounds = composeRule.onNodeWithTag("foryou_bottom_controls_box").getUnclippedBoundsInRoot()
        assertTrue("Split-pane controls must remain inside 600dp height (bottom=${controlsBounds.bottom})", controlsBounds.bottom <= 600.dp)
        composeRule.onNodeWithTag("foryou_bottom_controls_box").assertIsDisplayed()
        composeRule.onNodeWithTag("circular_progress_play_pause_btn").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w915dp-h412dp-xhdpi")
    fun `compact landscape pins bottom controls box inside viewport`() {
        currentAppTheme = AppTheme.DARK
        val viewModel = createViewModel()
        composeRule.setContent {
            MyApplicationTheme {
                Box(modifier = Modifier.size(width = 420.dp, height = 412.dp)) {
                    ForYouScreen(
                        viewModel = viewModel,
                        activeTab = "feed",
                        onOpenFullPlayer = {},
                        onNavigateToPodcast = {},
                        inSplitMode = true
                    )
                }
            }
        }

        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("foryou_bottom_controls_box").fetchSemanticsNodes().isNotEmpty()
        }

        val controlsBounds = composeRule.onNodeWithTag("foryou_bottom_controls_box").getUnclippedBoundsInRoot()
        assertTrue("Landscape controls must remain inside 412dp height (bottom=${controlsBounds.bottom})", controlsBounds.bottom <= 412.dp)
        composeRule.onNodeWithTag("circular_progress_play_pause_btn").assertIsDisplayed()
    }
}
