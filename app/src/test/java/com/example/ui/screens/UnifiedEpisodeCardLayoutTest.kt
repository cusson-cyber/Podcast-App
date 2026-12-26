package com.example.ui.screens

import android.app.Application
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.core.player.PlaybackManager
import com.example.data.database.AppDatabase
import com.example.data.database.PodcastEpisode
import com.example.data.repository.DownloadManager
import com.example.ui.components.PlaybackState
import com.example.ui.components.PlaylistDetailContent
import com.example.ui.components.UnifiedEpisodeRowCard
import com.example.ui.components.resolvePlaybackState
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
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
class UnifiedEpisodeCardLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private var activeViewModelStore: androidx.lifecycle.ViewModelStore? = null

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        com.example.core.ai.FirebaseAiEngine.resetForTest()
        if (FirebaseApp.getApps(app).isEmpty()) {
            FirebaseApp.initializeApp(
                app,
                FirebaseOptions.Builder()
                    .setApplicationId("1:123456789012:android:test")
                    .setApiKey("test-api-key")
                    .setProjectId("test-project")
                    .build()
            )
        }
    }

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
        activeViewModelStore?.clear()
        activeViewModelStore = null
        PlaybackManager.cancelSleepTimer()
        PlaybackManager.stopPlayback(app)
        PlaybackManager.resetForTest()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun episode(
        id: String,
        title: String = "Episódio $id",
        creatorName: String = "Criador $id",
        positionMs: Long = 120_000L,
        durationMs: Long = 600_000L,
        isListened: Boolean = false,
        isDownloaded: Boolean = false,
        localFilePath: String? = null,
        pubDateMs: Long = 1_700_000_000_000L
    ) = PodcastEpisode(
        id = id,
        title = title,
        description = "Descrição de teste para $title",
        creatorName = creatorName,
        creatorAvatar = "",
        topic = "Tecnologia",
        audioUrl = "https://example.com/$id.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "10:00",
        fullDurationMs = durationMs,
        cutDuration = "10:00",
        youtubeUrl = "https://youtube.com/watch?v=$id",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null,
        playbackPositionMs = positionMs,
        isListened = isListened,
        isDownloaded = isDownloaded,
        localFilePath = localFilePath,
        pubDateMs = pubDateMs
    )

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(tag).assertIsDisplayed()
    }

    @Test
    fun `resolvePlaybackState clamps progress safely and preserves Ouvido completion rules`() {
        val midEpisode = episode(id = "mid", positionMs = 300_000L, durationMs = 600_000L)
        val midState = resolvePlaybackState(midEpisode) as PlaybackState.InProgress
        assertEquals(50, midState.progressPercent)
        assertTrue(midState.minutesRemaining >= 1)

        val almostEnd = episode(id = "near", positionMs = 595_000L, durationMs = 600_000L)
        assertTrue(resolvePlaybackState(almostEnd) is PlaybackState.Completed)

        val markedById = resolvePlaybackState(
            episode(id = "by_id", positionMs = 0L, durationMs = 600_000L),
            completedEpisodeIds = setOf("by_id")
        )
        assertTrue(markedById is PlaybackState.Completed)
    }

    @Test
    fun `UnifiedEpisodeRowCard and EpisodeRowItem share ChannelDetails action hierarchy in Light theme`() {
        currentAppTheme = AppTheme.LIGHT
        val epUnified = episode(id = "unified_1")
        val epChannel = episode(id = "channel_1")
        var playClicks = 0
        var queueState by mutableStateOf(false)
        var markPlayedClicks = 0
        var archiveState by mutableStateOf(false)
        var downloadClicks = 0

        composeRule.setContent {
            MyApplicationTheme {
                Column {
                    UnifiedEpisodeRowCard(
                        episode = epUnified,
                        playbackState = resolvePlaybackState(epUnified),
                        isDownloaded = false,
                        isDownloading = false,
                        isQueued = queueState,
                        isArchived = archiveState,
                        showCreatorName = true,
                        contextBadgeText = "IA",
                        onPlay = { playClicks++ },
                        onPlayNext = {},
                        onToggleQueue = { queueState = !queueState },
                        onAddToQueue = { queueState = true },
                        onRemoveFromQueue = { queueState = false },
                        onMarkAsPlayed = { markPlayedClicks++ },
                        onToggleArchive = { archiveState = !archiveState },
                        onInfo = {},
                        onDownload = { downloadClicks++ }
                    )

                    EpisodeRowItem(
                        episode = epChannel,
                        channelImageUrl = null,
                        playbackState = resolvePlaybackState(epChannel),
                        isDownloaded = false,
                        isDownloading = false,
                        isQueued = false,
                        isArchived = false,
                        onPlay = {},
                        onPlayNext = {},
                        onToggleQueue = {},
                        onAddToQueue = {},
                        onRemoveFromQueue = {},
                        onMarkAsPlayed = {},
                        onToggleArchive = {},
                        onInfo = {},
                        onDownload = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()

        listOf("unified_1", "channel_1").forEach { id ->
            composeRule.onNodeWithTag("episode_card_$id").assertIsDisplayed()
            composeRule.onNodeWithTag("episode_play_button_$id").assertIsDisplayed()
            composeRule.onNodeWithTag("episode_queue_action_$id").assertIsDisplayed()
            composeRule.onNodeWithTag("episode_played_action_$id").assertIsDisplayed()
            composeRule.onNodeWithTag("episode_archive_action_$id").assertIsDisplayed()
            composeRule.onNodeWithTag("episode_download_action_$id").assertIsDisplayed()
            composeRule.onNodeWithTag("episode_youtube_action_$id").assertIsDisplayed()
            composeRule.onNodeWithTag("episode_quick_actions_$id").assertIsDisplayed()
        }

        composeRule.onNodeWithTag("episode_queue_action_unified_1").assertTextContains("Fila")
        composeRule.onNodeWithTag("episode_played_action_unified_1").assertTextContains("Ouvido")
        composeRule.onNodeWithTag("episode_archive_action_unified_1").assertTextContains("Arquivo")
        composeRule.onNodeWithTag("episode_youtube_action_unified_1").assertTextContains("YouTube")

        composeRule.onNodeWithTag("episode_play_button_unified_1").performClick()
        composeRule.onNodeWithTag("episode_queue_action_unified_1").performClick()
        composeRule.onNodeWithTag("episode_played_action_unified_1").performClick()
        composeRule.onNodeWithTag("episode_archive_action_unified_1").performClick()
        composeRule.onNodeWithTag("episode_download_action_unified_1").performClick()
        composeRule.waitForIdle()

        assertEquals(1, playClicks)
        assertEquals(1, markPlayedClicks)
        assertEquals(1, downloadClicks)
        composeRule.onNodeWithTag("episode_queue_action_unified_1").assertTextContains("Na fila")
        composeRule.onNodeWithTag("episode_archive_action_unified_1").assertTextContains("Arquivado")
    }

    @Test
    fun `PlaylistDetailContent renders UnifiedEpisodeRowCard with play and remove actions in Dark theme`() {
        currentAppTheme = AppTheme.DARK
        val ep = episode(id = "pl_ep_1", title = "Episódio Playlist")
        var playedId: String? = null
        var removedId: String? = null

        composeRule.setContent {
            MyApplicationTheme {
                PlaylistDetailContent(
                    title = "Minha Playlist",
                    episodes = listOf(ep),
                    onPlay = {},
                    onRemoveEpisode = { removedId = it },
                    onDismiss = {},
                    onPlayEpisode = { playedId = it.id }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("episode_card_pl_ep_1").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_play_button_pl_ep_1").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_queue_action_pl_ep_1").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_played_action_pl_ep_1").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_archive_action_pl_ep_1").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_youtube_action_pl_ep_1").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_remove_playlist_action_pl_ep_1")
            .assertIsDisplayed()
            .assertTextContains("Remover")

        composeRule.onNodeWithTag("episode_play_button_pl_ep_1").performClick()
        composeRule.onNodeWithTag("episode_remove_playlist_action_pl_ep_1").performClick()
        composeRule.waitForIdle()

        assertEquals("pl_ep_1", playedId)
        assertEquals("pl_ep_1", removedId)
    }

    @Test
    fun `FiltersScreen renders unified episode cards for Para Voce IA, Downloads, and Episodios Recentes in Light theme`() {
        verifyFiltersUnifiedSections(AppTheme.LIGHT)
    }

    @Test
    fun `FiltersScreen renders unified episode cards for Para Voce IA, Downloads, and Episodios Recentes in Dark theme`() {
        verifyFiltersUnifiedSections(AppTheme.DARK)
    }

    private fun verifyFiltersUnifiedSections(theme: AppTheme) {
        currentAppTheme = theme
        val recId = "rec_fy_${theme.name}"
        val dlId = "dl_ep_${theme.name}"
        val recentId = "recent_ep_${theme.name}"
        val now = System.currentTimeMillis()

        val dlFile = DownloadManager(app).getLocalFileForEpisode(dlId).apply {
            parentFile?.mkdirs()
            writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        val dao = AppDatabase.getDatabase(app).episodeDao()
        runBlocking {
            dao.insertEpisodes(
                listOf(
                    episode(id = recId, title = "Recomendado IA $theme", isDownloaded = false, pubDateMs = now),
                    episode(
                        id = dlId,
                        title = "Download Offline $theme",
                        isDownloaded = true,
                        localFilePath = dlFile.absolutePath,
                        pubDateMs = now - 500L
                    ),
                    episode(id = recentId, title = "Recente $theme", isDownloaded = false, pubDateMs = now - 1_000L)
                )
            )
        }

        val store = androidx.lifecycle.ViewModelStore().also { activeViewModelStore = it }
        val viewModel = androidx.lifecycle.ViewModelProvider(
            store,
            androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[CastViewModel::class.java]

        composeRule.setContent {
            MyApplicationTheme {
                Column(modifier = Modifier.fillMaxSize()) {
                    FiltersScreen(
                        viewModel = viewModel,
                        onPlayEpisode = {},
                        onNavigateToChannelDetails = {},
                        onNavigateToPlaylists = {},
                        onNavigateToLiveRoom = {}
                    )
                }
            }
        }

        val verticalList = SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)
        val filterChipRow = hasTestTag("filters_chip_row")

        // 1. Para Você (IA) on "Todos"
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.recommendationsForYou.value.any { it.id == recId } &&
                viewModel.dailyBriefing.value != null &&
                !viewModel.isLoadingBriefing.value
        }
        composeRule.onNode(verticalList).performScrollToNode(hasTestTag("episode_card_$recId"))
        waitForTag("episode_card_$recId")
        composeRule.onNode(verticalList).performScrollToNode(hasTestTag("episode_play_button_$recId"))
        composeRule.onNodeWithTag("episode_play_button_$recId").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_queue_action_$recId").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_played_action_$recId").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_archive_action_$recId").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_youtube_action_$recId").assertIsDisplayed()

        // 2. Downloads tab
        composeRule.onNode(verticalList).performScrollToNode(filterChipRow)
        composeRule.onNode(filterChipRow).performScrollToNode(hasText("Downloads"))
        composeRule.onNodeWithText("Downloads").performClick()
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("Não tem nenhum episódio baixado").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNode(verticalList).performScrollToNode(hasTestTag("episode_card_$dlId"))
        waitForTag("episode_card_$dlId")
        composeRule.onNode(verticalList).performScrollToNode(hasTestTag("episode_play_button_$dlId"))
        composeRule.onNodeWithTag("episode_play_button_$dlId").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_queue_action_$dlId").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_played_action_$dlId").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_archive_action_$dlId").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_youtube_action_$dlId").assertIsDisplayed()

        // 3. Episódios Recentes tab
        composeRule.onNode(verticalList).performScrollToNode(filterChipRow)
        composeRule.onNode(filterChipRow).performScrollToNode(hasText("Episódios"))
        composeRule.onNodeWithText("Episódios").performClick()
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("Nenhum episódio encontrado").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNode(verticalList).performScrollToNode(hasText("Episódios Recentes"))
        composeRule.onNode(verticalList).performScrollToNode(hasTestTag("episode_card_$recentId"))
        waitForTag("episode_card_$recentId")
        composeRule.onNode(verticalList).performScrollToNode(hasTestTag("episode_play_button_$recentId"))
        composeRule.onNodeWithTag("episode_play_button_$recentId").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_queue_action_$recentId").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_played_action_$recentId").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_archive_action_$recentId").assertIsDisplayed()
        composeRule.onNodeWithTag("episode_youtube_action_$recentId").assertIsDisplayed()
    }
}
