package com.example.ui.viewmodel

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.AppDatabase
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.data.rss.RssParser
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LydraCastPersistenceAndReorderTest {

    private lateinit var app: Application
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun sampleEpisode(
        id: String,
        feedUrl: String,
        lastPlayedTimestamp: Long = 0L,
        playbackPositionMs: Long = 0L,
        isListened: Boolean = false
    ) = PodcastEpisode(
        id = id,
        title = "Episódio $id",
        description = "Descrição $id",
        creatorName = "Apple Podcast Show",
        creatorAvatar = "https://example.com/art.jpg",
        topic = "Tecnologia",
        audioUrl = "https://example.com/$id.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "20:00",
        fullDurationMs = 1_200_000L,
        cutDuration = "20:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null,
        feedUrl = feedUrl,
        lastPlayedTimestamp = lastPlayedTimestamp,
        playbackPositionMs = playbackPositionMs,
        isListened = isListened
    )

    @Test
    fun `PodcastChannelOrderHelper reorders visible items and preserves unfiltered channel positions`() {
        val allSubscribed = listOf("url_a", "url_b", "url_c", "url_d")

        // Unfiltered reorder: move url_c to url_a's position
        val reorderedAll = PodcastChannelOrderHelper.computeReorderedFeedUrls(
            visibleFeedUrls = allSubscribed,
            allSubscribedFeedUrls = allSubscribed,
            existingCustomOrder = emptyList(),
            fromFeedUrl = "url_c",
            toFeedUrl = "url_a"
        )
        assertEquals(listOf("url_c", "url_a", "url_b", "url_d"), reorderedAll)

        // Filtered subset reorder: only url_c and url_d are visible; move url_d before url_c
        val reorderedFiltered = PodcastChannelOrderHelper.computeReorderedFeedUrls(
            visibleFeedUrls = listOf("url_c", "url_d"),
            allSubscribedFeedUrls = allSubscribed,
            existingCustomOrder = reorderedAll,
            fromFeedUrl = "url_d",
            toFeedUrl = "url_c"
        )
        assertEquals(listOf("url_d", "url_a", "url_b", "url_c"), reorderedFiltered)
    }

    @Test
    fun `Apple Podcasts played episodes survive sheet pruning and RSS metadata refresh`() = runBlocking {
        val episodeDao = db.episodeDao()
        val channelDao = db.podcastChannelDao()

        val sheetFeed = "https://sheet.example.com/feed.xml"
        val appleFeed = "https://apple-podcast.example.com/rss.xml"

        // Unsubscribed Apple channel + played Apple episode, plus a sheet episode
        channelDao.upsertChannel(
            PodcastChannel(
                feedUrl = appleFeed,
                channelId = "apple_123",
                title = "Apple Show",
                description = "Apple Podcasts Show",
                category = "Tecnologia",
                isSubscribed = false
            )
        )
        val applePlayed = sampleEpisode(
            id = "apple_ep_1",
            feedUrl = appleFeed,
            lastPlayedTimestamp = 1_700_000_000_000L,
            playbackPositionMs = 64_000L
        ).copy(isLiked = true, likesCount = 1)
        val appleUnplayed = sampleEpisode(
            id = "apple_ep_unplayed",
            feedUrl = appleFeed
        )
        val sheetEp = sampleEpisode(id = "sheet_ep_1", feedUrl = sheetFeed)

        CastRepository.upsertEpisodesPreservingUserState(
            episodeDao,
            listOf(applePlayed, appleUnplayed, sheetEp)
        )

        // Simulate LydraSheetRepository pruning non-sheet episodes
        episodeDao.deleteEpisodesNotIn(listOf(sheetFeed))

        // Played/liked Apple episode MUST survive pruning even when channel is not subscribed
        val surviving = episodeDao.getEpisodeById("apple_ep_1")
        assertNotNull(surviving)
        assertEquals(64_000L, surviving?.playbackPositionMs)
        assertEquals(1_700_000_000_000L, surviving?.lastPlayedTimestamp)

        // Simulate RSS refresh returning fresh metadata for apple_ep_1 with zeroed playback state
        val freshFromRss = sampleEpisode(
            id = "apple_ep_1",
            feedUrl = appleFeed,
            lastPlayedTimestamp = 0L,
            playbackPositionMs = 0L,
            isListened = false
        ).copy(title = "Título Atualizado RSS")

        CastRepository.upsertEpisodesPreservingUserState(episodeDao, listOf(freshFromRss))

        val afterRefresh = episodeDao.getEpisodeById("apple_ep_1")
        assertNotNull(afterRefresh)
        assertEquals("Título Atualizado RSS", afterRefresh?.title)
        assertEquals(64_000L, afterRefresh?.playbackPositionMs)
        assertEquals(1_700_000_000_000L, afterRefresh?.lastPlayedTimestamp)
        assertTrue(afterRefresh?.isLiked == true)

        // Appears in Room historyEpisodes and continueListening queries
        val history = episodeDao.getHistoryEpisodes().first()
        assertTrue(history.any { it.id == "apple_ep_1" })
        val continueList = episodeDao.getContinueListeningEpisodes().first()
        assertTrue(continueList.any { it.id == "apple_ep_1" })
    }

    @Test
    fun `RssParser parses RFC-822, numeric offset, and ISO-8601 pubDate formats`() {
        val parser = RssParser()
        val xml = """
            <rss version="2.0">
              <channel>
                <title>Apple Tech Show</title>
                <item>
                  <title>Ep RFC</title>
                  <enclosure url="https://cdn.example.com/1.mp3" type="audio/mpeg"/>
                  <pubDate>Mon, 20 Jan 2025 14:30:00 +0000</pubDate>
                </item>
                <item>
                  <title>Ep ISO</title>
                  <enclosure url="https://cdn.example.com/2.mp3" type="audio/mpeg"/>
                  <pubDate>2025-01-21T09:15:00Z</pubDate>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val result = parser.parseResult(xml, "https://apple-tech.example.com/feed.xml")
        assertEquals(2, result.episodes.size)
        assertTrue(result.episodes[0].pubDateMs > 0L)
        assertTrue(result.episodes[1].pubDateMs > result.episodes[0].pubDateMs)
    }

    @Test
    fun `CastChannelAndFilterDelegate preserves default order until drag and persists custom order across restarts`() = runBlocking {
        val realDb = AppDatabase.getDatabase(app)
        val channelDao = realDb.podcastChannelDao()
        val ch1 = PodcastChannel(
            feedUrl = "https://reorder.example.com/1.xml",
            channelId = "ch_1",
            title = "Canal Um",
            description = "Desc 1",
            category = "Tecnologia",
            isSubscribed = true,
            lastUpdatedTimestamp = 1_000L
        )
        val ch2 = PodcastChannel(
            feedUrl = "https://reorder.example.com/2.xml",
            channelId = "ch_2",
            title = "Canal Dois",
            description = "Desc 2",
            category = "Notícias",
            isSubscribed = true,
            lastUpdatedTimestamp = 2_000L
        )
        val ch3 = PodcastChannel(
            feedUrl = "https://reorder.example.com/3.xml",
            channelId = "ch_3",
            title = "Canal Três",
            description = "Desc 3",
            category = "Ciência",
            isSubscribed = true,
            lastUpdatedTimestamp = 3_000L
        )
        channelDao.upsertChannel(ch1)
        channelDao.upsertChannel(ch2)
        channelDao.upsertChannel(ch3)

        val repo = CastRepository(app, com.example.data.repository.RemoteConfigRepository(app), RssParser())
        val userPrefs = com.example.data.UserPreferencesRepository(app)
        userPrefs.updatePodcastsSortOrder("recent")
        userPrefs.updatePodcastsCustomOrder(emptyList())

        val scope1 = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
        val delegate1 = CastChannelAndFilterDelegate(
            application = app,
            scope = scope1,
            repository = repo,
            remoteConfigRepository = com.example.data.repository.RemoteConfigRepository(app),
            userPrefs = userPrefs,
            collectionFolders = kotlinx.coroutines.flow.MutableStateFlow(emptyList()),
            autoDownloadSubscribed = { false },
            runAutoDownloadIfEnabled = {},
            onAddCuratedChannel = {},
            onMarkEpisodeRemoved = {},
            onRemoveFromWaitingList = {},
            onStopPlaybackIfEpisodeId = {}
        )

        suspend fun awaitFilteredFeeds(
            delegate: CastChannelAndFilterDelegate,
            timeoutMs: Long = 5_000L,
            predicate: (List<com.example.data.database.RssChannel>) -> Boolean
        ): List<com.example.data.database.RssChannel> {
            val collectorJob = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
                delegate.filteredFeeds.collect {}
            }
            val deadline = System.currentTimeMillis() + timeoutMs
            try {
                while (System.currentTimeMillis() < deadline) {
                    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                    val current = delegate.filteredFeeds.value
                    if (predicate(current)) return current
                    kotlinx.coroutines.delay(25L)
                }
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                return delegate.filteredFeeds.value
            } finally {
                collectorJob.cancel()
            }
        }

        try {
            val defaultOrder = awaitFilteredFeeds(delegate1) { it.size >= 3 }.map { it.feedUrl }
            assertEquals("recent", delegate1.sortOrder.value)
            assertEquals(
                listOf(ch3.feedUrl, ch2.feedUrl, ch1.feedUrl),
                defaultOrder.filter { it.startsWith("https://reorder.example.com/") }
            )

            // Reorder ch1 (last) to ch3 (first)
            delegate1.reorderSubscribedChannels(ch1.feedUrl, ch3.feedUrl)
            assertEquals("custom", delegate1.sortOrder.value)
            val reorderedImmediately = awaitFilteredFeeds(delegate1) {
                it.firstOrNull()?.feedUrl == ch1.feedUrl
            }.map { it.feedUrl }
            assertEquals(
                listOf(ch1.feedUrl, ch3.feedUrl, ch2.feedUrl),
                reorderedImmediately.filter { it.startsWith("https://reorder.example.com/") }
            )
            kotlinx.coroutines.delay(150L)
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        } finally {
            scope1.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        }

        // Simulate app restart with fresh UserPreferencesRepository and CastChannelAndFilterDelegate
        val restartedScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate)
        val restartedPrefs = com.example.data.UserPreferencesRepository(app)
        val restartedDelegate = CastChannelAndFilterDelegate(
            application = app,
            scope = restartedScope,
            repository = repo,
            remoteConfigRepository = com.example.data.repository.RemoteConfigRepository(app),
            userPrefs = restartedPrefs,
            collectionFolders = kotlinx.coroutines.flow.MutableStateFlow(emptyList()),
            autoDownloadSubscribed = { false },
            runAutoDownloadIfEnabled = {},
            onAddCuratedChannel = {},
            onMarkEpisodeRemoved = {},
            onRemoveFromWaitingList = {},
            onStopPlaybackIfEpisodeId = {}
        )
        try {
            val persistedOrder = awaitFilteredFeeds(restartedDelegate) {
                restartedDelegate.sortOrder.value == "custom" && it.size >= 3
            }.map { it.feedUrl }
            assertEquals("custom", restartedDelegate.sortOrder.value)
            assertEquals(
                listOf(ch1.feedUrl, ch3.feedUrl, ch2.feedUrl),
                persistedOrder.filter { it.startsWith("https://reorder.example.com/") }
            )
        } finally {
            restartedScope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
            channelDao.deleteChannel(ch1.feedUrl)
            channelDao.deleteChannel(ch2.feedUrl)
            channelDao.deleteChannel(ch3.feedUrl)
        }
    }
}
