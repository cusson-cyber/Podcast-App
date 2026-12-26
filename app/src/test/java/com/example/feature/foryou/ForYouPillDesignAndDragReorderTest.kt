package com.example.feature.foryou

import android.app.Application
import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.data.UserStatsAndLibraryPrefsHelper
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
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class ForYouPillDesignAndDragReorderTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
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
        runBlocking {
            val prefs = UserPreferencesRepository(app)
            prefs.updateDataSaverEnabled(true)
            prefs.saveForYouSelectedCategory("Todos")
            UserStatsAndLibraryPrefsHelper.saveForYouCategoryOrder(app, emptyList())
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

    private fun verifyUniformPillsAndDragReorder(theme: AppTheme) {
        currentAppTheme = theme
        val viewModel = createViewModel()
        val rec = PodcastRecommendation(
            id = "pill_rec_1",
            title = "Inovação e Negócios Globais",
            author = "Podcast Horizonte",
            category = "Negócios & Empreendedorismo",
            theme = "Negócios & Empreendedorismo",
            lang = "pt",
            region = "PT",
            audio = "https://cdn.example.com/pill_rec_1.mp3",
            imageUrl = "",
            description = "Análise semanal.",
            fullDurationMs = 700_000L
        )
        viewModel.setTestRecommendations(listOf(rec))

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
        waitForTag("foryou_filters_menu_btn")

        val catBounds = composeRule.onNodeWithTag("foryou_all_categories_btn").getUnclippedBoundsInRoot()
        val filterBounds = composeRule.onNodeWithTag("foryou_filters_menu_btn").getUnclippedBoundsInRoot()
        val catHeight = catBounds.bottom - catBounds.top
        val filterHeight = filterBounds.bottom - filterBounds.top
        assertTrue("Category pill height must be >= 48dp (was $catHeight)", catHeight >= 48.dp)
        assertTrue("Filter pill height must be >= 48dp (was $filterHeight)", filterHeight >= 48.dp)
        assertTrue("Category and Filter pills must share uniform height", abs((catHeight - filterHeight).value) <= 1f)
        assertTrue("Category and Filter pills must align vertically", abs((catBounds.top - filterBounds.top).value) <= 1f)

        // Open filters sheet and verify uniform >= 48dp quick-filter pills
        composeRule.onNodeWithTag("foryou_filters_menu_btn").performClick()
        shadowOf(Looper.getMainLooper()).idle()
        waitForTag("foryou_filters_picker_sheet")
        composeRule.onNodeWithTag("foryou_lang_option_PT").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("foryou_dur_option_SHORT").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("foryou_force_external_btn").assertHeightIsAtLeast(48.dp)

        // Dismiss filters sheet via Back / external button click or state reset? Click lang then navigate back:
        composeRule.onNodeWithTag("foryou_lang_option_PT").performClick()
        composeRule.onNodeWithTag("foryou_force_external_btn").performClick()
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("foryou_filters_picker_sheet").fetchSemanticsNodes().isEmpty()
        }
        // Reset back to Todos before opening category sheet
        viewModel.updateSelectedCategory("Todos")
        viewModel.setTestRecommendations(listOf(rec))
        shadowOf(Looper.getMainLooper()).idle()

        // Open categories sheet and verify drag-to-reorder persistence without breaking active rec
        composeRule.onNodeWithTag("foryou_all_categories_btn").performClick()
        shadowOf(Looper.getMainLooper()).idle()
        waitForTag("foryou_category_picker_sheet")
        waitForTag("foryou_category_option_Finanças")
        waitForTag("foryou_category_option_Religião & Teologia")

        val financeNode = composeRule.onNodeWithTag("foryou_category_option_Finanças")
        val religionNode = composeRule.onNodeWithTag("foryou_category_option_Religião & Teologia")
        financeNode.assertHeightIsAtLeast(48.dp)

        val startTop = financeNode.getUnclippedBoundsInRoot().top.value
        val targetTop = religionNode.getUnclippedBoundsInRoot().top.value
        val dragDeltaPx = with(composeRule.density) { (targetTop - startTop).dp.toPx() } - 24f

        financeNode.performTouchInput {
            down(center)
            advanceEventTime(700L)
            moveBy(Offset(0f, dragDeltaPx / 2f))
            advanceEventTime(100L)
            moveBy(Offset(0f, dragDeltaPx / 2f))
            advanceEventTime(100L)
            up()
        }
        shadowOf(Looper.getMainLooper()).idle()

        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            val finTopAfter = composeRule.onNodeWithTag("foryou_category_option_Finanças").getUnclippedBoundsInRoot().top
            val relTopAfter = composeRule.onNodeWithTag("foryou_category_option_Religião & Teologia").getUnclippedBoundsInRoot().top
            finTopAfter < relTopAfter
        }

        val persistedOrder = runBlocking { UserStatsAndLibraryPrefsHelper.forYouCategoryOrderFlow(app).first() }
        val finIdx = persistedOrder.indexOf("Finanças")
        val relIdx = persistedOrder.indexOf("Religião & Teologia")
        assertTrue("Persisted order must move Finanças before Religião & Teologia: $persistedOrder", finIdx in 0 until relIdx)
        assertEquals(0, viewModel.activeRecommendationIndex.value)
    }

    @Test
    fun `artwork pill palette adapts cleanly in Light and Dark mode with legible contrast`() {
        var lightPalette: ForYouArtworkPillPalette? = null
        var darkPalette: ForYouArtworkPillPalette? = null

        currentAppTheme = AppTheme.LIGHT
        composeRule.setContent {
            MyApplicationTheme {
                val p = rememberForYouPillPalette(
                    artworkBgColor = Color(0xFFEAF2FF),
                    artworkAccentColor = Color(0xFF1D4ED8)
                )
                if (currentAppTheme == AppTheme.LIGHT) lightPalette = p else darkPalette = p
            }
        }
        shadowOf(Looper.getMainLooper()).idle()
        val lp = lightPalette!!
        assertTrue(
            "Light active pill contrast must be distinct",
            abs(lp.activeContainer.luminance() - lp.activeContent.luminance()) >= 0.2f
        )
        assertTrue(
            "Light inactive pill contrast must be distinct",
            abs(lp.inactiveContainer.luminance() - lp.inactiveContent.luminance()) >= 0.4f
        )

        currentAppTheme = AppTheme.DARK
        composeRule.waitForIdle()
        val dpPalette = darkPalette!!
        assertTrue(
            "Dark active pill contrast must be distinct",
            abs(dpPalette.activeContainer.luminance() - dpPalette.activeContent.luminance()) >= 0.2f
        )
        assertTrue(
            "Dark inactive pill contrast must be distinct",
            abs(dpPalette.inactiveContainer.luminance() - dpPalette.inactiveContent.luminance()) >= 0.4f
        )
    }

    @Test
    fun `uniform pills, 48dp targets, and press-and-drag category reordering work in Light theme`() {
        verifyUniformPillsAndDragReorder(AppTheme.LIGHT)
    }

    @Test
    fun `uniform pills, 48dp targets, and press-and-drag category reordering work in Dark theme`() {
        verifyUniformPillsAndDragReorder(AppTheme.DARK)
    }
}
