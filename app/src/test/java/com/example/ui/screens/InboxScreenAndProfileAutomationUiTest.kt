package com.example.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.database.EpisodeTriageState
import com.example.data.database.NewEpisodeRouting
import com.example.data.database.PodcastEpisode
import com.example.ui.components.PodcastPlaybackProfileDialog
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h915dp-xxhdpi")
class InboxScreenAndProfileAutomationUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
    }

    private fun testEpisode(id: String, title: String, state: EpisodeTriageState) = PodcastEpisode(
        id = id,
        title = title,
        description = "Resumo",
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
        summaryText = null,
        triageState = state.storageValue
    )

    @Test
    fun `inbox displays pending items, triggers Topo Fim Arquivar, switches to Archived, in Dark and Light themes`() {
        var topClickedId: String? = null
        var endClickedId: String? = null
        var archiveClickedId: String? = null
        var restoreClickedId: String? = null
        val pending = listOf(testEpisode("ep1", "Episódio Pendente Um", EpisodeTriageState.INBOX))
        val archived = listOf(testEpisode("ep2", "Episódio Arquivado Um", EpisodeTriageState.ARCHIVED))

        currentAppTheme = AppTheme.DARK
        composeRule.setContent {
            MyApplicationTheme {
                InboxScreenContent(
                    inboxEpisodes = pending,
                    archivedEpisodes = archived,
                    undoMessage = null,
                    onBack = {},
                    onPlayEpisode = {},
                    onEpisodeDetail = {},
                    onPlayNext = { topClickedId = it.id },
                    onPlayLast = { endClickedId = it.id },
                    onArchive = { archiveClickedId = it.id },
                    onRestore = { restoreClickedId = it.id },
                    onArchiveAll = {},
                    onUndo = {},
                    onDismissUndo = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_row_ep1").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_top_ep1").performClick()
        composeRule.onNodeWithTag("inbox_end_ep1").performClick()
        composeRule.onNodeWithTag("inbox_archive_ep1").performClick()
        assertEquals("ep1", topClickedId)
        assertEquals("ep1", endClickedId)
        assertEquals("ep1", archiveClickedId)

        currentAppTheme = AppTheme.LIGHT
        composeRule.onNodeWithTag("inbox_tab_archived").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_row_ep2").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_restore_ep2").performClick()
        assertEquals("ep2", restoreClickedId)
    }

    @Test
    fun `inbox shows empty state when no pending episodes`() {
        composeRule.setContent {
            MyApplicationTheme {
                InboxScreenContent(
                    inboxEpisodes = emptyList(),
                    archivedEpisodes = emptyList(),
                    undoMessage = null,
                    onBack = {},
                    onPlayEpisode = {},
                    onEpisodeDetail = {},
                    onPlayNext = {},
                    onPlayLast = {},
                    onArchive = {},
                    onRestore = {},
                    onArchiveAll = {},
                    onUndo = {},
                    onDismissUndo = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_empty_state").assertIsDisplayed()
        composeRule.onNodeWithText("Tudo em dia!").assertIsDisplayed()
    }

    @Test
    fun `channel profile dialog saves routing rule and auto archive switch`() {
        var savedRouting: NewEpisodeRouting? = null
        var savedAutoArchive: Boolean? = null

        composeRule.setContent {
            MyApplicationTheme {
                PodcastPlaybackProfileDialog(
                    podcastTitle = "Tech Daily",
                    existingProfile = null,
                    defaultSpeed = 1.0f,
                    defaultSkipIntroMs = 0L,
                    defaultSkipOutroMs = 0L,
                    pendingInboxCount = 2,
                    onSave = { _, _, _ -> },
                    onSaveWithAutomation = { _, _, _, routing, autoArchive, _ ->
                        savedRouting = routing
                        savedAutoArchive = autoArchive
                    },
                    onResetToGlobal = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("profile_routing_play_next").performClick()
        composeRule.onNodeWithTag("profile_auto_archive_switch").performClick()
        composeRule.onNodeWithTag("profile_save_button").performClick()
        assertEquals(NewEpisodeRouting.PLAY_NEXT, savedRouting)
        assertTrue(savedAutoArchive == true)
    }
}
