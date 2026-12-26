package com.example.ui.screens

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.feature.foryou.ForYouFeedOriginState
import com.example.feature.foryou.ForYouScreen
import com.example.feature.foryou.PodcastRecommendation
import com.example.feature.foryou.RecommendationSourceType
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class ForYouCategoryFilterAndNoticeUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var userPrefs: UserPreferencesRepository
    private val storesToClear = mutableListOf<ViewModelStore>()

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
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
        userPrefs = UserPreferencesRepository(app)
        runBlocking {
            userPrefs.updateDataSaverEnabled(true)
            userPrefs.saveForYouSelectedCategory("Todos")
        }
    }

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
        storesToClear.forEach { it.clear() }
        storesToClear.clear()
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

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(tag).assertIsDisplayed()
    }

    @Test
    fun `pocket casts all categories picker filters strictly and persists chosen topic in Light theme`() {
        currentAppTheme = AppTheme.LIGHT
        val viewModel = createViewModel()
        val religionRec = PodcastRecommendation(
            id = "rel_1",
            title = "Evangelho e Teologia Hoje",
            author = "Rádio Fé",
            category = "Religião & Teologia",
            theme = "Teologia",
            lang = "pt",
            region = "Portugal",
            audio = "https://example.com/rel.mp3",
            imageUrl = "",
            description = "Reflexão espiritual.",
            fullDurationMs = 900_000L
        )
        val financeRec = PodcastRecommendation(
            id = "fin_1",
            title = "Poupança e ETFs sem Mistério",
            author = "Capital Claro",
            category = "Finanças",
            theme = "Finanças",
            lang = "pt",
            region = "Brasil",
            audio = "https://example.com/fin.mp3",
            imageUrl = "",
            description = "Finanças pessoais e bolsa.",
            fullDurationMs = 720_000L
        )
        viewModel.setTestRecommendations(listOf(religionRec, financeRec))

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

        waitForTag("foryou_all_categories_btn")
        composeRule.onNodeWithText("All categories").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("foryou_duration_long").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("foryou_ai_hook_toggle").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("Stream Indisponível").fetchSemanticsNodes().isEmpty())

        composeRule.onNodeWithTag("foryou_all_categories_btn").performClick()
        shadowOf(Looper.getMainLooper()).idle()
        waitForTag("foryou_category_picker_sheet")
        waitForTag("foryou_category_option_Religião & Teologia")
        waitForTag("foryou_category_option_Finanças")
        waitForTag("foryou_category_option_Educação & Crianças")

        composeRule.onNodeWithTag("foryou_category_option_Religião & Teologia").performClick()
        shadowOf(Looper.getMainLooper()).idle()

        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("Religião & Teologia").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Evangelho e Teologia Hoje").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Poupança e ETFs sem Mistério").fetchSemanticsNodes().isEmpty())

        val persistedCategory = runBlocking { userPrefs.forYouSelectedCategoryFlow.first() }
        assertEquals("Religião & Teologia", persistedCategory)

        // Verify a newly created CastViewModel restores the saved topic until user changes it
        val restoredViewModel = createViewModel()
        val deadline = System.currentTimeMillis() + 5_000L
        while (restoredViewModel.selectedCategory.value != "Religião & Teologia" && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertEquals("Religião & Teologia", restoredViewModel.selectedCategory.value)
    }

    @Test
    fun `external repository notice banner auto hides after 5s into notifications button next to refresh in Dark theme`() {
        currentAppTheme = AppTheme.DARK
        val viewModel = createViewModel()
        val externalKidsRec = PodcastRecommendation(
            id = "ext_kids_1",
            title = "Histórias Infantis do Bosques",
            author = "Mundo Criança",
            category = "Educação & Crianças",
            theme = "Educação & Crianças",
            lang = "pt",
            region = "Externo",
            audio = "https://example.com/kids.mp3",
            imageUrl = "",
            description = "Contos educativos para crianças.",
            fullDurationMs = 600_000L,
            recommendationReason = "Fora do LydraCast · Apple Podcasts",
            sourceType = RecommendationSourceType.EXTERNAL_REPOSITORY,
            isExternalSource = true
        )
        viewModel.setTestRecommendations(listOf(externalKidsRec))
        viewModel.forYouExternal.setExternalOriginStateForTest(
            ForYouFeedOriginState(
                activeCategory = "Educação & Crianças",
                isSearchingExternal = false,
                isUsingExternalCatalog = true,
                externalNoticeMessage = "Conteúdo encontrado fora do repositório LydraCast",
                externalResultCount = 1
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

        waitForTag("foryou_notifications_btn")
        waitForTag("foryou_refresh_btn")
        waitForTag("foryou_external_notice_banner")
        waitForTag("foryou_external_card_badge")
        composeRule.onNodeWithText("Conteúdo encontrado fora do repositório LydraCast").assertIsDisplayed()
        composeRule.onNodeWithText("Fora do LydraCast").assertIsDisplayed()

        // After 5 seconds, the notification box auto-hides into the notifications button beside Refresh
        composeRule.mainClock.advanceTimeBy(5_500L)
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("foryou_external_notice_banner").fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("foryou_notifications_badge_dot", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("foryou_notifications_badge_dot", useUnmergedTree = true).assertIsDisplayed()

        // Tapping the notifications button restores the notice box on demand
        composeRule.onNodeWithTag("foryou_notifications_btn").performClick()
        shadowOf(Looper.getMainLooper()).idle()
        waitForTag("foryou_external_notice_banner")
        composeRule.onNodeWithText("Conteúdo encontrado fora do repositório LydraCast").assertIsDisplayed()
        assertTrue(
            composeRule.onAllNodesWithTag("foryou_notifications_badge_dot", useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun `ai summary button opens embedded ai hook panel and category picker handles empty reset`() {
        currentAppTheme = AppTheme.LIGHT
        val viewModel = createViewModel()
        val shortPtRec = PodcastRecommendation(
            id = "fin_pt_short",
            title = "Finanças Rápidas",
            author = "Economia Viva",
            category = "Finanças",
            theme = "Finanças",
            lang = "pt",
            region = "Portugal",
            audio = "https://example.com/short.mp3",
            imageUrl = "",
            description = "Dicas práticas de orçamento mensal em menos de dez minutos.",
            fullDurationMs = 480_000L
        )
        viewModel.setTestRecommendations(listOf(shortPtRec))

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

        waitForTag("foryou_ai_summary_btn")
        composeRule.onNodeWithTag("foryou_ai_summary_btn").performClick()
        shadowOf(Looper.getMainLooper()).idle()

        waitForTag("foryou_ai_hook_card")
        composeRule.onNodeWithText("Resumo Inteligente por IA").assertIsDisplayed()
        composeRule.onNodeWithText("POR QUE OUVIR? (IA)").assertIsDisplayed()
        waitForTag("foryou_key_moment_btn")
        waitForTag("foryou_more_like_this_btn")
        composeRule.onNodeWithTag("foryou_more_like_this_btn").performClick()
        shadowOf(Looper.getMainLooper()).idle()

        // Switch via category picker to a category with no local match, verify empty state and reset
        viewModel.updateSelectedCategory("Educação & Crianças")
        shadowOf(Looper.getMainLooper()).idle()
        waitForTag("foryou_empty_category_state")

        composeRule.onNodeWithTag("foryou_reset_category_btn").performClick()
        shadowOf(Looper.getMainLooper()).idle()
        waitForTag("foryou_ai_summary_btn")
        composeRule.onNodeWithText("Finanças Rápidas").assertIsDisplayed()
    }
}
