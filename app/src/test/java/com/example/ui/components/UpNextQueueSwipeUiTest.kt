package com.example.ui.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import com.example.data.database.PodcastEpisode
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
@Config(sdk = [35])
class UpNextQueueSwipeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
    }

    private fun episode(id: String, title: String = "Episódio $id") = PodcastEpisode(
        id = id,
        title = title,
        description = "Descrição $id",
        creatorName = "Criador $id",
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
        summaryText = null
    )

    @Test
    fun `swipe right moves non-first item to top and swipe left removes item in Light theme`() {
        currentAppTheme = AppTheme.LIGHT
        var queue by mutableStateOf(
            listOf(
                episode("q1", "Primeiro na Fila"),
                episode("q2", "Segundo na Fila"),
                episode("q3", "Terceiro na Fila")
            )
        )
        var playedEpisodeId: String? = null

        composeRule.setContent {
            MyApplicationTheme {
                UpNextQueueContent(
                    currentEpisode = episode("now", "A Reproduzir"),
                    waitingList = queue,
                    previousEpisodes = emptyList(),
                    interruptedEpisode = null,
                    onPlayFromQueue = { ep ->
                        playedEpisodeId = ep.id
                        queue = queue.filterNot { it.id == ep.id }
                    },
                    onMoveItem = { from, to ->
                        if (from in queue.indices && to in queue.indices && from != to) {
                            val mutable = queue.toMutableList()
                            val item = mutable.removeAt(from)
                            mutable.add(to, item)
                            queue = mutable
                        }
                    },
                    onRemoveFromQueue = { ep ->
                        queue = queue.filterNot { it.id == ep.id }
                    },
                    onShuffleQueue = {},
                    onClearQueue = {},
                    onPlayPrevious = {},
                    onReturnToInterrupted = {},
                    onPlayNext = {},
                    onAddToQueue = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Terceiro na Fila").assertIsDisplayed()

        // Swipe right on index 2 ("q3") -> moves to top (index 0) without playing or removing
        composeRule.onNodeWithTag("queue_item_q3").performTouchInput {
            swipeRight()
        }
        composeRule.waitForIdle()

        assertEquals(listOf("q3", "q1", "q2"), queue.map { it.id })
        assertEquals(null, playedEpisodeId)

        // Swipe left on "q1" -> removes from queue
        composeRule.onNodeWithTag("queue_item_q1").performTouchInput {
            swipeLeft()
        }
        composeRule.waitForIdle()

        assertEquals(listOf("q3", "q2"), queue.map { it.id })
        composeRule.onNodeWithTag("queue_item_q1").assertDoesNotExist()
    }

    @Test
    fun `swipe right on first item plays now and swipe left removes remaining item in Dark theme`() {
        currentAppTheme = AppTheme.DARK
        var queue by mutableStateOf(
            listOf(
                episode("top1", "Topo da Fila"),
                episode("next2", "Seguinte da Fila")
            )
        )
        val playedIds = mutableListOf<String>()
        val removedIds = mutableListOf<String>()

        composeRule.setContent {
            MyApplicationTheme {
                UpNextQueueContent(
                    currentEpisode = episode("now", "Episódio Atual"),
                    waitingList = queue,
                    previousEpisodes = emptyList(),
                    interruptedEpisode = null,
                    onPlayFromQueue = { ep ->
                        playedIds.add(ep.id)
                        queue = queue.filterNot { it.id == ep.id }
                    },
                    onMoveItem = { from, to ->
                        if (from in queue.indices && to in queue.indices && from != to) {
                            val mutable = queue.toMutableList()
                            val item = mutable.removeAt(from)
                            mutable.add(to, item)
                            queue = mutable
                        }
                    },
                    onRemoveFromQueue = { ep ->
                        removedIds.add(ep.id)
                        queue = queue.filterNot { it.id == ep.id }
                    },
                    onShuffleQueue = {},
                    onClearQueue = {},
                    onPlayPrevious = {},
                    onReturnToInterrupted = {},
                    onPlayNext = {},
                    onAddToQueue = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Topo da Fila").assertIsDisplayed()

        // Swipe right on index 0 ("top1") -> plays immediately
        composeRule.onNodeWithTag("queue_item_top1").performTouchInput {
            swipeRight()
        }
        composeRule.waitForIdle()

        assertEquals(listOf("top1"), playedIds)
        assertEquals(listOf("next2"), queue.map { it.id })

        // Swipe left on remaining item ("next2") -> removes it
        composeRule.onNodeWithTag("queue_item_next2").performTouchInput {
            swipeLeft()
        }
        composeRule.waitForIdle()

        assertEquals(listOf("next2"), removedIds)
        assertTrue(queue.isEmpty())
    }

    @Test
    fun `anterior tab supports bi-directional swipe to move to top play now and remove in Light and Dark themes`() {
        currentAppTheme = AppTheme.DARK
        var previous by mutableStateOf(
            listOf(
                episode("p1", "Anterior Um"),
                episode("p2", "Anterior Dois"),
                episode("p3", "Anterior Três")
            )
        )
        val playedPrevIds = mutableListOf<String>()
        val removedPrevIds = mutableListOf<String>()

        composeRule.setContent {
            MyApplicationTheme {
                UpNextQueueContent(
                    currentEpisode = episode("now", "Episódio Atual"),
                    waitingList = emptyList(),
                    previousEpisodes = previous,
                    interruptedEpisode = null,
                    onPlayFromQueue = {},
                    onMoveItem = { _, _ -> },
                    onRemoveFromQueue = {},
                    onShuffleQueue = {},
                    onClearQueue = {},
                    onPlayPrevious = { ep ->
                        playedPrevIds.add(ep.id)
                        previous = previous.filterNot { it.id == ep.id }
                    },
                    onReturnToInterrupted = {},
                    onPlayNext = {},
                    onAddToQueue = {},
                    initialTab = 0,
                    onMovePreviousItem = { from, to ->
                        if (from in previous.indices && to in previous.indices && from != to) {
                            val mutable = previous.toMutableList()
                            val item = mutable.removeAt(from)
                            mutable.add(to, item)
                            previous = mutable
                        }
                    },
                    onRemovePrevious = { ep ->
                        removedPrevIds.add(ep.id)
                        previous = previous.filterNot { it.id == ep.id }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("queue_tab_previous").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Anterior Três").assertIsDisplayed()

        // Swipe right on index 2 ("p3") -> moves to top of Anterior (index 0)
        composeRule.onNodeWithTag("previous_item_p3").performTouchInput {
            swipeRight()
        }
        composeRule.waitForIdle()
        assertEquals(listOf("p3", "p1", "p2"), previous.map { it.id })
        assertTrue(playedPrevIds.isEmpty())

        // Switch theme to Light and swipe left on "p1" -> removes from Anterior
        currentAppTheme = AppTheme.LIGHT
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("previous_item_p1").performTouchInput {
            swipeLeft()
        }
        composeRule.waitForIdle()
        assertEquals(listOf("p1"), removedPrevIds)
        assertEquals(listOf("p3", "p2"), previous.map { it.id })
        composeRule.onNodeWithTag("previous_item_p1").assertDoesNotExist()

        // Swipe right on index 0 ("p3") -> plays immediately
        composeRule.onNodeWithTag("previous_item_p3").performTouchInput {
            swipeRight()
        }
        composeRule.waitForIdle()
        assertEquals(listOf("p3"), playedPrevIds)
        assertEquals(listOf("p2"), previous.map { it.id })
    }
}
