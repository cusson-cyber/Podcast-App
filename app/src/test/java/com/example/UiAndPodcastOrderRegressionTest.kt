package com.example

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.data.database.AppDatabase
import com.example.data.database.PodcastChannel
import com.example.data.repository.CastRepository
import com.example.data.repository.RemoteConfigRepository
import com.example.data.rss.RssParser
import com.example.feature.foryou.ForYouScreen
import com.example.feature.foryou.PodcastRecommendation
import com.example.ui.screens.FiltersScreen
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastChannelAndFilterDelegate
import com.example.ui.viewmodel.CastViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class UiAndPodcastOrderRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private var activeStore: ViewModelStore? = null

    private val feedA = "https://frozen-order.example.com/a.xml"
    private val feedB = "https://frozen-order.example.com/b.xml"
    private val feedC = "https://frozen-order.example.com/c.xml"

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        db = AppDatabase.getDatabase(app)
        app.getSharedPreferences("castflow_fast_prefs", Context.MODE_PRIVATE)
            .edit()
            .remove("podcasts_sort_order")
            .apply()
    }

    @After
    fun tearDown() {
        runBlocking {
            currentAppTheme = AppTheme.SYSTEM
            activeStore?.clear()
            activeStore = null
            PlaybackManager.cancelSleepTimer()
            PlaybackManager.stopPlayback(app)
            PlaybackManager.resetForTest()
            val dao = db.podcastChannelDao()
            dao.deleteChannel(feedA)
            dao.deleteChannel(feedB)
            dao.deleteChannel(feedC)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun `podcast positions are recorded by default and never change when background sync updates timestamps`() = runBlocking {
        val dao = db.podcastChannelDao()
        val chA = PodcastChannel(feedUrl = feedA, channelId = "f_a", title = "Show A", description = "Desc A", category = "Tech", isSubscribed = true, lastUpdatedTimestamp = 3_000L)
        val chB = PodcastChannel(feedUrl = feedB, channelId = "f_b", title = "Show B", description = "Desc B", category = "Tech", isSubscribed = true, lastUpdatedTimestamp = 2_000L)
        val chC = PodcastChannel(feedUrl = feedC, channelId = "f_c", title = "Show C", description = "Desc C", category = "Tech", isSubscribed = true, lastUpdatedTimestamp = 1_000L)
        dao.upsertChannel(chA)
        dao.upsertChannel(chB)
        dao.upsertChannel(chC)

        val prefs = UserPreferencesRepository(app)
        prefs.updatePodcastsCustomOrder(emptyList())
        app.getSharedPreferences("castflow_fast_prefs", Context.MODE_PRIVATE).edit().remove("podcasts_sort_order").apply()

        val repo = CastRepository(app, RemoteConfigRepository(app), RssParser())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val delegate = CastChannelAndFilterDelegate(
            application = app,
            scope = scope,
            repository = repo,
            remoteConfigRepository = RemoteConfigRepository(app),
            userPrefs = prefs,
            collectionFolders = MutableStateFlow(emptyList()),
            autoDownloadSubscribed = { false },
            runAutoDownloadIfEnabled = {},
            onAddCuratedChannel = {},
            onMarkEpisodeRemoved = {},
            onRemoveFromWaitingList = {},
            onStopPlaybackIfEpisodeId = {}
        )

        val collector = CoroutineScope(Dispatchers.Default).launch { delegate.filteredFeeds.collect {} }
        try {
            val deadline = System.currentTimeMillis() + 5_000L
            while (System.currentTimeMillis() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                if (delegate.filteredFeeds.value.count { it.feedUrl.startsWith("https://frozen-order.example.com/") } == 3 &&
                    delegate.podcastsCustomOrder.value.containsAll(listOf(feedA, feedB, feedC))
                ) break
                delay(25L)
            }

            assertEquals("custom", delegate.sortOrder.value)
            assertEquals(
                listOf(feedA, feedB, feedC),
                delegate.filteredFeeds.value.map { it.feedUrl }.filter { it.startsWith("https://frozen-order.example.com/") }
            )

            // Simulate background sync updating chC's lastUpdatedTimestamp to be newest
            dao.upsertChannel(chC.copy(lastUpdatedTimestamp = 999_999L))
            delay(150L)
            shadowOf(Looper.getMainLooper()).idle()

            // Positions MUST NOT change automatically
            assertEquals(
                listOf(feedA, feedB, feedC),
                delegate.filteredFeeds.value.map { it.feedUrl }.filter { it.startsWith("https://frozen-order.example.com/") }
            )

            // Manual reorder changes order and saves it
            delegate.reorderSubscribedChannels(feedC, feedA)
            delay(100L)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(
                listOf(feedC, feedA, feedB),
                delegate.filteredFeeds.value.map { it.feedUrl }.filter { it.startsWith("https://frozen-order.example.com/") }
            )
        } finally {
            collector.cancel()
            scope.coroutineContext[Job]?.cancel()
        }
    }

    @Test
    fun `Biblioteca screen hides global search button`() {
        val store = ViewModelStore().also { activeStore = it }
        val viewModel = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[CastViewModel::class.java]

        composeRule.setContent {
            MyApplicationTheme {
                FiltersScreen(
                    viewModel = viewModel,
                    onPlayEpisode = {},
                    onNavigateToChannelDetails = {},
                    onNavigateToPlaylists = {},
                    onNavigateToLiveRoom = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("filters_magic_mix_button").assertIsDisplayed()
        composeRule.onNodeWithTag("filters_global_search_button").assertDoesNotExist()
    }

    @Test
    fun `ForYou screen hides Autoplay label and keeps switch button`() {
        val store = ViewModelStore().also { activeStore = it }
        val viewModel = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[CastViewModel::class.java]

        viewModel.setTestRecommendations(
            listOf(
                PodcastRecommendation(
                    id = "autoplay_ui_test",
                    title = "Episódio Teste",
                    author = "Autor Teste",
                    category = "Tecnologia",
                    theme = "Tecnologia",
                    lang = "pt",
                    region = "Portugal",
                    audio = "https://example.com/audio.mp3",
                    imageUrl = ""
                )
            )
        )

        composeRule.setContent {
            MyApplicationTheme {
                ForYouScreen(
                    viewModel = viewModel,
                    activeTab = "feed",
                    onOpenFullPlayer = {},
                    onNavigateToPodcast = {}
                )
            }
        }
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("foryou_autoplay_switch").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("foryou_autoplay_switch").assertIsDisplayed()
        composeRule.onNodeWithText("Autoplay").assertDoesNotExist()
    }
}
