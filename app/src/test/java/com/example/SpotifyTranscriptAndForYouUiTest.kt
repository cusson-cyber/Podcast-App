package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.database.EpisodeChapter
import com.example.data.database.EpisodeTranscript
import com.example.data.database.TranscriptCue
import com.example.data.database.TranscriptSource
import com.example.data.rss.TranscriptProgress
import com.example.feature.foryou.ForYouBottomActionsRow
import com.example.feature.foryou.ForYouMediaActionsUi
import com.example.feature.foryou.PodcastRecommendation
import com.example.ui.components.SpotifyTranscriptContent
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h915dp-xxhdpi")
class SpotifyTranscriptAndForYouUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleTranscript = EpisodeTranscript(
        episodeId = "ep_ui_1",
        source = TranscriptSource.AUTHOR_RSS,
        language = "pt",
        hasExactTimestamps = true,
        segments = listOf(
            TranscriptCue(0, 0L, 15_000L, "Ana", "Bem-vindos ao podcast Lydra."),
            TranscriptCue(1, 15_000L, 35_000L, "João", "Hoje falamos de inteligência artificial."),
            TranscriptCue(2, 35_000L, 60_000L, "Ana", "Uma conversa imperdível do início ao fim.")
        )
    )

    private val sampleChapters = listOf(
        EpisodeChapter(title = "Abertura", startTimeMs = 0L, endTimeMs = 20_000L, id = "ch1", source = "FEED"),
        EpisodeChapter(title = "Inteligência Artificial", startTimeMs = 20_000L, endTimeMs = 60_000L, id = "ch2", source = "FEED")
    )

    private val sampleRec = PodcastRecommendation(
        id = "rec_1",
        title = "Futuro do Áudio",
        author = "Lydra Lab",
        category = "Tecnologia",
        theme = "IA",
        lang = "pt",
        region = "Portugal",
        audio = "https://example.com/audio.mp3",
        imageUrl = ""
    )

    @Test
    fun spotifyTranscriptRendersInLightModeWithSeekAndChapterPill() {
        var seekTarget = -1L
        var openedChapters = false
        currentAppTheme = AppTheme.LIGHT
        composeTestRule.setContent {
            MyApplicationTheme {
                SpotifyTranscriptContent(
                    episodeTitle = "Futuro do Áudio",
                    creatorName = "Lydra Lab",
                    artworkUrl = null,
                    transcript = sampleTranscript,
                    rawFallbackTranscript = null,
                    chapters = sampleChapters,
                    positionMs = 22_000L,
                    durationMs = 60_000L,
                    isPlaying = true,
                    isTranscribing = true,
                    progress = TranscriptProgress(2, 5, 240L, 600L),
                    onSeekToMs = { seekTarget = it },
                    onTogglePlayPause = {},
                    onGenerateTranscript = {},
                    onOpenChapters = { openedChapters = true },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("spotify_transcript_sheet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("spotify_transcript_progress_label").assertIsDisplayed()
        composeTestRule.onNodeWithText("Hoje falamos de inteligência artificial.", substring = false).assertIsDisplayed()
        composeTestRule.onNodeWithTag("spotify_cue_1").performClick()
        assertEquals(15_000L, seekTarget)
        composeTestRule.onNodeWithTag("spotify_transcript_chapter_pill").performClick()
        assertTrue(openedChapters)
    }

    @Test
    fun forYouBottomBarPlacesTranscriptAndChaptersBeforeShareInDarkMode() {
        var chaptersClicked = false
        var transcriptClicked = false
        var shareClicked = false
        currentAppTheme = AppTheme.DARK
        composeTestRule.setContent {
            MyApplicationTheme {
                ForYouBottomActionsRow(
                    currentRec = sampleRec,
                    savedEpisodeIds = emptySet(),
                    isQueued = false,
                    mediaActions = ForYouMediaActionsUi(
                        chaptersCount = 2,
                        hasTranscript = true,
                        onOpenTranscript = { transcriptClicked = true },
                        onOpenChapters = { chaptersClicked = true }
                    ),
                    onShowQueue = {},
                    onAddToQueue = {},
                    onNavigateToYouTube = {},
                    onShowSummary = {},
                    onToggleSave = {},
                    onOpenFullPlayer = {},
                    onShare = { shareClicked = true }
                )
            }
        }

        val expandBounds = composeTestRule.onNodeWithTag("foryou_open_full_player_btn").getUnclippedBoundsInRoot()
        val transcriptBounds = composeTestRule.onNodeWithTag("foryou_transcript_btn").getUnclippedBoundsInRoot()
        val chaptersBounds = composeTestRule.onNodeWithTag("foryou_chapters_btn").getUnclippedBoundsInRoot()
        val shareBounds = composeTestRule.onNodeWithTag("foryou_share_btn").getUnclippedBoundsInRoot()

        assertTrue("Transcript must come after Expand", transcriptBounds.left >= expandBounds.left)
        assertTrue("Chapters must come after Transcript", chaptersBounds.left > transcriptBounds.left)
        assertTrue("Share must come after Chapters", shareBounds.left > chaptersBounds.left)

        composeTestRule.onNodeWithTag("foryou_transcript_btn").performClick()
        composeTestRule.onNodeWithTag("foryou_chapters_btn").performClick()
        composeTestRule.onNodeWithTag("foryou_share_btn").performClick()
        assertTrue(transcriptClicked)
        assertTrue(chaptersClicked)
        assertTrue(shareClicked)
    }
}
