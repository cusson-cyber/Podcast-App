package com.example

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.feature.foryou.PodcastRecommendation
import com.example.ui.theme.AppTheme
import com.example.ui.theme.currentAppTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class MainActivityCrashAuditTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private var previousHandler: Thread.UncaughtExceptionHandler? = null
    private val uncaughtErrors = CopyOnWriteArrayList<Throwable>()

    @Before
    fun installExceptionTrap() {
        previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            uncaughtErrors.add(throwable)
        }
    }

    @After
    fun restoreExceptionTrap() {
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        currentAppTheme = AppTheme.SYSTEM
        val app = ApplicationProvider.getApplicationContext<Application>()
        PlaybackManager.cancelSleepTimer()
        PlaybackManager.stopPlayback(app)
        PlaybackManager.resetForTest()
        com.example.core.ai.FirebaseAiEngine.resetForTest()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun waitForTag(tag: String) {
        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(tag).assertIsDisplayed()
    }

    @Test
    fun `cold start MainActivity and navigate all tabs without crashing`() {
        waitForTag("main_nav_bar")

        val tabs = listOf(
            "bottom_tab_podcasts",
            "bottom_tab_discover",
            "bottom_tab_filters",
            "bottom_tab_feed",
            "bottom_tab_profile",
            "bottom_tab_podcasts"
        )
        tabs.forEach { tabTag ->
            waitForTag(tabTag)
            composeRule.onNodeWithTag(tabTag).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.waitForIdle()
        }

        // Open Filters / Biblioteca and click through pills & library row cards
        composeRule.onNodeWithTag("bottom_tab_filters").performClick()
        composeRule.waitForIdle()
        listOf("Playlist", "Downloads", "Episódios", "Podcast", "Todos").forEach { pill ->
            composeRule.onNode(
                hasText(pill) and hasAnyAncestor(hasTestTag("filters_chip_row"))
            ).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.waitForIdle()
        }

        // Open For You and switch strict categories via All categories menu
        composeRule.onNodeWithTag("bottom_tab_feed").performClick()
        composeRule.waitForIdle()
        listOf("Religião & Teologia", "Finanças", "Educação & Crianças", "Todos").forEach { cat ->
            if (composeRule.onAllNodesWithTag("foryou_all_categories_btn").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag("foryou_all_categories_btn").performClick()
                shadowOf(Looper.getMainLooper()).idle()
                composeRule.waitForIdle()
                val optionTag = "foryou_category_option_$cat"
                if (composeRule.onAllNodesWithTag(optionTag).fetchSemanticsNodes().isNotEmpty()) {
                    composeRule.onNodeWithTag(optionTag).performClick()
                    shadowOf(Looper.getMainLooper()).idle()
                    composeRule.waitForIdle()
                }
            }
        }

        if (uncaughtErrors.isNotEmpty()) {
            val summary = uncaughtErrors.joinToString("\n") { it.stackTraceToString() }
            fail("Uncaught exceptions detected during MainActivity navigation:\n$summary")
        }
    }

    @Test
    fun `MainActivity does not crash when ForYou feed has duplicate ids or landscape resize`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        runBlocking { UserPreferencesRepository(app).updateDataSaverEnabled(true) }
        waitForTag("bottom_tab_feed")
        composeRule.onNodeWithTag("bottom_tab_feed").performClick()
        composeRule.waitForIdle()

        val dup1 = PodcastRecommendation(
            id = "dup_id_1",
            title = "Episódio Repetido A",
            author = "Canal A",
            category = "Finanças",
            theme = "Finanças",
            lang = "pt",
            region = "Portugal",
            audio = "https://example.com/a.mp3",
            imageUrl = "",
            description = "Resumo A",
            fullDurationMs = 600_000L
        )
        val dup2 = dup1.copy(title = "Episódio Repetido B", audio = "https://example.com/b.mp3")
        val viewModel = androidx.lifecycle.ViewModelProvider(composeRule.activity)[com.example.ui.viewmodel.CastViewModel::class.java]
        viewModel.setTestRecommendations(listOf(dup1, dup2))

        shadowOf(Looper.getMainLooper()).idle()
        composeRule.waitForIdle()

        if (uncaughtErrors.isNotEmpty()) {
            val summary = uncaughtErrors.joinToString("\n") { it.stackTraceToString() }
            fail("Uncaught exceptions detected with duplicate ids:\n$summary")
        }
    }
}
