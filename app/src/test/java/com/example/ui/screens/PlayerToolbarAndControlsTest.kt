package com.example.ui.screens

import android.app.Application
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayerToolbarAndControlsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
    }

    private fun sampleEpisode(id: String = "ep_player_test") = PodcastEpisode(
        id = id,
        title = "Episódio de Teste",
        description = "Descrição",
        creatorName = "Criador Teste",
        creatorAvatar = "",
        topic = "Tecnologia",
        audioUrl = "https://example.com/$id.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "15:00",
        fullDurationMs = 900_000L,
        cutDuration = "15:00",
        youtubeUrl = "https://youtube.com/watch?v=dQw4w9WgXcQ",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null
    )

    @Test
    fun `default toolbar order puts YouTube first and normalizes legacy ids`() {
        assertEquals(PlayerToolAction.YOUTUBE, PlayerToolAction.DEFAULT_ORDER.first())
        assertEquals("youtube", PlayerToolAction.DEFAULT_IDS.first())

        val normalized = PlayerToolAction.normalizeOrder(
            listOf("playlist", "bookmarks", "queue", "youtube", "effects")
        )
        assertEquals(PlayerToolAction.PLAYLIST, normalized[0])
        assertEquals(PlayerToolAction.YOUTUBE, normalized[1])
        assertEquals(PlayerToolAction.EFFECTS, normalized[2])
        assertEquals(PlayerToolAction.DEFAULT_ORDER.size, normalized.size)
    }

    @Test
    fun `PlayerToolBar displays YouTube first, larger icon-only commands without text captions`() {
        currentAppTheme = AppTheme.DARK
        composeRule.setContent {
            MyApplicationTheme {
                val context = LocalContext.current
                PlayerToolBar(
                    episode = sampleEpisode(),
                    isLightTheme = false,
                    isLargeTablet11Plus = false,
                    isCompactHeightPane = false,
                    volumeBoostGains = 0,
                    isTrimSilenceEnabled = false,
                    sleepTimerTimeLeft = null,
                    isSummarizing = null,
                    generatedTranscripts = emptyMap(),
                    isTranscribing = null,
                    chapters = emptyList(),
                    isLoadingChapters = null,
                    toolbarOrderIds = PlayerToolAction.DEFAULT_IDS,
                    dynamicAccentColor = Color(0xFFFF5A5F),
                    playerTextSecondary = Color.Gray,
                    context = context,
                    onOpenEffects = {},
                    onOpenSummary = {},
                    onOpenTranscript = {},
                    onOpenQa = {},
                    onOpenChapters = {},
                    onOpenPlaylist = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_tool_youtube").assertIsDisplayed()
        composeRule.onNodeWithTag("player_tool_effects").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("YouTube").assertIsDisplayed()

        // No text captions under icons
        assertEquals(0, composeRule.onAllNodesWithText("YouTube").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Efeitos").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Resumo IA").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Fila").fetchSemanticsNodes().size)
        assertEquals(0, composeRule.onAllNodesWithText("Marcador").fetchSemanticsNodes().size)

        // YouTube is first (to the left of Effects) and button size is >= 48.dp
        val ytBounds = composeRule.onNodeWithTag("player_tool_youtube").getUnclippedBoundsInRoot()
        val fxBounds = composeRule.onNodeWithTag("player_tool_effects").getUnclippedBoundsInRoot()
        assertTrue(ytBounds.left < fxBounds.left)
        assertTrue((ytBounds.right - ytBounds.left) >= 48.dp)
        assertTrue((ytBounds.bottom - ytBounds.top) >= 48.dp)
    }

    @Test
    fun `PlayerPortraitLowerControls places Bookmark left of Download and Queue right of Share`() {
        currentAppTheme = AppTheme.LIGHT
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = CastViewModel(app)
        var bookmarkClicks = 0
        var queueClicks = 0

        composeRule.setContent {
            MyApplicationTheme {
                val context = LocalContext.current
                PlayerPortraitLowerControls(
                    episode = sampleEpisode(),
                    chapters = emptyList(),
                    currentBookmarkPositionMs = 0L,
                    displayProgress = 0.25f,
                    isCurrentEpisodeActive = false,
                    isEpisodePlaying = false,
                    isEpisodeReplay = false,
                    isLoadingAudio = false,
                    isLargeTablet11Plus = false,
                    hasPreviousEpisode = false,
                    hasNextInQueue = true,
                    isDisliked = false,
                    isLiked = false,
                    isDownloaded = false,
                    isDownloading = false,
                    bookmarksCount = 2,
                    waitingListSize = 3,
                    primaryTouchTarget = 48.dp,
                    secondaryTouchTarget = 48.dp,
                    playRingSize = 64.dp,
                    playInnerSize = 46.dp,
                    controlsHorizSpacing = 18.dp,
                    dynamicAccentColor = Color(0xFFFF5A5F),
                    onAccentColor = Color.White,
                    playerTextPrimary = Color.Black,
                    playerTextSecondary = Color.DarkGray,
                    playerControlSurface = Color.White,
                    playerTrackInactive = Color.LightGray,
                    viewModel = viewModel,
                    context = context,
                    onOpenChaptersSheet = {},
                    onOpenBookmarks = { bookmarkClicks++ },
                    onOpenQueue = { queueClicks++ },
                    onDislike = {},
                    onShowCreatorProfile = {},
                    onToggleOrStartPlayback = {},
                    onPlayPrevious = {},
                    onSkipNext = {},
                    onNavigateToHistory = {}
                )
            }
        }

        composeRule.waitForIdle()
        val bookmarkBounds = composeRule.onNodeWithTag("player_bookmark_button").getUnclippedBoundsInRoot()
        val downloadBounds = composeRule.onNodeWithTag("player_save_button").getUnclippedBoundsInRoot()
        val historyBounds = composeRule.onNodeWithTag("player_quick_history_button").getUnclippedBoundsInRoot()
        val shareBounds = composeRule.onNodeWithTag("player_share_button").getUnclippedBoundsInRoot()
        val queueBounds = composeRule.onNodeWithTag("player_queue_button").getUnclippedBoundsInRoot()

        assertTrue(bookmarkBounds.right <= downloadBounds.left + 1.dp)
        assertTrue(downloadBounds.right <= historyBounds.left + 1.dp)
        assertTrue(historyBounds.right <= shareBounds.left + 1.dp)
        assertTrue(shareBounds.right <= queueBounds.left + 1.dp)

        composeRule.onNodeWithTag("player_bookmark_button").performClick()
        composeRule.onNodeWithTag("player_queue_button").performClick()
        composeRule.waitForIdle()

        assertEquals(1, bookmarkClicks)
        assertEquals(1, queueClicks)
    }

    @Test
    fun `PlayerToolbarReorderSheet moves command and persists new order`() {
        currentAppTheme = AppTheme.DARK
        var latestOrder: List<String> = emptyList()

        composeRule.setContent {
            MyApplicationTheme {
                PlayerToolbarReorderSheet(
                    currentOrderIds = PlayerToolAction.DEFAULT_IDS,
                    accentColor = Color(0xFFFF5A5F),
                    onUpdateOrder = { latestOrder = it },
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_toolbar_move_up_effects").performClick()
        composeRule.waitForIdle()

        assertEquals("effects", latestOrder.first())
        assertEquals("youtube", latestOrder[1])

        composeRule.onNodeWithTag("player_toolbar_reset_order_button").performClick()
        composeRule.waitForIdle()
        assertEquals(PlayerToolAction.DEFAULT_IDS, latestOrder)
    }
}
