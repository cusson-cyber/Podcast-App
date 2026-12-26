package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class EpisodeDetailPlaybackRailTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
    }

    @Test
    fun rail_lightMode_centersPlayWithDividerAndFlankingActions() {
        verifyRailGeometryAndCallbacks(AppTheme.LIGHT)
    }

    @Test
    fun rail_darkMode_centersPlayWithDividerAndFlankingActions() {
        verifyRailGeometryAndCallbacks(AppTheme.DARK)
    }

    @Test
    fun rail_activeStates_updateLabelsAndDisableDownloadWhileDownloading() {
        currentAppTheme = AppTheme.DARK
        var downloadClicks = 0

        composeRule.setContent {
            MyApplicationTheme {
                EpisodeDetailPlaybackRail(
                    isPlayingNow = true,
                    isReplay = false,
                    isLoadingThisEpisode = false,
                    isQueued = true,
                    isDownloadedOnDevice = false,
                    isDownloading = true,
                    isLiked = true,
                    onPlayOrTogglePause = {},
                    onToggleQueue = {},
                    onDownloadClick = { downloadClicks++ },
                    onToggleLike = {},
                    onShare = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Na Fila").assertIsDisplayed()
        composeRule.onNodeWithText("Baixando").assertIsDisplayed()
        composeRule.onNodeWithText("Gosto").assertIsDisplayed()
        composeRule.onNodeWithText("Partilhar").assertIsDisplayed()

        composeRule.onNodeWithTag("episode_detail_download_btn").performClick()
        assertEquals(0, downloadClicks)
    }

    private fun verifyRailGeometryAndCallbacks(theme: AppTheme) {
        currentAppTheme = theme
        var playClicks = 0
        var queueClicks = 0
        var downloadClicks = 0
        var likeClicks = 0
        var shareClicks = 0

        composeRule.setContent {
            MyApplicationTheme {
                Column(modifier = Modifier.fillMaxWidth()) {
                    EpisodeDetailPlaybackRail(
                        isPlayingNow = false,
                        isReplay = false,
                        isLoadingThisEpisode = false,
                        isQueued = false,
                        isDownloadedOnDevice = false,
                        isDownloading = false,
                        isLiked = false,
                        onPlayOrTogglePause = { playClicks++ },
                        onToggleQueue = { queueClicks++ },
                        onDownloadClick = { downloadClicks++ },
                        onToggleLike = { likeClicks++ },
                        onShare = { shareClicks++ }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val railBounds = composeRule.onNodeWithTag("episode_detail_playback_rail").getUnclippedBoundsInRoot()
        val dividerBounds = composeRule.onNodeWithTag("episode_detail_rail_divider").getUnclippedBoundsInRoot()
        val playBounds = composeRule.onNodeWithTag("episode_detail_play_pause_btn").getUnclippedBoundsInRoot()
        val queueBounds = composeRule.onNodeWithTag("episode_detail_queue_btn").getUnclippedBoundsInRoot()
        val downloadBounds = composeRule.onNodeWithTag("episode_detail_download_btn").getUnclippedBoundsInRoot()
        val likeBounds = composeRule.onNodeWithTag("episode_detail_like_btn").getUnclippedBoundsInRoot()
        val shareBounds = composeRule.onNodeWithTag("episode_detail_share_btn").getUnclippedBoundsInRoot()

        val railCenterX = (railBounds.left.value + railBounds.right.value) / 2f
        val playCenterX = (playBounds.left.value + playBounds.right.value) / 2f
        val playCenterY = (playBounds.top.value + playBounds.bottom.value) / 2f
        val dividerCenterY = (dividerBounds.top.value + dividerBounds.bottom.value) / 2f

        // Play button centered horizontally & >= 64.dp
        assertTrue("Play button must be centered (diff=${abs(playCenterX - railCenterX)})", abs(playCenterX - railCenterX) <= 1.5f)
        assertTrue("Play button width >= 64dp", (playBounds.right - playBounds.left) >= 64.dp)
        assertTrue("Play button height >= 64dp", (playBounds.bottom - playBounds.top) >= 64.dp)

        // Divider spans full width and crosses the exact vertical center of Play
        assertTrue("Divider must span rail width", (dividerBounds.right - dividerBounds.left) >= (railBounds.right - railBounds.left) - 1.dp)
        assertTrue("Divider must align with Play vertical center (diff=${abs(dividerCenterY - playCenterY)})", abs(dividerCenterY - playCenterY) <= 1.5f)

        // Left pair (+ Fila, Download) sits left of Play and directly below divider
        assertTrue(queueBounds.right <= playBounds.left)
        assertTrue(downloadBounds.right <= playBounds.left)
        assertTrue(queueBounds.left < downloadBounds.left)
        assertTrue(queueBounds.top >= dividerBounds.bottom)
        assertTrue(downloadBounds.top >= dividerBounds.bottom)

        // Right pair (Gosto, Partilhar) sits right of Play and directly below divider
        assertTrue(likeBounds.left >= playBounds.right)
        assertTrue(shareBounds.left >= playBounds.right)
        assertTrue(likeBounds.left < shareBounds.left)
        assertTrue(likeBounds.top >= dividerBounds.bottom)
        assertTrue(shareBounds.top >= dividerBounds.bottom)

        // Touch targets >= 48.dp for all interactive controls
        listOf(playBounds, queueBounds, downloadBounds, likeBounds, shareBounds).forEach { b ->
            assertTrue("Width must be >= 48dp, was ${b.right - b.left}", (b.right - b.left) >= 47.5.dp)
            assertTrue("Height must be >= 48dp, was ${b.bottom - b.top}", (b.bottom - b.top) >= 47.5.dp)
        }

        // Labels visible
        composeRule.onNodeWithText("+ Fila").assertIsDisplayed()
        composeRule.onNodeWithText("Download").assertIsDisplayed()
        composeRule.onNodeWithText("Gosto").assertIsDisplayed()
        composeRule.onNodeWithText("Partilhar").assertIsDisplayed()

        // Callbacks wired
        composeRule.onNodeWithTag("episode_detail_play_pause_btn").performClick()
        composeRule.onNodeWithTag("episode_detail_queue_btn").performClick()
        composeRule.onNodeWithTag("episode_detail_download_btn").performClick()
        composeRule.onNodeWithTag("episode_detail_like_btn").performClick()
        composeRule.onNodeWithTag("episode_detail_share_btn").performClick()

        assertEquals(1, playClicks)
        assertEquals(1, queueClicks)
        assertEquals(1, downloadClicks)
        assertEquals(1, likeClicks)
        assertEquals(1, shareClicks)
    }
}
