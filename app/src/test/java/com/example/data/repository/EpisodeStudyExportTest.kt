package com.example.data.repository

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.Bookmark
import com.example.data.database.EpisodeChapter
import com.example.data.database.EpisodeQaMessage
import com.example.data.database.EpisodeSmartSummary
import com.example.data.database.EpisodeTranscript
import com.example.data.database.PodcastEpisode
import com.example.data.database.TranscriptCue
import com.example.ui.components.EpisodeStudyExportSheet
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class EpisodeStudyExportTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    private val sampleEpisode = PodcastEpisode(
        id = "ep_export_1",
        title = "História da Ciência Moderna",
        description = "<p>Um mergulho em <b>Galileu</b> e no método científico.</p>",
        creatorName = "Café & Saber",
        creatorAvatar = "",
        topic = "Ciência",
        audioUrl = "https://example.com/ciencia.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "42:10",
        fullDurationMs = 2_530_000L,
        cutDuration = "42:10",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null
    )

    private val sampleBundle = EpisodeStudyExportBundle(
        episode = sampleEpisode,
        bookmarks = listOf(
            Bookmark(
                episodeId = sampleEpisode.id,
                timestampMs = 125_000L,
                title = "Momento chave",
                id = "bm_1",
                episodeTitle = sampleEpisode.title,
                creatorName = sampleEpisode.creatorName,
                note = "Observação sobre telescópios e evidência."
            )
        ),
        chapters = listOf(
            EpisodeChapter(
                title = "Introdução",
                startTimeMs = 0L,
                shortSummary = "Contexto histórico"
            ),
            EpisodeChapter(
                title = "Método Experimental",
                startTimeMs = 300_000L
            )
        ),
        structuredSummary = EpisodeSmartSummary(
            executiveSummary = "Episódio explica como o método experimental transformou a astronomia.",
            keyTakeaways = listOf("Observação sistemática", "Matemática aplicada à física")
        ),
        structuredTranscript = EpisodeTranscript(
            episodeId = sampleEpisode.id,
            segments = listOf(
                TranscriptCue(index = 0, startMs = 0L, endMs = 10_000L, speaker = "Ana", text = "Bem-vindos ao episódio."),
                TranscriptCue(index = 1, startMs = 10_000L, endMs = 25_000L, speaker = "João", text = "Hoje falamos de Galileu.")
            )
        ),
        qaMessages = listOf(
            EpisodeQaMessage(id = "q1", role = "user", text = "Quando surgiu o telescópio?"),
            EpisodeQaMessage(id = "a1", role = "assistant", text = "No início do século XVII.")
        )
    )

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        EpisodeStudyExportPreferences.saveOptions(app, StudyExportOptions())
    }

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
        EpisodeStudyExportPreferences.saveOptions(app, StudyExportOptions())
    }

    @Test
    fun `markdown export includes frontmatter and all enabled sections with deep links`() {
        val output = EpisodeStudyExportHelper.buildExportContent(
            bundle = sampleBundle,
            options = StudyExportOptions(format = StudyExportFormat.MARKDOWN),
            exportedAtMs = 1_735_171_200_000L
        )
        assertTrue(output.startsWith("---\n"))
        assertTrue(output.contains("podcast: \"Café & Saber\""))
        assertTrue(output.contains("## Resumo"))
        assertTrue(output.contains("- Observação sistemática"))
        assertTrue(output.contains("## Marcadores e Notas (1)"))
        assertTrue(output.contains("https://lydracast.app/episode/ep_export_1?t=125"))
        assertTrue(output.contains("## Capítulos (2)"))
        assertTrue(output.contains("## Notas do Episódio"))
        assertTrue(output.contains("Galileu"))
        assertFalse(output.contains("<b>"))
        assertTrue(output.contains("## Perguntas e Respostas"))
        assertTrue(output.contains("## Transcrição"))
        assertTrue(output.contains("(Ana): Bem-vindos ao episódio."))
    }

    @Test
    fun `plain text export omits markdown syntax and respects disabled sections`() {
        val output = EpisodeStudyExportHelper.buildExportContent(
            bundle = sampleBundle,
            options = StudyExportOptions(
                format = StudyExportFormat.PLAIN_TEXT,
                includeTranscript = false,
                includeShowNotes = false,
                includeQa = false
            ),
            exportedAtMs = 1_735_171_200_000L
        )
        assertFalse(output.contains("---\ntitle:"))
        assertFalse(output.contains("## "))
        assertTrue(output.contains("RESUMO"))
        assertTrue(output.contains("• Matemática aplicada à física"))
        assertTrue(output.contains("[02:05] Observação sobre telescópios e evidência."))
        assertFalse(output.contains("TRANSCRIÇÃO"))
        assertFalse(output.contains("NOTAS DO EPISÓDIO"))
        assertFalse(output.contains("PERGUNTAS E RESPOSTAS"))
    }

    @Test
    fun `suggested file name sanitizes accents and punctuation`() {
        val mdName = EpisodeStudyExportHelper.buildSuggestedFileName(sampleEpisode, StudyExportFormat.MARKDOWN)
        val txtName = EpisodeStudyExportHelper.buildSuggestedFileName(sampleEpisode, StudyExportFormat.PLAIN_TEXT)
        assertEquals("lydra_cafe_saber_historia_da_ciencia_moderna.md", mdName)
        assertEquals("lydra_cafe_saber_historia_da_ciencia_moderna.txt", txtName)
    }

    @Test
    fun `preferences persist global export format and default toggles`() {
        val custom = StudyExportOptions(
            format = StudyExportFormat.PLAIN_TEXT,
            includeSummary = true,
            includeBookmarks = true,
            includeChapters = false,
            includeShowNotes = false,
            includeTranscript = false,
            includeQa = true
        )
        EpisodeStudyExportPreferences.saveOptions(app, custom)
        assertEquals(custom, EpisodeStudyExportPreferences.loadOptions(app))
    }

    @Test
    fun `export sheet renders actions in dark theme and switches format live`() {
        currentAppTheme = AppTheme.DARK
        composeRule.setContent {
            MyApplicationTheme {
                EpisodeStudyExportSheet(
                    bundle = sampleBundle,
                    onDismiss = {}
                )
            }
        }
        shadowOf(Looper.getMainLooper()).idle()
        composeRule.onNodeWithTag("episode_study_export_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("export_format_md").assertIsDisplayed()
        composeRule.onNodeWithTag("export_format_txt").performClick()
        shadowOf(Looper.getMainLooper()).idle()
        composeRule.onNodeWithTag("export_save_file_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("export_copy_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("export_share_btn").assertIsDisplayed()
    }
}
