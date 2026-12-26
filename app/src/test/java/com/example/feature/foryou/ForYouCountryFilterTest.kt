package com.example.feature.foryou

import android.app.Application
import android.os.Looper
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.UserPreferencesRepository
import com.example.data.api.AppleMagicMixCatalogClient
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastForYouExternalCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class ForYouCountryFilterTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        currentAppTheme = AppTheme.SYSTEM
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun `ForYouCountryFilter covers requested 7 hubs and matches codes and localized names`() {
        val expectedCodes = listOf(null, "PT", "BR", "FR", "CA", "US", "GB")
        assertEquals(expectedCodes, ForYouCountryFilter.values().map { it.code })

        assertTrue(ForYouCountryFilter.ALL.matches("PT"))
        assertTrue(ForYouCountryFilter.ALL.matches(""))
        assertTrue(ForYouCountryFilter.PT.matches("PT"))
        assertTrue(ForYouCountryFilter.PT.matches("Portugal"))
        assertTrue(ForYouCountryFilter.BR.matches("Brasil"))
        assertTrue(ForYouCountryFilter.BR.matches("BRA"))
        assertTrue(ForYouCountryFilter.FR.matches("França"))
        assertTrue(ForYouCountryFilter.CA.matches("Canadá"))
        assertTrue(ForYouCountryFilter.US.matches("Estados Unidos"))
        assertTrue(ForYouCountryFilter.GB.matches("Inglaterra"))
        assertTrue(ForYouCountryFilter.GB.matches("United Kingdom"))
        assertFalse(ForYouCountryFilter.PT.matches("BR"))
        assertFalse(ForYouCountryFilter.FR.matches(""))
    }

    @Test
    fun `countryFilter and languageFilter remain completely independent in coordinator`() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        try {
            val coordinator = CastForYouExternalCoordinator(
                application = app,
                scope = scope,
                userPrefs = UserPreferencesRepository(app)
            )
            coordinator.updateLanguageFilter(ForYouLanguageFilter.FR)
            coordinator.updateCountryFilter(ForYouCountryFilter.CA)
            assertEquals(ForYouLanguageFilter.FR, coordinator.languageFilter.value)
            assertEquals(ForYouCountryFilter.CA, coordinator.countryFilter.value)

            coordinator.updateCountryFilter(ForYouCountryFilter.PT)
            assertEquals(ForYouLanguageFilter.FR, coordinator.languageFilter.value)
            assertEquals(ForYouCountryFilter.PT, coordinator.countryFilter.value)

            coordinator.updateLanguageFilter(ForYouLanguageFilter.EN)
            assertEquals(ForYouLanguageFilter.EN, coordinator.languageFilter.value)
            assertEquals(ForYouCountryFilter.PT, coordinator.countryFilter.value)

            val items = listOf(
                PodcastRecommendation("1", "Montreal Matin", "Radio", "Notícias", "Notícias", "Francês", "CA", "https://a.mp3", ""),
                PodcastRecommendation("2", "Toronto Today", "CBC", "Notícias", "Notícias", "Inglês", "CA", "https://b.mp3", ""),
                PodcastRecommendation("3", "Lisboa em Inglês", "Hub", "Notícias", "Notícias", "Inglês", "PT", "https://c.mp3", "")
            )
            val caFr = coordinator.filterRecommendations(items, "Todos", ForYouDurationFilter.ALL, ForYouLanguageFilter.FR, ForYouCountryFilter.CA)
            assertEquals(listOf("1"), caFr.map { it.id })

            val caAllLang = coordinator.filterRecommendations(items, "Todos", ForYouDurationFilter.ALL, ForYouLanguageFilter.ALL, ForYouCountryFilter.CA)
            assertEquals(listOf("1", "2"), caAllLang.map { it.id })

            val ptEn = coordinator.filterRecommendations(items, "Todos", ForYouDurationFilter.ALL, ForYouLanguageFilter.EN, ForYouCountryFilter.PT)
            assertEquals(listOf("3"), ptEn.map { it.id })
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `external resolver queries requested country storefront and handles empty failure safely`() = runBlocking {
        val requestedUrls = mutableListOf<String>()
        val mockJson = """
            {
              "results": [
                {
                  "trackId": 5001,
                  "collectionId": 7701,
                  "trackName": "Actualités Montréal",
                  "collectionName": "Radio Canada",
                  "artistName": "SRC",
                  "primaryGenreName": "News",
                  "episodeUrl": "https://cdn.example.ca/fr.mp3",
                  "trackTimeMillis": 900000
                }
              ]
            }
        """.trimIndent()

        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val url = chain.request().url.toString()
                requestedUrls.add(url)
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(200)
                    .message("OK")
                    .body(mockJson.toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()

        val resolver = ExternalForYouCategoryResolver(
            catalogClient = AppleMagicMixCatalogClient(baseUrlProvider = { "https://itunes.test" }, client = client),
            httpClient = client,
            appleBaseUrlProvider = { "https://itunes.test" }
        )

        val result = resolver.resolveForCategory(
            category = "Notícias & Atualidades",
            languageFilter = ForYouLanguageFilter.FR,
            countryFilter = ForYouCountryFilter.CA,
            durationFilter = ForYouDurationFilter.ALL,
            excludedIds = emptySet(),
            blacklistedShowIds = emptySet()
        )

        assertTrue(result.isSuccess)
        val items = result.getOrThrow()
        assertEquals(1, items.size)
        assertEquals("CA", items.first().region)
        assertEquals("Francês", items.first().lang)
        assertTrue(requestedUrls.any { it.contains("country=CA") })

        val emptyClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(500)
                    .message("Error")
                    .body("".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val fallbackResolver = ExternalForYouCategoryResolver(
            catalogClient = AppleMagicMixCatalogClient(baseUrlProvider = { "https://itunes.test" }, client = emptyClient),
            httpClient = emptyClient,
            appleBaseUrlProvider = { "https://itunes.test" }
        )
        val safeEmpty = fallbackResolver.resolveForCategory(
            category = "Todos",
            languageFilter = ForYouLanguageFilter.ALL,
            countryFilter = ForYouCountryFilter.GB,
            durationFilter = ForYouDurationFilter.ALL,
            excludedIds = emptySet(),
            blacklistedShowIds = emptySet()
        )
        assertTrue(safeEmpty.isSuccess)
        assertTrue(safeEmpty.getOrThrow().isEmpty())
    }

    private fun verifyCountryPickerInTheme(theme: AppTheme) {
        currentAppTheme = theme
        var selectedCountry = ForYouCountryFilter.ALL
        var selectedLanguage = ForYouLanguageFilter.FR
        var selectedDuration = ForYouDurationFilter.SHORT

        composeRule.setContent {
            MyApplicationTheme {
                Column {
                    ForYouFiltersMenuButton(
                        durationFilter = selectedDuration,
                        languageFilter = selectedLanguage,
                        countryFilter = ForYouCountryFilter.CA,
                        isUsingExternal = false,
                        onClick = {}
                    )
                    ForYouFiltersPickerSheet(
                        durationFilter = selectedDuration,
                        languageFilter = selectedLanguage,
                        countryFilter = selectedCountry,
                        isUsingExternal = false,
                        onDurationSelected = { selectedDuration = it },
                        onLanguageSelected = { selectedLanguage = it },
                        onCountrySelected = { selectedCountry = it },
                        onForceExternalSearch = {},
                        onDismiss = {}
                    )
                }
            }
        }

        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithTag("foryou_filters_picker_sheet").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("foryou_filters_menu_btn").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithText("Canadá • FR • Até 15m").assertIsDisplayed()
        composeRule.onNodeWithTag("foryou_country_row").assertIsDisplayed()
        composeRule.onNodeWithTag("foryou_language_row").assertIsDisplayed()
        composeRule.onNodeWithTag("foryou_duration_row").assertIsDisplayed()

        composeRule.onNodeWithTag("foryou_country_option_ALL").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("foryou_country_option_CA").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        composeRule.onNodeWithTag("foryou_dur_option_LONG").performScrollTo().assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(ForYouCountryFilter.CA, selectedCountry)
        assertEquals(ForYouLanguageFilter.FR, selectedLanguage)
        assertEquals(ForYouDurationFilter.SHORT, selectedDuration)
    }

    @Test
    fun `country picker sheet renders with 48dp targets and independent state in Light theme`() {
        verifyCountryPickerInTheme(AppTheme.LIGHT)
    }

    @Test
    fun `country picker sheet renders with 48dp targets and independent state in Dark theme`() {
        verifyCountryPickerInTheme(AppTheme.DARK)
    }
}
