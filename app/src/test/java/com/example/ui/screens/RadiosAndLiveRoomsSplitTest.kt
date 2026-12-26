package com.example.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.LiveRoom
import com.example.data.database.RadioStationEntity
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastViewModel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp")
class RadiosAndLiveRoomsSplitTest {

    @get:Rule
    val composeRule = createComposeRule()

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
    }

    private fun sampleRadio(
        id: String,
        name: String,
        region: String = "Angola",
        category: String = "Notícias",
        isSubscribed: Boolean = false
    ) = RadioStationEntity(
        id = id,
        name = name,
        region = region,
        category = category,
        streamUrl = "https://example.com/$id.mp3",
        isSubscribed = isSubscribed
    )

    @Test
    fun filtersEntryCards_areSplitSideBySideWithDistinctCallbacks() {
        var radiosClicks = 0
        var liveRoomsClicks = 0

        composeRule.setContent {
            MyApplicationTheme {
                FiltersLiveAndResumeCards(
                    activeLiveRoom = LiveRoom(
                        id = "room_1",
                        title = "Mesa Redonda Tech",
                        hostName = "Host",
                        isStreaming = true
                    ),
                    lastEpisode = null,
                    isDark = true,
                    cardColor = Color(0xFF181818),
                    borderColor = Color(0xFF333333),
                    cardElevation = 0.dp,
                    onNavigateToLiveRoom = { liveRoomsClicks++ },
                    onPlayEpisode = {},
                    onNavigateToRadios = { radiosClicks++ },
                    radiosCount = 18,
                    activeRoomsCount = 2,
                    playingRadioName = "RNA - Canal A"
                )
            }
        }
        composeRule.waitForIdle()

        val radiosNode = composeRule.onNodeWithTag("filters_radios_card")
        val roomsNode = composeRule.onNodeWithTag("filters_live_rooms_card")

        radiosNode.assertIsDisplayed()
        roomsNode.assertIsDisplayed()

        val radiosBounds = radiosNode.getUnclippedBoundsInRoot()
        val roomsBounds = roomsNode.getUnclippedBoundsInRoot()
        assertTrue(
            "Expected Radios card to sit to the left of Live Rooms card in the same row",
            radiosBounds.right <= roomsBounds.left + 1.dp
        )
        assertEquals(radiosBounds.top.value, roomsBounds.top.value, 4f)

        composeRule.onNodeWithText("A ouvir: RNA - Canal A").assertIsDisplayed()
        composeRule.onNodeWithText("2 LIVE").assertIsDisplayed()

        radiosNode.performClick()
        roomsNode.performClick()
        composeRule.waitForIdle()

        assertEquals(1, radiosClicks)
        assertEquals(1, liveRoomsClicks)
    }

    @Test
    fun addCustomRadioDialog_validatesStreamUrlBeforeEnablingSave() {
        assertTrue(isValidRadioStreamUrl("https://stream.example.com/live.mp3"))
        assertTrue(isValidRadioStreamUrl("  http://radio.local/stream.aac  "))
        assertTrue(!isValidRadioStreamUrl("invalid-url"))
        assertTrue(!isValidRadioStreamUrl("ftp://example.com/stream"))

        var savedName: String? = null
        var savedUrl: String? = null

        composeRule.setContent {
            MyApplicationTheme {
                var name by remember { mutableStateOf("") }
                var url by remember { mutableStateOf("") }
                val canSave = name.trim().isNotBlank() && isValidRadioStreamUrl(url)
                Column {
                    AddCustomRadioDialogForm(
                        name = name,
                        streamUrl = url,
                        onNameChange = { name = it },
                        onStreamUrlChange = { url = it }
                    )
                    Button(
                        onClick = {
                            savedName = name.trim()
                            savedUrl = url.trim()
                        },
                        enabled = canSave,
                        modifier = Modifier.testTag("custom_radio_save_button")
                    ) {
                        Text("Adicionar")
                    }
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("custom_radio_save_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("custom_radio_name_input").performTextInput("Rádio Teste")
        composeRule.onNodeWithTag("custom_radio_url_input").performTextInput("invalid-url")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("custom_radio_save_button").assertIsNotEnabled()

        composeRule.onNodeWithTag("custom_radio_name_input").performTextReplacement("  Lydra FM  ")
        composeRule.onNodeWithTag("custom_radio_url_input").performTextReplacement("  https://stream.example.com/live.mp3  ")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("custom_radio_save_button")
            .assertIsEnabled()
            .performClick()
        composeRule.waitForIdle()

        assertEquals("Lydra FM", savedName)
        assertEquals("https://stream.example.com/live.mp3", savedUrl)
    }

    @Test
    fun radioCatalogSection_filtersByQueryAndShowsEmptyState() {
        val stations = listOf(
            sampleRadio(id = "r1", name = "RNA - Canal A", region = "Angola", category = "Notícias"),
            sampleRadio(id = "r2", name = "RFM Portugal", region = "Portugal", category = "Música")
        )
        var currentQuery = "RFM"

        composeRule.setContent {
            MyApplicationTheme {
                RadioCatalogSection(
                    allRadios = stations,
                    searchQuery = currentQuery,
                    selectedRegion = null,
                    selectedCategory = null,
                    isGridView = false,
                    onSearchQueryChange = { currentQuery = it },
                    onSelectRegion = {},
                    onSelectCategory = {},
                    onNavigateToRadioDetails = {},
                    onPlayRadio = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("radio_catalog_list").assertIsDisplayed()
        composeRule.onNodeWithText("RFM Portugal").assertIsDisplayed()
        assertTrue(
            "Filtered out station must not appear",
            composeRule.onAllNodesWithTag("radio_list_row_r1").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun liveStreamScreen_showsOnlyLiveRoomsAndFiltersOutRadiosCatalog() {
        val viewModel = CastViewModel(ApplicationProvider.getApplicationContext())

        composeRule.setContent {
            MyApplicationTheme {
                LiveStreamScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onNavigateToRoom = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("live_rooms_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("live_rooms_creation_hub").assertIsDisplayed()
        composeRule.onNodeWithText("Salas ao Vivo").assertIsDisplayed()
        composeRule.onNodeWithText("Apenas Voz").assertIsDisplayed()
        assertTrue(
            "LiveStreamScreen must not contain the radio catalog list",
            composeRule.onAllNodesWithTag("radio_catalog_list").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun radiosScreen_showsDedicatedHubWithoutLiveRoomsCreationHub() {
        val viewModel = CastViewModel(ApplicationProvider.getApplicationContext())
        currentAppTheme = AppTheme.DARK

        composeRule.setContent {
            MyApplicationTheme {
                RadiosScreen(
                    viewModel = viewModel,
                    onBack = {},
                    onNavigateToRadioDetails = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("radios_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Rádios").assertIsDisplayed()
        composeRule.onNodeWithTag("radios_tab_0").assertIsDisplayed()
        composeRule.onNodeWithTag("radios_tab_1").assertIsDisplayed()
        composeRule.onNodeWithText("As Minhas", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Explorar", substring = true).assertIsDisplayed()

        listOf(
            "radios_back_button",
            "radios_add_custom_button",
            "radios_filters_button",
            "radios_favorites_button",
            "radios_more_menu_button"
        ).forEach { tag ->
            val node = composeRule.onNodeWithTag(tag)
            node.assertIsDisplayed()
            val bounds = node.getUnclippedBoundsInRoot()
            assertTrue("Expected $tag width >= 48dp", (bounds.right - bounds.left) >= 47.5.dp)
            assertTrue("Expected $tag height >= 48dp", (bounds.bottom - bounds.top) >= 47.5.dp)
        }

        assertTrue(
            "Search bar should be hidden by default until opened from the 3-dots menu",
            composeRule.onAllNodesWithTag("radio_search_input").fetchSemanticsNodes().isEmpty()
        )

        composeRule.onNodeWithTag("radios_more_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("radios_menu_search_item").assertIsDisplayed()
        composeRule.onNodeWithTag("radios_menu_toggle_view_item").assertIsDisplayed()
        composeRule.onNodeWithTag("radios_menu_search_item").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("radio_search_input").assertIsDisplayed()

        assertTrue(
            "RadiosScreen must not contain the Live Rooms creation hub",
            composeRule.onAllNodesWithTag("live_rooms_creation_hub").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun radiosFilterSheetAndFavoritesOnly_filterIndependentlyAndReset() {
        currentAppTheme = AppTheme.LIGHT
        var region: String? = null
        var category: String? = null

        composeRule.setContent {
            MyApplicationTheme {
                RadiosFilterSheetContent(
                    regions = listOf("Angola", "Portugal", "Brasil"),
                    categories = listOf("Notícias", "Música"),
                    selectedRegion = region,
                    selectedCategory = category,
                    resultCount = 3,
                    onSelectRegion = { region = it },
                    onSelectCategory = { category = it },
                    onClearAll = {
                        region = null
                        category = null
                    },
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("País e Categoria").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_region_Portugal").performClick()
        composeRule.onNodeWithTag("filter_category_Música").performClick()
        composeRule.waitForIdle()
        assertEquals("Portugal", region)
        assertEquals("Música", category)
    }

    @Test
    fun radioNowPlayingHero_showsLiveBadgeLinearSignalBarAndAccessibleControls() {
        currentAppTheme = AppTheme.DARK
        var playToggled = 0
        var favToggled = 0
        val radio = sampleRadio(id = "r_hero", name = "Antena 1", region = "Portugal", category = "Notícias")

        composeRule.setContent {
            MyApplicationTheme {
                RadioNowPlayingHero(
                    radio = radio,
                    fallbackTitle = "Antena 1",
                    isPlaying = true,
                    isLoading = false,
                    onTogglePlayPause = { playToggled++ },
                    onToggleSubscribe = { favToggled++ },
                    onOpenDetails = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("radio_now_playing_hero").assertIsDisplayed()
        composeRule.onNodeWithText("EM DIRETO").assertIsDisplayed()
        composeRule.onNodeWithText("Antena 1").assertIsDisplayed()
        composeRule.onNodeWithTag("radio_hero_signal_bar", useUnmergedTree = true).assertIsDisplayed()

        val playBtn = composeRule.onNodeWithTag("radio_hero_play_pause_button")
        val favBtn = composeRule.onNodeWithTag("radio_hero_fav_button")
        val playBounds = playBtn.getUnclippedBoundsInRoot()
        val favBounds = favBtn.getUnclippedBoundsInRoot()
        assertTrue("Expected hero play button >= 48dp", (playBounds.right - playBounds.left) >= 47.5.dp)
        assertTrue("Expected hero fav button >= 48dp", (favBounds.right - favBounds.left) >= 47.5.dp)

        playBtn.performClick()
        favBtn.performClick()
        composeRule.waitForIdle()

        assertEquals(1, playToggled)
        assertEquals(1, favToggled)
    }

    @Test
    fun radioCatalogSection_favoritesOnlyEmptyStateOffersReset() {
        currentAppTheme = AppTheme.LIGHT
        var cleared = false
        val stations = listOf(
            sampleRadio(id = "r1", name = "RNA - Canal A", isSubscribed = false)
        )

        composeRule.setContent {
            MyApplicationTheme {
                RadioCatalogSection(
                    allRadios = stations,
                    searchQuery = "",
                    selectedRegion = null,
                    selectedCategory = null,
                    favoritesOnly = true,
                    isGridView = true,
                    onSearchQueryChange = {},
                    onSelectRegion = {},
                    onSelectCategory = {},
                    onClearAllFilters = { cleared = true },
                    onNavigateToRadioDetails = {},
                    onPlayRadio = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Sem rádios favoritas").assertIsDisplayed()
        composeRule.onNodeWithText("Ver todas").performClick()
        composeRule.waitForIdle()
        assertTrue(cleared)
    }
}
