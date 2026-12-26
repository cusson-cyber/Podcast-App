package com.example.ui.screens

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.core.player.PlaybackManager
import com.example.data.ChannelCategoryOverrideHelper
import com.example.data.UserPreferencesRepository
import com.example.data.api.NavigationStagingCache
import com.example.data.database.AppDatabase
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.feature.foryou.CategoryMapper
import com.example.feature.foryou.ForYouScreen
import com.example.feature.foryou.PodcastRecommendation
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.CastViewModel
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp")
class ChannelCategoryOverrideAndLearningTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var app: Application
    private lateinit var db: AppDatabase
    private val storesToClear = mutableListOf<ViewModelStore>()

    private val subFeedUrl = "http://127.0.0.1:1/cat-override-sub.xml"
    private val unsubFeedUrl = "http://127.0.0.1:1/cat-override-unsub.xml"

    private val subEpisode = PodcastEpisode(
        id = "ep_sub_cat_1",
        title = "Conversa Diária",
        description = "Episódio de teste",
        creatorName = "Gestão Moderna",
        creatorAvatar = "",
        topic = "Negócios & Empreendedorismo",
        audioUrl = "https://example.com/ep1.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "10:00",
        fullDurationMs = 600_000L,
        cutDuration = "00:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null,
        language = "pt",
        channelId = "sub_cat_1",
        feedUrl = subFeedUrl,
        pubDateMs = 9_000L
    )

    private val unsubEpisode = PodcastEpisode(
        id = "ep_unsub_cat_1",
        title = "Episódio Não Inscrito",
        description = "Episódio de teste sem subscrição",
        creatorName = "Show Não Inscrito",
        creatorAvatar = "",
        topic = "Tecnologia & Inovação",
        audioUrl = "https://example.com/unsub1.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "12:00",
        fullDurationMs = 720_000L,
        cutDuration = "00:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null,
        language = "pt",
        channelId = "unsub_cat_1",
        feedUrl = unsubFeedUrl,
        pubDateMs = 8_000L,
        isDownloaded = false
    )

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
        db = AppDatabase.getDatabase(app)
        runBlocking {
            val prefs = UserPreferencesRepository(app)
            prefs.updateDataSaverEnabled(true)
            prefs.saveForYouSelectedCategory("Todos")
            ChannelCategoryOverrideHelper.clearCategoryOverride(app, subFeedUrl, "sub_cat_1")
            ChannelCategoryOverrideHelper.clearCategoryOverride(app, unsubFeedUrl, "unsub_cat_1")
            db.podcastChannelDao().upsertChannel(
                PodcastChannel(
                    feedUrl = subFeedUrl,
                    channelId = "sub_cat_1",
                    title = "Gestão Moderna",
                    description = "Podcast de negócios",
                    category = "Negócios & Empreendedorismo",
                    isSubscribed = true,
                    lastUpdatedTimestamp = 9_000L
                )
            )
            db.podcastChannelDao().upsertChannel(
                PodcastChannel(
                    feedUrl = unsubFeedUrl,
                    channelId = "unsub_cat_1",
                    title = "Show Não Inscrito",
                    description = "Sem subscrição",
                    category = "Tecnologia & Inovação",
                    isSubscribed = false,
                    lastUpdatedTimestamp = 8_000L
                )
            )
            db.episodeDao().insertEpisodes(listOf(subEpisode, unsubEpisode))
            Unit
        }
    }

    @After
    fun tearDown() {
        runBlocking {
            currentAppTheme = AppTheme.SYSTEM
            storesToClear.forEach { it.clear() }
            storesToClear.clear()
            PlaybackManager.cancelSleepTimer()
            PlaybackManager.stopPlayback(app)
            PlaybackManager.resetForTest()
            ChannelCategoryOverrideHelper.clearCategoryOverride(app, subFeedUrl, "sub_cat_1")
            ChannelCategoryOverrideHelper.clearCategoryOverride(app, unsubFeedUrl, "unsub_cat_1")
            db.episodeDao().deleteEpisode(subEpisode)
            db.episodeDao().deleteEpisode(unsubEpisode)
            db.podcastChannelDao().deleteChannel(subFeedUrl)
            db.podcastChannelDao().deleteChannel(unsubFeedUrl)
            shadowOf(Looper.getMainLooper()).idle()
        }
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
    fun `aprender ingles and aprender frances taxonomy matching search specs and order work without duplicates`() {
        val vm = createViewModel()
        assertTrue(CategoryMapper.guaranteedForYouChips.contains("Aprender Inglês"))
        assertTrue(CategoryMapper.guaranteedForYouChips.contains("Aprender francês"))
        assertTrue(CategoryMapper.all.contains("Aprender Inglês"))
        assertTrue(CategoryMapper.all.contains("Aprender francês"))

        val merged = vm.forYouExternal.mergeCategoriesWithOrder(
            listOf("Todos", "Aprender Inglês", "Aprender francês", "Finanças"),
            listOf("Aprender francês", "Finanças", "Aprender Inglês")
        )
        assertEquals(merged.distinct().size, merged.size)
        assertEquals("Todos", merged.first())
        assertEquals("Aprender francês", merged[1])

        assertTrue(CategoryMapper.matches("Aprender Inglês", "Aprender Inglês"))
        assertTrue(CategoryMapper.matches("Education", "Aprender Inglês", "BBC Learning English Daily"))
        assertFalse(CategoryMapper.matches("Education", "Aprender Inglês", "Calculus and Geometry Basics"))
        assertFalse(CategoryMapper.matches("Comédia & Humor", "Aprender Inglês", "Stand-up"))

        assertTrue(CategoryMapper.matches("Aprender francês", "Aprender francês"))
        assertTrue(CategoryMapper.matches("Language Learning", "Aprender francês", "Coffee Break French"))
        assertFalse(CategoryMapper.matches("Aprender Inglês", "Aprender francês", "English ESL"))

        val enSpec = CategoryMapper.searchTermsForCategory("Aprender Inglês")
        assertEquals("Aprender Inglês", enSpec.canonicalCategory)
        assertTrue(enSpec.ptTerms.isNotEmpty() && enSpec.enTerms.isNotEmpty() && enSpec.frTerms.isNotEmpty())

        val frSpec = CategoryMapper.searchTermsForCategory("Aprender francês")
        assertEquals("Aprender francês", frSpec.canonicalCategory)
        assertTrue(frSpec.ptTerms.isNotEmpty() && frSpec.enTerms.isNotEmpty() && frSpec.frTerms.isNotEmpty())
    }

    @Test
    fun `subscribed channel long press edits persists reflects across library and for you and restores in Light and Dark themes`() {
        currentAppTheme = AppTheme.DARK
        val vm = createViewModel()

        composeRule.setContent {
            MyApplicationTheme {
                ChannelDetailsScreen(
                    channelUrl = subFeedUrl,
                    viewModel = vm,
                    onBack = {},
                    onPlayEpisode = {},
                    onEpisodeDetail = {}
                )
            }
        }

        waitForTag("channel_category_badge")
        composeRule.onNodeWithTag("channel_category_badge")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
        composeRule.onNodeWithText("NEGÓCIOS & EMPREENDEDORISMO").assertIsDisplayed()

        // Long-press category badge in Dark theme
        composeRule.onNodeWithTag("channel_category_badge").performTouchInput { longClick() }
        shadowOf(Looper.getMainLooper()).idle()
        waitForTag("channel_category_picker_dialog")
        waitForTag("channel_category_option_Aprender Inglês")
        waitForTag("channel_category_option_Aprender francês")

        // Select "Aprender Inglês"
        composeRule.onNodeWithTag("channel_category_option_Aprender Inglês").performClick()
        shadowOf(Looper.getMainLooper()).idle()

        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("APRENDER INGLÊS").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("APRENDER INGLÊS").assertIsDisplayed()

        // Verify persisted override & reactive updates on subscribedChannels / filteredFeeds / recommendations
        val savedOverride = ChannelCategoryOverrideHelper.findOverride(
            ChannelCategoryOverrideHelper.getOverridesSync(app),
            subFeedUrl,
            "sub_cat_1"
        )
        assertEquals("Aprender Inglês", savedOverride?.customCategory)
        assertEquals("Negócios & Empreendedorismo", savedOverride?.originalCategory)

        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            vm.subscribedChannels.value.firstOrNull { it.feedUrl == subFeedUrl }?.category == "Aprender Inglês"
        }
        val overriddenRecs = ChannelCategoryOverrideHelper.applyOverridesToRecommendations(
            listOf(
                PodcastRecommendation(
                    id = "ep_sub_cat_1",
                    feedUrl = subFeedUrl,
                    title = "Conversa Diária",
                    author = "Gestão Moderna",
                    category = "Negócios & Empreendedorismo",
                    theme = "Negócios & Empreendedorismo",
                    lang = "pt",
                    region = "Portugal",
                    audio = "https://example.com/ep1.mp3",
                    imageUrl = "",
                    description = "Teste"
                )
            ),
            vm.channelCategoryOverrides.value
        )
        assertEquals("Aprender Inglês", overriddenRecs.first().category)
        assertTrue(CategoryMapper.matches(overriddenRecs.first().category, "Aprender Inglês"))

        // Verify a newly recreated ViewModel restores the overridden category across sessions
        val restoredVm = createViewModel()
        val deadline = System.currentTimeMillis() + 5_000L
        while (
            restoredVm.subscribedChannels.value.firstOrNull { it.feedUrl == subFeedUrl }?.category != "Aprender Inglês" &&
            System.currentTimeMillis() < deadline
        ) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertEquals(
            "Aprender Inglês",
            restoredVm.subscribedChannels.value.firstOrNull { it.feedUrl == subFeedUrl }?.category
        )

        // Switch dynamically to Light theme and restore original category via long-press dialog
        currentAppTheme = AppTheme.LIGHT
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("channel_category_badge").performTouchInput { longClick() }
        shadowOf(Looper.getMainLooper()).idle()
        waitForTag("channel_category_picker_dialog")
        waitForTag("channel_category_restore_btn")
        composeRule.onNodeWithTag("channel_category_restore_btn").performClick()
        shadowOf(Looper.getMainLooper()).idle()

        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("NEGÓCIOS & EMPREENDEDORISMO").fetchSemanticsNodes().isNotEmpty()
        }
        assertNull(
            ChannelCategoryOverrideHelper.findOverride(
                ChannelCategoryOverrideHelper.getOverridesSync(app),
                subFeedUrl,
                "sub_cat_1"
            )
        )
    }

    @Test
    fun `unsubscribed channel category badge long press does not open category editor`() {
        currentAppTheme = AppTheme.LIGHT
        val vm = createViewModel()

        composeRule.setContent {
            MyApplicationTheme {
                ChannelDetailsScreen(
                    channelUrl = unsubFeedUrl,
                    viewModel = vm,
                    onBack = {},
                    onPlayEpisode = {},
                    onEpisodeDetail = {}
                )
            }
        }

        waitForTag("channel_category_badge")
        composeRule.onNodeWithTag("channel_category_badge").performTouchInput { longClick() }
        composeRule.waitForIdle()
        assertTrue(
            composeRule.onAllNodesWithTag("channel_category_picker_dialog").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun `for you picker displays aprender ingles and aprender frances and filters matching episodes in Dark theme`() {
        currentAppTheme = AppTheme.DARK
        val vm = createViewModel()
        val engRec = PodcastRecommendation(
            id = "eng_1",
            title = "English Daily Fluency",
            author = "Speak Lab",
            category = "Aprender Inglês",
            theme = "Aprender Inglês",
            lang = "en",
            region = "Reino Unido",
            audio = "https://example.com/eng.mp3",
            imageUrl = "",
            description = "Learn English every morning.",
            fullDurationMs = 720_000L
        )
        val frRec = PodcastRecommendation(
            id = "fr_1",
            title = "Français Facile Matin",
            author = "Paris Audio",
            category = "Aprender francês",
            theme = "Aprender francês",
            lang = "fr",
            region = "França",
            audio = "https://example.com/fr.mp3",
            imageUrl = "",
            description = "Apprendre le français rapidement.",
            fullDurationMs = 650_000L
        )
        vm.setTestRecommendations(listOf(engRec, frRec))

        composeRule.setContent {
            MyApplicationTheme {
                ForYouScreen(
                    viewModel = vm,
                    activeTab = "feed",
                    onOpenFullPlayer = {},
                    onNavigateToPodcast = {}
                )
            }
        }

        waitForTag("foryou_all_categories_btn")
        composeRule.onNodeWithTag("foryou_all_categories_btn").performClick()
        shadowOf(Looper.getMainLooper()).idle()
        waitForTag("foryou_category_picker_sheet")

        waitForTag("foryou_category_option_Aprender Inglês")
        waitForTag("foryou_category_option_Aprender francês")

        composeRule.onNodeWithTag("foryou_category_option_Aprender francês").performClick()
        shadowOf(Looper.getMainLooper()).idle()

        composeRule.waitUntil(5_000L) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodesWithText("Français Facile Matin").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Français Facile Matin").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("English Daily Fluency").fetchSemanticsNodes().isEmpty())
    }
}
