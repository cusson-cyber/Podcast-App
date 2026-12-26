package com.example.ui.screens

import android.app.Application
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.AppDatabase
import com.example.data.database.PodcastChannel
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PodcastsTabReorderUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private var activeStore: androidx.lifecycle.ViewModelStore? = null

    private val feed1 = "https://ui-test.example.com/feed1.xml"
    private val feed2 = "https://ui-test.example.com/feed2.xml"
    private val feed3 = "https://ui-test.example.com/feed3.xml"

    @Before
    fun setUp() {
        runBlocking {
            app = ApplicationProvider.getApplicationContext()
            db = AppDatabase.getDatabase(app)
            val dao = db.podcastChannelDao()
            dao.upsertChannel(
                PodcastChannel(
                    feedUrl = feed1,
                    channelId = "ui_1",
                    title = "Podcast Alpha",
                    description = "Desc 1",
                    category = "Tecnologia",
                    isSubscribed = true,
                    lastUpdatedTimestamp = 3_000L
                )
            )
            dao.upsertChannel(
                PodcastChannel(
                    feedUrl = feed2,
                    channelId = "ui_2",
                    title = "Podcast Beta",
                    description = "Desc 2",
                    category = "Notícias",
                    isSubscribed = true,
                    lastUpdatedTimestamp = 2_000L
                )
            )
            dao.upsertChannel(
                PodcastChannel(
                    feedUrl = feed3,
                    channelId = "ui_3",
                    title = "Podcast Gama",
                    description = "Desc 3",
                    category = "Ciência",
                    isSubscribed = true,
                    lastUpdatedTimestamp = 1_000L
                )
            )
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            currentAppTheme = AppTheme.SYSTEM
            activeStore?.clear()
            activeStore = null
            com.example.core.player.PlaybackManager.cancelSleepTimer()
            com.example.core.player.PlaybackManager.stopPlayback(app)
            com.example.core.player.PlaybackManager.resetForTest()
            val dao = db.podcastChannelDao()
            dao.deleteChannel(feed1)
            dao.deleteChannel(feed2)
            dao.deleteChannel(feed3)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun `direct long press drags to reorder without menus or shake bar in Light and Dark themes`() {
        val store = androidx.lifecycle.ViewModelStore().also { activeStore = it }
        val viewModel = androidx.lifecycle.ViewModelProvider(
            store,
            androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[CastViewModel::class.java]
        viewModel.updateSortOrder("recent")
        currentAppTheme = AppTheme.DARK
        var navigatedChannelUrl: String? = null

        composeRule.setContent {
            MyApplicationTheme {
                PodcastsTabScreen(
                    viewModel = viewModel,
                    onNavigateToDiscover = {},
                    onNavigateToChannelDetails = { navigatedChannelUrl = it },
                    onNavigateToFolderDetails = {},
                    onNavigateToFolders = {},
                    onNavigateToPlaylists = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 10_000L) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            viewModel.filteredFeeds.value.size >= 3
        }
        composeRule.waitForIdle()

        val card1Tag = "podcast_channel_card_${feed1.hashCode()}"
        val card2Tag = "podcast_channel_card_${feed2.hashCode()}"
        composeRule.onNodeWithTag(card1Tag).assertIsDisplayed()
        composeRule.onNodeWithTag(card2Tag).assertIsDisplayed()

        // Stationary long-press does NOT open mark-as-read, unsubscribe, extra reorder bar, or navigate
        composeRule.onNodeWithTag(card1Tag).performTouchInput { longClick() }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("podcasts_reorder_bar").assertDoesNotExist()
        composeRule.onNodeWithTag("podcasts_reorder_actions").assertDoesNotExist()
        composeRule.onNodeWithText("Marcar como lido").assertDoesNotExist()
        composeRule.onNodeWithText("Remover subscrição").assertDoesNotExist()
        assertFalse(navigatedChannelUrl != null)

        // Switch dynamically to Light Mode and perform direct long-press + drag onto card2
        currentAppTheme = AppTheme.LIGHT
        composeRule.waitForIdle()

        val initialOrder = viewModel.filteredFeeds.value.map { it.feedUrl }
        val card1Bounds = composeRule.onNodeWithTag(card1Tag).fetchSemanticsNode().boundsInRoot
        val card2Bounds = composeRule.onNodeWithTag(card2Tag).fetchSemanticsNode().boundsInRoot
        val delta = card2Bounds.center - card1Bounds.center

        composeRule.onNodeWithTag(card1Tag).performTouchInput {
            val start = center
            down(start)
            advanceEventTime(650L)
            moveBy(delta, delayMillis = 150L)
            up()
        }
        composeRule.waitForIdle()

        val reordered = viewModel.filteredFeeds.value.map { it.feedUrl }
        assertNotEquals(initialOrder, reordered)
        assertEquals("custom", viewModel.sortOrder.value)
        composeRule.onNodeWithText("Marcar como lido").assertDoesNotExist()
        composeRule.onNodeWithText("Remover subscrição").assertDoesNotExist()
    }
}
