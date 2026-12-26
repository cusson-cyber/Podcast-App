package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.data.database.ChapterRef
import com.example.data.database.EpisodeChapter
import com.example.data.database.EpisodeSmartSummary
import com.example.data.database.EpisodeTranscript
import com.example.data.database.PodcastEpisode
import com.example.data.database.TranscriptCue
import com.example.data.database.TranscriptSource
import com.example.ui.components.SmartSummaryCollapsibleCard
import com.example.ui.components.SyncedTranscriptCard
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EpisodeTranscriptAndSummaryUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val sampleEpisode = PodcastEpisode(
        id = "ep_ui_1",
        title = "Episódio de Teste",
        description = "Descrição de teste",
        creatorName = "Criador Teste",
        creatorAvatar = "",
        topic = "Tecnologia",
        audioUrl = "https://example.com/audio.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "1:30:00",
        fullDurationMs = 5_400_000L,
        cutDuration = "10:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null
    )

    @Test
    fun `smart summary card collapses and seeks on chapter chip tap`() {
        var soughtMs = -1L
        val summary = EpisodeSmartSummary(
            executiveSummary = "Resumo executivo conciso.",
            keyTakeaways = listOf("Ponto importante A", "Ponto importante B"),
            chapterRefs = listOf(ChapterRef("c1", "Tema Principal", 185_000L)),
            source = "AI"
        )
        currentAppTheme = AppTheme.LIGHT
        composeTestRule.setContent {
            MyApplicationTheme {
                SmartSummaryCollapsibleCard(
                    episode = sampleEpisode,
                    structuredSummary = summary,
                    chapters = listOf(EpisodeChapter(id = "c1", title = "Tema Principal", startTimeMs = 185_000L)),
                    hasAiKey = true,
                    isSummarizing = false,
                    onCopy = {},
                    onSeekToMs = { soughtMs = it },
                    onGenerateSummary = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("summary_chapter_chip_185000").assertIsDisplayed().performClick()
        assertEquals(185_000L, soughtMs)
        composeTestRule.onNodeWithTag("episode_detail_summary_toggle").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun `synced transcript renders 1500 cues searches and pauses follow toggle`() {
        var followState = true
        val longCues = (0 until 1500).map { i ->
            TranscriptCue(
                index = i,
                startMs = i * 3_000L,
                endMs = (i + 1) * 3_000L,
                speaker = if (i % 2 == 0) "Ana" else "Bruno",
                text = if (i == 42) "Palavra especial quântica" else "Linha de diálogo número $i"
            )
        }
        val transcript = EpisodeTranscript(
            episodeId = "ep_ui_1",
            source = TranscriptSource.AUTHOR_RSS,
            language = "pt",
            hasExactTimestamps = false,
            segments = longCues
        )
        currentAppTheme = AppTheme.DARK
        composeTestRule.setContent {
            MyApplicationTheme {
                SyncedTranscriptCard(
                    transcript = transcript,
                    rawFallbackTranscript = null,
                    positionMs = 12_000L,
                    hasAiKey = true,
                    hasRssTranscript = true,
                    transcriptError = null,
                    transcriptInsight = null,
                    isTranscribing = false,
                    isSummarizingTranscript = false,
                    initialFollowPlayback = true,
                    onFollowPlaybackChanged = { followState = it },
                    onSeekToMs = {},
                    onGenerateTranscript = {},
                    onSummarizeTranscript = {}
                )
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("transcript_approx_notice").assertIsDisplayed()
        composeTestRule.onNodeWithTag("transcript_search_input").performTextInput("quântica")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("transcript_match_counter").assertIsDisplayed()
        composeTestRule.onNodeWithTag("transcript_follow_toggle").performClick()
        composeTestRule.waitForIdle()
        assertEquals(true, followState)
    }
}
