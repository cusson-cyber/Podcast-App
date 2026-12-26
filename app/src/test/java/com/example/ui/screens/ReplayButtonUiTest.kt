package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.example.data.database.PodcastEpisode
import com.example.feature.foryou.CircularProgressButton
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ReplayButtonUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
    }

    private fun episode(id: String = "ep1") = PodcastEpisode(
        id = id,
        title = "Episódio Teste",
        description = "Descrição",
        creatorName = "Criador",
        creatorAvatar = "",
        topic = "Tecnologia",
        audioUrl = "https://example.com/$id.mp3",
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

    @Test
    fun `MiniPlayer and CircularProgressButton show Repetir when completed and trigger replay click in Light theme`() {
        currentAppTheme = AppTheme.LIGHT
        var miniPlaying by mutableStateOf(false)
        var miniCompleted by mutableStateOf(true)
        var miniClicks = 0
        var circularClicks = 0

        composeRule.setContent {
            MyApplicationTheme {
                Column(modifier = Modifier.fillMaxWidth()) {
                    MiniPlayer(
                        activeEpisode = episode(),
                        isPlaying = miniPlaying,
                        playbackProgress = if (miniCompleted) 1f else 0f,
                        isLoadingAudio = false,
                        onTogglePlayPause = {
                            miniClicks++
                            miniCompleted = false
                            miniPlaying = true
                        },
                        onSkipBackward = {},
                        onSkipForward = {},
                        onOpenFullPlayer = {},
                        onClose = {},
                        isCompleted = miniCompleted
                    )

                    CircularProgressButton(
                        isPlaying = false,
                        isCompleted = true,
                        progress = 1f,
                        onClick = { circularClicks++ }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        // Both MiniPlayer and CircularProgressButton expose "Repetir" when completed and paused
        composeRule.onNodeWithTag("mini_player_play_pause").assertIsDisplayed()
        composeRule.onNodeWithTag("circular_progress_play_pause_btn").assertIsDisplayed()
        assertEquals(2, composeRule.onAllNodesWithContentDescriptionCompat("Repetir"))

        // Clicking MiniPlayer replay transitions it to Pausar
        composeRule.onNodeWithTag("mini_player_play_pause").performClick()
        composeRule.waitForIdle()
        assertEquals(1, miniClicks)
        composeRule.onNodeWithContentDescription("Pausar").assertIsDisplayed()

        // Clicking CircularProgressButton invokes callback
        composeRule.onNodeWithTag("circular_progress_play_pause_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(1, circularClicks)
    }

    @Test
    fun `PlayerCompactTabsHeader shows Repetir when completed in Dark theme`() {
        currentAppTheme = AppTheme.DARK
        var replayClicked = 0
        var isPlaying by mutableStateOf(false)
        var isReplay by mutableStateOf(true)

        composeRule.setContent {
            MyApplicationTheme {
                PlayerCompactTabsHeader(
                    episode = episode(),
                    isCurrentEpisodeActive = true,
                    isEpisodePlaying = isPlaying,
                    isEpisodeReplay = isReplay,
                    isLoadingAudio = false,
                    playerControlSurface = Color.DarkGray,
                    playerTextPrimary = Color.White,
                    playerTextSecondary = Color.LightGray,
                    dynamicAccentColor = Color(0xFF4F46E5),
                    onAccentColor = Color.White,
                    onBackToPlayer = {},
                    onTogglePlayback = {
                        replayClicked++
                        isReplay = false
                        isPlaying = true
                    }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("player_compact_tabs_play_pause_btn").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Repetir").assertIsDisplayed()

        composeRule.onNodeWithTag("player_compact_tabs_play_pause_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(1, replayClicked)
        composeRule.onNodeWithContentDescription("Pausar").assertIsDisplayed()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithContentDescriptionCompat(
        desc: String
    ): Int {
        return onAllNodes(androidx.compose.ui.test.hasContentDescription(desc)).fetchSemanticsNodes().size
    }
}
