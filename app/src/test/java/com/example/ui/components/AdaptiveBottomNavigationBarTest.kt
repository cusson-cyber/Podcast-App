package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.data.database.PodcastEpisode
import com.example.ui.screens.MiniPlayer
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
@Config(sdk = [35], qualifiers = "w768dp-h1024dp")
class AdaptiveBottomNavigationBarTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
    }

    private fun sampleEpisode() = PodcastEpisode(
        id = "ep_tablet_1",
        title = "Episódio em Destaque",
        description = "Descrição curta",
        creatorName = "LydraCast",
        creatorAvatar = "",
        topic = "Tecnologia",
        audioUrl = "https://example.com/audio.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "30:00",
        fullDurationMs = 1_800_000L,
        cutDuration = "30:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null
    )

    @Test
    fun tabletPortrait_lightMode_centersCohesiveTabsAndClearsMiniPlayer() {
        verifyTabletPortraitBottomBar(AppTheme.LIGHT)
    }

    @Test
    fun tabletPortrait_darkMode_centersCohesiveTabsAndClearsMiniPlayer() {
        verifyTabletPortraitBottomBar(AppTheme.DARK)
    }

    @Test
    @Config(sdk = [35], qualifiers = "w393dp-h851dp")
    fun phonePortrait_keepsCompactHeightAndAllTabTags() {
        currentAppTheme = AppTheme.DARK
        var selected = "podcasts"
        val metrics = computeAdaptiveLayoutMetrics(393f, 851f, 393)

        composeRule.setContent {
            MyApplicationTheme {
                AdaptiveBottomNavigationBar(
                    activeTab = selected,
                    adaptiveMetrics = metrics,
                    onSelectTab = { selected = it }
                )
            }
        }
        composeRule.waitForIdle()

        val barBounds = composeRule.onNodeWithTag("main_nav_bar").getUnclippedBoundsInRoot()
        val barHeight = barBounds.bottom - barBounds.top
        assertTrue("Expected compact phone bar height <= 66dp, was $barHeight", barHeight <= 66.dp)
        listOf("podcasts", "discover", "filters", "feed", "profile").forEach { tabId ->
            composeRule.onNodeWithTag("bottom_tab_$tabId").assertIsDisplayed()
        }
        composeRule.onNodeWithTag("bottom_tab_podcasts").assertIsSelected()
        composeRule.onNodeWithTag("bottom_tab_feed").performClick()
        assertEquals("feed", selected)
    }

    private fun verifyTabletPortraitBottomBar(theme: AppTheme) {
        currentAppTheme = theme
        var selected = "podcasts"
        val metrics = computeAdaptiveLayoutMetrics(768f, 1024f, 768)

        composeRule.setContent {
            MyApplicationTheme {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        MiniPlayer(
                            activeEpisode = sampleEpisode(),
                            isPlaying = true,
                            playbackProgress = 0.4f,
                            isLoadingAudio = false,
                            onTogglePlayPause = {},
                            onSkipBackward = {},
                            onSkipForward = {},
                            onOpenFullPlayer = {},
                            onClose = {},
                            modifier = Modifier.widthIn(max = metrics.miniPlayerMaxWidth)
                        )
                    }
                    AdaptiveBottomNavigationBar(
                        activeTab = selected,
                        adaptiveMetrics = metrics,
                        onSelectTab = { selected = it }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val barBounds = composeRule.onNodeWithTag("main_nav_bar").getUnclippedBoundsInRoot()
        val barHeight = barBounds.bottom - barBounds.top
        assertTrue("Expected tablet bar height >= 72dp, was $barHeight", barHeight >= 72.dp)

        val miniBounds = composeRule.onNodeWithTag("mini_player").getUnclippedBoundsInRoot()
        assertTrue(
            "MiniPlayer bottom (${miniBounds.bottom}) must sit above bar top (${barBounds.top})",
            miniBounds.bottom <= barBounds.top
        )
        assertTrue(
            "MiniPlayer width (${miniBounds.right - miniBounds.left}) must stay <= 720dp",
            (miniBounds.right - miniBounds.left) <= 720.5.dp
        )

        val tabIds = listOf("podcasts", "discover", "filters", "feed", "profile")
        val firstBounds = composeRule.onNodeWithTag("bottom_tab_${tabIds.first()}").getUnclippedBoundsInRoot()
        val lastBounds = composeRule.onNodeWithTag("bottom_tab_${tabIds.last()}").getUnclippedBoundsInRoot()
        val clusterWidth = lastBounds.right - firstBounds.left
        assertTrue("Expected centered tab row <= 641dp, was $clusterWidth", clusterWidth <= 641.dp)

        tabIds.forEach { tabId ->
            val bounds = composeRule.onNodeWithTag("bottom_tab_$tabId")
                .assertIsDisplayed()
                .getUnclippedBoundsInRoot()
            assertTrue("Expected $tabId height >= 56dp", (bounds.bottom - bounds.top) >= 56.dp)
            assertTrue("Expected $tabId width >= 48dp", (bounds.right - bounds.left) >= 48.dp)
        }
        composeRule.onNodeWithText("Podcasts").assertIsDisplayed()
        composeRule.onNodeWithText("Descobrir").assertIsDisplayed()
        composeRule.onNodeWithText("Filtros").assertIsDisplayed()
        composeRule.onNodeWithText("Para Você").assertIsDisplayed()
        composeRule.onNodeWithText("Perfil").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_tab_podcasts").assertIsSelected()
        composeRule.onNodeWithTag("bottom_tab_filters").performClick()
        assertEquals("filters", selected)
    }
}
