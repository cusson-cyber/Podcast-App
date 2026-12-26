package com.example.ui.screens

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.core.player.PlaybackManager
import com.example.data.SmartFolderCustomization
import com.example.data.SmartFolderPrefsHelper
import com.example.data.SmartFolderPrefsState
import com.example.data.database.AppDatabase
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.database.SmartFolder
import com.example.data.database.SmartFolderPodcastCrossRef
import com.example.data.database.SmartFolderRuleSpec
import com.example.data.database.SmartFolderWithPodcasts
import com.example.data.repository.SmartFolderRuleEngine
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h915dp-xxhdpi")
class PodcastsFoldersModernizationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private var activeStore: ViewModelStore? = null

    private val feed1 = "https://folders-test.example.com/tech.xml"
    private val feed2 = "https://folders-test.example.com/news.xml"

    private val ep1 = PodcastEpisode(
        id = "ft_ep_1",
        title = "Quick Tech Brief",
        description = "Short episode",
        creatorName = "Zeta Tech",
        creatorAvatar = "https://example.com/t.png",
        topic = "Tecnologia",
        audioUrl = "https://example.com/a1.mp3",
        cutStartMs = 0L,
        cutEndMs = 60_000L,
        fullDuration = "12:00",
        fullDurationMs = 720_000L,
        cutDuration = "01:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null,
        channelId = "ft_1",
        feedUrl = feed1,
        pubDateMs = System.currentTimeMillis() - 60_000L,
        isListened = false
    )
    private val ep2 = PodcastEpisode(
        id = "ft_ep_2",
        title = "Morning Headlines",
        description = "News episode",
        creatorName = "Alpha News",
        creatorAvatar = "https://example.com/n.png",
        topic = "Notícias",
        audioUrl = "https://example.com/a2.mp3",
        cutStartMs = 0L,
        cutEndMs = 60_000L,
        fullDuration = "15:00",
        fullDurationMs = 900_000L,
        cutDuration = "01:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null,
        channelId = "ft_2",
        feedUrl = feed2,
        pubDateMs = System.currentTimeMillis() - 120_000L,
        isListened = false
    )

    @Before
    fun setUp() {
        runBlocking {
            app = ApplicationProvider.getApplicationContext()
            db = AppDatabase.getDatabase(app)
            app.getSharedPreferences("smart_folder_prefs_fast", Context.MODE_PRIVATE).edit().clear().commit()
            SmartFolderPrefsHelper.saveState(app, SmartFolderPrefsState())

            db.smartFolderDao().getAllFolders().first().forEach { db.smartFolderDao().deleteFolder(it) }

            val channelDao = db.podcastChannelDao()
            channelDao.upsertChannel(
                PodcastChannel(
                    feedUrl = feed1,
                    channelId = "ft_1",
                    title = "Zeta Tech",
                    description = "Tech desc",
                    category = "Tecnologia",
                    imageUrl = "https://example.com/t.png",
                    isSubscribed = true,
                    lastUpdatedTimestamp = 5_000L
                )
            )
            channelDao.upsertChannel(
                PodcastChannel(
                    feedUrl = feed2,
                    channelId = "ft_2",
                    title = "Alpha News",
                    description = "News desc",
                    category = "Notícias",
                    imageUrl = "https://example.com/n.png",
                    isSubscribed = true,
                    lastUpdatedTimestamp = 2_000L
                )
            )
            db.episodeDao().insertEpisodes(listOf(ep1, ep2))
        }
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
            db.smartFolderDao().getAllFolders().first().forEach { db.smartFolderDao().deleteFolder(it) }
            db.podcastChannelDao().deleteChannel(feed1)
            db.podcastChannelDao().deleteChannel(feed2)
            db.episodeDao().deleteEpisode(ep1)
            db.episodeDao().deleteEpisode(ep2)
            SmartFolderPrefsHelper.saveState(app, SmartFolderPrefsState())
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun createViewModel(): CastViewModel {
        val store = ViewModelStore().also { activeStore = it }
        return ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory(app)
        )[CastViewModel::class.java]
    }

    @Test
    fun `snapshots derive dynamic mosaics unplayed time pin order and sorting modes`() {
        val channels = listOf(
            PodcastChannel(feedUrl = feed1, channelId = "ft_1", title = "Zeta Tech", description = "", category = "Tech", isSubscribed = true, lastUpdatedTimestamp = 5_000L),
            PodcastChannel(feedUrl = feed2, channelId = "ft_2", title = "Alpha News", description = "", category = "News", isSubscribed = true, lastUpdatedTimestamp = 2_000L)
        )
        val episodes = listOf(
            PodcastEpisode(
                id = "e1", title = "Ep 1", description = "", creatorName = "Zeta", creatorAvatar = "",
                topic = "Tech", audioUrl = "https://x/1.mp3", cutStartMs = 0, cutEndMs = 0,
                fullDuration = "10:00", fullDurationMs = 600_000L, cutDuration = "", youtubeUrl = "",
                likesCount = 0, sharesCount = 0, tipsCount = 0, summaryText = null,
                feedUrl = feed1, pubDateMs = System.currentTimeMillis() - 1_000L
            ),
            PodcastEpisode(
                id = "e2", title = "Ep 2", description = "", creatorName = "Alpha", creatorAvatar = "",
                topic = "News", audioUrl = "https://x/2.mp3", cutStartMs = 0, cutEndMs = 0,
                fullDuration = "15:00", fullDurationMs = 900_000L, cutDuration = "", youtubeUrl = "",
                likesCount = 0, sharesCount = 0, tipsCount = 0, summaryText = null,
                feedUrl = feed2, pubDateMs = System.currentTimeMillis() - 2_000L
            )
        )
        val ruleJson = SmartFolderRuleEngine.encodeRule(SmartFolderRuleSpec(maxDurationMinutes = 20, unplayedOnly = true))
        val dynFolder = SmartFolder(id = "dyn", title = "Expresso", ruleJson = ruleJson, isAutoGenerated = true, createdAt = 10L)
        val manFolder = SmartFolder(id = "man", title = "Manuais", isAutoGenerated = false, createdAt = 20L)

        val state = SmartFolderPrefsState(
            customizations = mapOf(
                "dyn" to SmartFolderCustomization(folderId = "dyn", colorKey = "emerald", iconKey = "bolt", isPinned = true)
            )
        )
        val snapshots = SmartFolderPrefsHelper.computeSnapshots(
            foldersWithPodcasts = listOf(
                SmartFolderWithPodcasts(manFolder, listOf(channels[0])),
                SmartFolderWithPodcasts(dynFolder, emptyList())
            ),
            prefsState = state,
            allEpisodes = episodes,
            allSubscribedChannels = channels,
            downloadedIds = emptySet(),
            completedIds = emptySet()
        )

        assertEquals("dyn", snapshots.first().folder.id)
        assertEquals(2, snapshots.first().previewPodcasts.size)
        assertEquals(2, snapshots.first().unplayedCount)
        assertEquals("25m", SmartFolderPrefsHelper.formatDurationSummary(snapshots.first().remainingDurationMs))
        assertEquals("1h 15m", SmartFolderPrefsHelper.formatDurationSummary(4_500_000L))

        val sortedAz = SmartFolderPrefsHelper.sortFolderPodcasts(channels, "az", emptyMap())
        assertEquals(listOf("Alpha News", "Zeta Tech"), sortedAz.map { it.title })

        val sortedUnplayed = SmartFolderPrefsHelper.sortFolderPodcasts(
            channels,
            "unplayed",
            mapOf(feed2 to CastViewModel.ChannelStats(unplayedCount = 7, progress = 0.2f, hasNew = false))
        )
        assertEquals("Alpha News", sortedUnplayed.first().title)
    }

    @Test
    fun `inline podcasts tab folder strip filters shows and preserves cards in dark and light themes`() {
        val viewModel = createViewModel()
        currentAppTheme = AppTheme.DARK

        composeRule.setContent {
            MyApplicationTheme {
                PodcastsTabScreen(
                    viewModel = viewModel,
                    onNavigateToDiscover = {},
                    onNavigateToChannelDetails = {},
                    onNavigateToFolderDetails = {},
                    onNavigateToFolders = {},
                    onNavigateToPlaylists = {}
                )
            }
        }

        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            viewModel.filteredFeeds.value.size >= 2
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("podcasts_folders_section").assertIsDisplayed()
        composeRule.onNodeWithTag("podcasts_folders_autogroup_pill").assertIsDisplayed()
        composeRule.onNodeWithTag("podcast_channel_card_${feed1.hashCode()}").assertIsDisplayed()

        // Create a styled manual folder and verify inline chip appears + filters feeds
        viewModel.folderCustomization.createStyledManualFolder(
            title = "Tech Curada",
            description = "Foco tech",
            colorKey = "cobalt",
            iconKey = "headphones",
            initialPodcasts = listOf(feed1)
        )

        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            viewModel.smartFoldersWithPodcasts.value.any { it.folder.title == "Tech Curada" }
        }
        val createdId = viewModel.smartFoldersWithPodcasts.value.first { it.folder.title == "Tech Curada" }.folder.id

        currentAppTheme = AppTheme.LIGHT
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("podcasts_folder_chip_$createdId").assertIsDisplayed().performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            viewModel.filteredFeeds.value.map { it.feedUrl } == listOf(feed1)
        }
        composeRule.onNodeWithTag("podcasts_active_folder_banner").assertIsDisplayed()
    }

    @Test
    fun `smart folders hub templates customization sheet and detail sort work cleanly`() {
        val viewModel = createViewModel()
        currentAppTheme = AppTheme.LIGHT
        var openedFolderId: String? = null

        composeRule.setContent {
            MyApplicationTheme {
                SmartFoldersScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onNavigateToFolderDetails = { openedFolderId = it }
                )
            }
        }

        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("smart_folder_template_morning_brief").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("smart_folder_template_morning_brief").performClick()

        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            viewModel.smartFoldersWithPodcasts.value.isNotEmpty()
        }
        val folderId = viewModel.smartFoldersWithPodcasts.value.first().folder.id

        // Toggle layout to List and filter by Dinamicas
        composeRule.onNodeWithTag("smart_folders_layout_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("smart_folders_grid").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("smart_folder_row_$folderId").assertIsDisplayed()

        composeRule.onNodeWithTag("smart_folders_layout_toggle").performClick()
        composeRule.onNodeWithTag("smart_folders_filter_dynamic").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("smart_folder_card_$folderId").assertIsDisplayed()

        // Open options sheet and customize color, icon, pin
        composeRule.onNodeWithTag("smart_folder_more_$folderId").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("smart_folder_options_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("folder_color_emerald").performClick()
        composeRule.onNodeWithTag("folder_icon_star").performClick()
        composeRule.onNodeWithTag("folder_pin_toggle").performClick()

        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val cust = viewModel.folderCustomization.prefsState.value.customizations[folderId]
            val persisted = SmartFolderPrefsHelper.getPrefsSync(app).customizations[folderId]
            cust?.colorKey == "emerald" && cust.iconKey == "star" && cust.isPinned && persisted?.isPinned == true
        }
        val finalCust = viewModel.folderCustomization.prefsState.value.customizations[folderId]
        assertEquals("emerald", finalCust?.colorKey)
        assertEquals("star", finalCust?.iconKey)
        assertTrue(finalCust?.isPinned == true)

        composeRule.onNodeWithText("Abrir").performClick()
        composeRule.waitForIdle()
        assertEquals(folderId, openedFolderId)
    }

    @Test
    fun `smart folder detail screen switches per folder sort mode`() {
        val folderId = "manual_fav_test"
        runBlocking {
            db.smartFolderDao().insertFolder(
                SmartFolder(id = folderId, title = "Favoritos", isAutoGenerated = false)
            )
            db.smartFolderDao().insertCrossRef(SmartFolderPodcastCrossRef(folderId, feed1))
            db.smartFolderDao().insertCrossRef(SmartFolderPodcastCrossRef(folderId, feed2))
        }
        val viewModel = createViewModel()

        currentAppTheme = AppTheme.DARK
        composeRule.setContent {
            MyApplicationTheme {
                SmartFolderDetailScreen(
                    viewModel = viewModel,
                    folderId = folderId,
                    onBack = {},
                    onNavigateToChannelDetails = {}
                )
            }
        }

        composeRule.waitUntil(10_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("folder_detail_list").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("folder_detail_list").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_sort_az").performClick()
        composeRule.waitUntil(5_000L) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            viewModel.folderCustomization.prefsState.value.customizations[folderId]?.sortMode == "az"
        }
        composeRule.onAllNodesWithText("Alpha News").onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText("Zeta Tech").onFirst().assertIsDisplayed()
    }
}
