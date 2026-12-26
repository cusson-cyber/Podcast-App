package com.example.feature.foryou

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.data.api.NavigationStagingCache
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastFeedDiscoveryHelper
import com.example.ui.viewmodel.CastViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
class ForYouSilentAppendAndAnchorTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private val storesToClear = mutableListOf<ViewModelStore>()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        NavigationStagingCache.clear()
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
        runBlocking {
            val prefs = UserPreferencesRepository(app)
            prefs.updateDataSaverEnabled(true)
            prefs.saveForYouSelectedCategory("Todos")
        }
    }

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
        storesToClear.forEach { it.clear() }
        storesToClear.clear()
        NavigationStagingCache.clear()
        PlaybackManager.cancelSleepTimer()
        PlaybackManager.stopPlayback(app)
        PlaybackManager.resetForTest()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun createViewModel(): CastViewModel {
        val store = ViewModelStore().also { storesToClear.add(it) }
        return ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[CastViewModel::class.java]
    }

    private fun sampleRec(
        id: String,
        title: String = "Episódio $id",
        category: String = "Finanças",
        imageUrl: String = "https://cdn.example.com/$id.jpg",
        summaryText: String? = null
    ) = PodcastRecommendation(
        id = id,
        title = title,
        author = "Autor $id",
        category = category,
        theme = category,
        lang = "pt",
        region = "PT",
        audio = "https://cdn.example.com/$id.mp3",
        imageUrl = imageUrl,
        description = "Descrição completa de $title",
        feedUrl = "https://cdn.example.com/feed_$id.xml",
        fullDurationMs = 600_000L,
        summaryText = summaryText
    )

    @Test
    fun `mergeFeedPreservingExisting keeps existing order and visual artwork immutable while appending new items and staging playback`() {
        val existing = listOf(
            sampleRec("ep_1", imageUrl = "https://cdn.example.com/original_1.jpg"),
            sampleRec("ep_2", imageUrl = "https://cdn.example.com/original_2.jpg")
        )
        val incoming = listOf(
            sampleRec("ep_new_first", title = "Novo Primeiro"),
            sampleRec("ep_2", title = "Alterado", imageUrl = "https://cdn.example.com/changed_2.jpg", summaryText = "Novo resumo"),
            sampleRec("ep_3", title = "Terceiro Novo"),
            sampleRec("ep_1", title = "Alterado 1", imageUrl = "https://cdn.example.com/changed_1.jpg"),
            sampleRec("ep_3", title = "Duplicado 3")
        )

        val merged = CastFeedDiscoveryHelper.mergeFeedPreservingExisting(
            existing = existing,
            incoming = incoming,
            blacklistedShowIds = emptySet(),
            activeCategory = "Todos"
        )
        CastFeedDiscoveryHelper.stageRecommendationsForImmediatePlayback(merged)

        assertEquals(listOf("ep_1", "ep_2", "ep_new_first", "ep_3"), merged.map { it.id })
        assertEquals("https://cdn.example.com/original_1.jpg", merged[0].imageUrl)
        assertEquals("https://cdn.example.com/original_2.jpg", merged[1].imageUrl)
        assertEquals("Novo resumo", merged[1].summaryText)
        assertNotNull(NavigationStagingCache.getEpisode("ep_new_first"))
        assertNotNull(NavigationStagingCache.getEpisode("ep_3"))
    }

    private fun verifyAnchoringAndSilentAppend(theme: AppTheme) {
        currentAppTheme = theme
        val viewModel = createViewModel()
        val rec1 = sampleRec("a1", title = "Episódio Inicial Um", category = "Finanças")
        val rec2 = sampleRec("a2", title = "Episódio Ancorado Dois", category = "Finanças")
        val rec3 = sampleRec("a3", title = "Episódio Silencioso Três", category = "Finanças")
        val recPre = sampleRec("a0", title = "Episódio Externo Novo", category = "Finanças")

        viewModel.setTestRecommendations(listOf(rec1, rec2))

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
            composeRule.onAllNodesWithText("Episódio Inicial Um").fetchSemanticsNodes().isNotEmpty()
        }

        // Swipe to rec2
        composeRule.onNodeWithText("Episódio Inicial Um").performTouchInput { swipeLeft() }
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.activeRecommendationIndex.value == 1 &&
                composeRule.onAllNodesWithText("Episódio Ancorado Dois").fetchSemanticsNodes().isNotEmpty()
        }

        // Simulate silent append AND an intrusive prepend -> active card stays anchored on rec2
        viewModel.setTestRecommendations(listOf(recPre, rec1, rec2, rec3))
        viewModel.forYouExternal.setExternalOriginStateForTest(
            ForYouFeedOriginState(
                activeCategory = "Finanças",
                isSearchingExternal = true
            )
        )
        shadowOf(Looper.getMainLooper()).idle()

        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("Episódio Ancorado Dois").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Episódio Ancorado Dois").assertIsDisplayed()
        // Searching banner must not flash over already-playable cards
        assertTrue(composeRule.onAllNodesWithTag("foryou_external_notice_banner").fetchSemanticsNodes().isEmpty())
        assertEquals(2, viewModel.activeRecommendationIndex.value)

        // Open Queue sheet and verify appended episode rec3 is present in upcoming list
        composeRule.onNodeWithContentDescription("Fila").performClick()
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            val sheetOpen = composeRule.onAllNodesWithText("Histórico").fetchSemanticsNodes().isNotEmpty()
            val matches = composeRule.onAllNodesWithText("Episódio Silencioso Três")
            val count = matches.fetchSemanticsNodes().size
            sheetOpen && (0 until count).any { idx ->
                runCatching { matches[idx].assertIsDisplayed() }.isSuccess
            }
        }
        composeRule.onNodeWithText("Histórico").assertIsDisplayed()
        val rec3Nodes = composeRule.onAllNodesWithText("Episódio Silencioso Três")
        val rec3Count = rec3Nodes.fetchSemanticsNodes().size
        assertTrue(
            "Appended episode rec3 should be displayed in QueueBottomSheet",
            (0 until rec3Count).any { idx -> runCatching { rec3Nodes[idx].assertIsDisplayed() }.isSuccess }
        )
    }

    @Test
    fun `ForYou anchors active episode across background updates and appends to queue cleanly in Light theme`() {
        verifyAnchoringAndSilentAppend(AppTheme.LIGHT)
    }

    @Test
    fun `ForYou anchors active episode across background updates and appends to queue cleanly in Dark theme`() {
        verifyAnchoringAndSilentAppend(AppTheme.DARK)
    }
}
