package com.example.ui.screens

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.AppDatabase
import com.example.data.database.PodcastChannel
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChannelDetailsErrorRemoveTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private var activeStore: androidx.lifecycle.ViewModelStore? = null
    private val brokenFeedUrl = "http://127.0.0.1:1/empty-feed.xml"

    @Before
    fun setUp() {
        runBlocking {
            app = ApplicationProvider.getApplicationContext()
            db = AppDatabase.getDatabase(app)
            db.podcastChannelDao().upsertChannel(
                PodcastChannel(
                    feedUrl = brokenFeedUrl,
                    channelId = "broken_ch_1",
                    title = "Podcast Sem Episódios",
                    description = "Feed quebrado",
                    category = "Tecnologia",
                    isSubscribed = true,
                    lastUpdatedTimestamp = 5_000L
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
            db.podcastChannelDao().deleteChannel(brokenFeedUrl)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun `rss error shows remove podcast option alongside back and retry and removes subscribed channel`() {
        val store = androidx.lifecycle.ViewModelStore().also { activeStore = it }
        val viewModel = androidx.lifecycle.ViewModelProvider(
            store,
            androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[CastViewModel::class.java]
        currentAppTheme = AppTheme.DARK
        var backCalled = false

        composeRule.setContent {
            MyApplicationTheme {
                ChannelDetailsScreen(
                    channelUrl = brokenFeedUrl,
                    viewModel = viewModel,
                    onBack = { backCalled = true },
                    onPlayEpisode = {},
                    onEpisodeDetail = {}
                )
            }
        }

        composeRule.waitUntil(timeoutMillis = 8000L) {
            !viewModel.isLoadingRss.value && viewModel.rssError.value != null
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Voltar").assertIsDisplayed()
        composeRule.onNodeWithText("Tentar novamente").assertIsDisplayed()
        composeRule.onNodeWithTag("channel_remove_podcast_button").assertIsDisplayed()
        composeRule.onNodeWithText("Remover podcast").assertIsDisplayed()

        composeRule.onNodeWithTag("channel_remove_podcast_button").performClick()

        composeRule.waitUntil(timeoutMillis = 5000L) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            backCalled && viewModel.subscribedChannels.value.none { it.feedUrl == brokenFeedUrl }
        }

        assertTrue(backCalled)
        assertFalse(viewModel.subscribedChannels.value.any { it.feedUrl == brokenFeedUrl })
    }
}
