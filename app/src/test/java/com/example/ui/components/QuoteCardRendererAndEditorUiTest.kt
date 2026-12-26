package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.database.TranscriptCue
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h915dp-xxhdpi")
class QuoteCardRendererAndEditorUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
    }

    @Test
    fun `QuoteCardRenderer produces exact target dimensions for 1x1, 4x5, and 9x16 across themes`() = runTest {
        for (format in QuoteCardFormat.entries) {
            for (theme in QuoteCardTheme.entries) {
                val bmp = QuoteCardRenderer.renderBitmap(
                    payload = QuoteCardPayload(
                        quoteText = "A boa curadoria transforma minutos de áudio em aprendizado real.",
                        speaker = "Ana",
                        timestampLabel = "04:12",
                        episodeTitle = "Futuro dos Podcasts",
                        creatorName = "Lydra Studio",
                        artworkUrl = null,
                        format = format,
                        theme = theme,
                        fallbackAccentArgb = AndroidColor.parseColor("#FF5722")
                    ),
                    coverBitmap = null
                )
                assertEquals(format.widthPx, bmp.width)
                assertEquals(format.heightPx, bmp.height)
                bmp.recycle()
            }
        }
    }

    @Test
    fun `QuoteCardEditorContent updates segment count up to 3 and switches formats in Dark and Light themes`() {
        val cues = listOf(
            TranscriptCue(index = 0, startMs = 0L, endMs = 5000L, speaker = "Ana", text = "Primeira frase."),
            TranscriptCue(index = 1, startMs = 5000L, endMs = 10000L, speaker = "Ana", text = "Segunda frase."),
            TranscriptCue(index = 2, startMs = 10000L, endMs = 15000L, speaker = "Ana", text = "Terceira frase."),
            TranscriptCue(index = 3, startMs = 15000L, endMs = 20000L, speaker = "Ana", text = "Quarta frase.")
        )

        currentAppTheme = AppTheme.DARK
        composeRule.setContent {
            MyApplicationTheme {
                QuoteCardEditorContent(
                    cues = cues,
                    initialStartIndex = 0,
                    episodeTitle = "Episódio Teste",
                    creatorName = "Criador Teste",
                    artworkUrl = null,
                    accentColor = Color(0xFFFF5722),
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quote_card_editor_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("quote_card_preview").assertIsDisplayed()
        composeRule.onNodeWithText("Trechos incluídos (1)").assertIsDisplayed()

        composeRule.onNodeWithTag("quote_card_segments_plus").performClick()
        composeRule.onNodeWithTag("quote_card_segments_plus").performClick()
        composeRule.onNodeWithText("Trechos incluídos (3)").assertIsDisplayed()

        currentAppTheme = AppTheme.LIGHT
        composeRule.onNodeWithTag("quote_card_format_story").performClick()
        composeRule.onNodeWithTag("quote_card_theme_night_dark").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quote_card_copy_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("quote_card_share_btn").assertIsDisplayed()
    }
}
