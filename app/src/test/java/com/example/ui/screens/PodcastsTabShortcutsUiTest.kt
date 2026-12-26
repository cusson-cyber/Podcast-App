package com.example.ui.screens

import android.app.Application
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastViewModel
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h915dp-xxhdpi")
class PodcastsTabShortcutsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var activeStore: ViewModelStore? = null

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
        activeStore?.clear()
        activeStore = null
    }

    @Test
    fun `topics row displays radios and live room shortcuts and triggers navigation in Dark and Light themes`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val store = ViewModelStore().also { activeStore = it }
        val viewModel = ViewModelProvider(
            store,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[CastViewModel::class.java]

        var radiosClicked = false
        var liveRoomClicked = false
        currentAppTheme = AppTheme.DARK

        composeRule.setContent {
            MyApplicationTheme {
                PodcastsTabTopicsRow(
                    viewModel = viewModel,
                    categories = listOf("Todos", "Tecnologia"),
                    selectedCategory = "Todos",
                    selectedFolderId = null,
                    onClearFilters = {},
                    onSelectCategory = {},
                    onNavigateToRadios = { radiosClicked = true },
                    onNavigateToLiveRoom = { liveRoomClicked = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("podcasts_topics_row").assertIsDisplayed()
        composeRule.onNodeWithTag("podcasts_radios_shortcut").assertIsDisplayed()
        composeRule.onNodeWithText("Rádios").assertIsDisplayed()
        composeRule.onNodeWithTag("podcasts_live_room_shortcut").assertIsDisplayed()
        composeRule.onNodeWithText("Sala ao vivo").assertIsDisplayed()
        composeRule.onNodeWithTag("podcasts_radios_shortcut").performClick()
        assertTrue(radiosClicked)

        currentAppTheme = AppTheme.LIGHT
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("podcasts_live_room_shortcut").assertIsDisplayed().performClick()
        assertTrue(liveRoomClicked)
    }
}
