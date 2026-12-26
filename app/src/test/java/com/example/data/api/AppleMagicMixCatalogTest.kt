package com.example.data.api

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.AppDatabase
import com.example.data.database.MagicMixEpisodeCrossRef
import com.example.data.database.MagicMixPlaylist
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.repository.AppleCatalogMaterializer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34], application = android.app.Application::class)
class AppleMagicMixCatalogTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `query planner expands french cooking prompt into targeted bilingual queries and countries`() {
        val plan = AppleMagicMixQueryPlanner.plan(
            rawPrompt = "episodios para aprender a falar sobre cozinha em frances"
        )
        assertFalse(plan.isBroadDiscovery)
        assertEquals("Francês", plan.targetLanguageLabel)
        assertTrue(plan.countries.contains("FR"))
        assertTrue(plan.queries.any { it.contains("cuisine", ignoreCase = true) })
        assertTrue(plan.queries.any { it.contains("français", ignoreCase = true) || it.contains("french", ignoreCase = true) })
        assertTrue(plan.topicTokens.contains("cuisine"))
        assertTrue(plan.languageTokens.any { it.contains("french") || it.contains("francais") })
    }

    @Test
    fun `query planner handles blank prompt with broad discovery using user preferences`() {
        val plan = AppleMagicMixQueryPlanner.plan(
            rawPrompt = "   ",
            userTopics = setOf("Astronomia", "História"),
            userLanguages = setOf("Português")
        )
        assertTrue(plan.isBroadDiscovery)
        assertTrue(plan.queries.contains("Astronomia"))
        assertTrue(plan.countries.contains("PT"))
    }

    @Test
    fun `catalog client discovers shows, episodes, and lookup episodes and ranks best matches first`() = runBlocking {
        AppleRoutingLoopbackServer { target ->
            when {
                target.contains("entity=podcastEpisode") && target.contains("/search") -> """
                    {
                      "results": [
                        {
                          "wrapperType": "podcastEpisode",
                          "kind": "podcast-episode",
                          "trackId": 9001,
                          "collectionId": 5001,
                          "trackName": "Parler cuisine et recettes en français",
                          "collectionName": "Français Authentique Cuisine",
                          "artistName": "Chef Claire",
                          "description": "Apprendre le vocabulaire de la cuisine française au quotidien.",
                          "episodeUrl": "https://cdn.example.com/french_cooking_1.mp3",
                          "feedUrl": "https://feeds.example.com/french-cuisine.xml",
                          "artworkUrl600": "https://cdn.example.com/cuisine600.jpg",
                          "primaryGenreName": "Education",
                          "genres": [{"name": "Language Learning"}, {"name": "Arts"}],
                          "trackTimeMillis": 920000,
                          "releaseDate": "2026-10-15T10:00:00Z",
                          "country": "FR"
                        },
                        {
                          "wrapperType": "podcastEpisode",
                          "kind": "podcast-episode",
                          "trackId": 9002,
                          "collectionId": 5002,
                          "trackName": "Daily Stock Market Wrap",
                          "collectionName": "Finance Today",
                          "artistName": "Market Desk",
                          "description": "Wall Street closing bell summary.",
                          "episodeUrl": "https://cdn.example.com/stocks.mp3",
                          "feedUrl": "https://feeds.example.com/finance.xml",
                          "trackTimeMillis": 600000,
                          "releaseDate": "2026-10-10T10:00:00Z",
                          "country": "US"
                        }
                      ]
                    }
                """.trimIndent()

                target.contains("entity=podcast") && target.contains("/search") -> """
                    {
                      "results": [
                        {
                          "collectionId": 5001,
                          "collectionName": "Français Authentique Cuisine",
                          "artistName": "Chef Claire",
                          "feedUrl": "https://feeds.example.com/french-cuisine.xml",
                          "artworkUrl600": "https://cdn.example.com/cuisine600.jpg",
                          "primaryGenreName": "Language Learning",
                          "trackCount": 48,
                          "country": "FR",
                          "releaseDate": "2026-10-15T10:00:00Z"
                        }
                      ]
                    }
                """.trimIndent()

                target.contains("/lookup") -> """
                    {
                      "results": [
                        {
                          "wrapperType": "collection",
                          "collectionId": 5001,
                          "collectionName": "Français Authentique Cuisine"
                        },
                        {
                          "wrapperType": "podcastEpisode",
                          "kind": "podcast-episode",
                          "trackId": 9003,
                          "collectionId": 5001,
                          "trackName": "Vocabulaire des légumes et ustensiles de cuisine",
                          "collectionName": "Français Authentique Cuisine",
                          "artistName": "Chef Claire",
                          "description": "Apprendre les mots de la gastronomie française.",
                          "episodeUrl": "https://cdn.example.com/french_cooking_2.mp3",
                          "feedUrl": "https://feeds.example.com/french-cuisine.xml",
                          "trackTimeMillis": 780000,
                          "releaseDate": "2026-10-18T10:00:00Z",
                          "country": "FR"
                        }
                      ]
                    }
                """.trimIndent()

                else -> """{"results": []}"""
            }
        }.use { server ->
            val client = AppleMagicMixCatalogClient(baseUrlProvider = { server.baseUrl() })
            val plan = AppleMagicMixQueryPlanner.plan("episodios para aprender a falar sobre cozinha em frances")
            val result = client.discoverForPlan(plan)

            assertTrue(result.shows.isNotEmpty())
            assertEquals("Français Authentique Cuisine", result.shows.first().title)
            assertTrue(result.episodes.size >= 2)
            assertTrue(result.episodes.any { it.trackId == 9003L })
            assertTrue(
                result.episodes.first().trackId == 9001L || result.episodes.first().trackId == 9003L
            )
            assertTrue(server.recordedTargets.any { it.contains("/lookup") })
        }
    }

    @Test
    fun `materializer persists Apple shows and episodes without overwriting subscription or progress and survives sheet cleanup`() = runBlocking {
        val existingSubscribed = PodcastChannel(
            feedUrl = "https://feeds.example.com/french-cuisine.xml",
            channelId = "apple_5001",
            title = "Français Authentique Cuisine",
            description = "Descrição personalizada do utilizador",
            imageUrl = "https://cdn.example.com/custom.jpg",
            category = "Educação",
            isSubscribed = true
        )
        db.podcastChannelDao().upsertChannel(existingSubscribed)

        val existingEp = PodcastEpisode(
            id = "apple_ep_9001",
            title = "Parler cuisine et recettes en français",
            description = "Desc",
            creatorName = "Français Authentique Cuisine",
            creatorAvatar = "https://cdn.example.com/cuisine600.jpg",
            topic = "Education",
            audioUrl = "https://cdn.example.com/french_cooking_1.mp3",
            cutStartMs = 0L,
            cutEndMs = 600_000L,
            fullDuration = "15:20",
            fullDurationMs = 920_000L,
            cutDuration = "10:00",
            youtubeUrl = "",
            likesCount = 3,
            sharesCount = 0,
            tipsCount = 0,
            summaryText = null,
            feedUrl = "https://feeds.example.com/french-cuisine.xml",
            playbackPositionMs = 145_000L,
            lastPlayedTimestamp = 1_700_000_000_000L,
            isLiked = true
        )
        db.episodeDao().insertEpisode(existingEp)

        val discovery = AppleMagicMixDiscoveryResult(
            shows = listOf(
                AppleShowCandidate(
                    collectionId = 5001L,
                    title = "Français Authentique Cuisine",
                    author = "Chef Claire",
                    feedUrl = "https://feeds.example.com/french-cuisine.xml",
                    artworkUrl = "https://cdn.example.com/cuisine600.jpg",
                    primaryGenre = "Education",
                    genres = listOf("Language Learning"),
                    trackCount = 48,
                    country = "FR",
                    releaseDateMs = 1_760_000_000_000L
                ),
                AppleShowCandidate(
                    collectionId = 5009L,
                    title = "Bistro Français Podcast",
                    author = "Luc",
                    feedUrl = "https://feeds.example.com/bistro.xml",
                    artworkUrl = "https://cdn.example.com/bistro.jpg",
                    primaryGenre = "Arts",
                    genres = listOf("Food"),
                    trackCount = 20,
                    country = "FR",
                    releaseDateMs = 1_760_000_000_000L
                )
            ),
            episodes = listOf(
                AppleEpisodeCandidate(
                    trackId = 9001L,
                    collectionId = 5001L,
                    title = "Parler cuisine et recettes en français",
                    showTitle = "Français Authentique Cuisine",
                    author = "Chef Claire",
                    description = "Apprendre le vocabulaire de la cuisine.",
                    audioUrl = "https://cdn.example.com/french_cooking_1.mp3",
                    feedUrl = "https://feeds.example.com/french-cuisine.xml",
                    artworkUrl = "https://cdn.example.com/cuisine600.jpg",
                    genre = "Language Learning",
                    durationMs = 920_000L,
                    releaseDateMs = 1_760_000_000_000L,
                    country = "FR"
                ),
                AppleEpisodeCandidate(
                    trackId = 9009L,
                    collectionId = 5009L,
                    title = "Les desserts de Paris",
                    showTitle = "Bistro Français Podcast",
                    author = "Luc",
                    description = "Pâtisserie et vocabulaire.",
                    audioUrl = "https://cdn.example.com/bistro_1.mp3",
                    feedUrl = "https://feeds.example.com/bistro.xml",
                    artworkUrl = "https://cdn.example.com/bistro.jpg",
                    genre = "Food",
                    durationMs = 840_000L,
                    releaseDateMs = 1_760_000_000_000L,
                    country = "FR"
                )
            ),
            executedQueries = listOf("apprendre français cuisine")
        )

        val materialized = AppleCatalogMaterializer.materializeIntoDatabase(db, discovery, "Francês")

        val preservedChannel = db.podcastChannelDao().getChannelByUrl("https://feeds.example.com/french-cuisine.xml")
        assertNotNull(preservedChannel)
        assertTrue(preservedChannel!!.isSubscribed)
        assertEquals("Descrição personalizada do utilizador", preservedChannel.description)

        val unsubscribedChannel = db.podcastChannelDao().getChannelByUrl("https://feeds.example.com/bistro.xml")
        assertNotNull(unsubscribedChannel)
        assertFalse(unsubscribedChannel!!.isSubscribed)

        val mergedExistingEp = materialized.episodeById["apple_ep_9001"]
        assertNotNull(mergedExistingEp)
        assertEquals(145_000L, mergedExistingEp!!.playbackPositionMs)
        assertTrue(mergedExistingEp.isLiked)

        val bistroEp = db.episodeDao().getEpisodeById("apple_ep_9009")
        assertNotNull(bistroEp)
        db.magicMixDao().insertMagicMix(MagicMixPlaylist(id = "mix_test_1", title = "Cozinha Francês", prompt = "cozinha em frances"))
        db.magicMixDao().insertEpisodeToMix(MagicMixEpisodeCrossRef(mixId = "mix_test_1", episodeId = "apple_ep_9009", orderIndex = 0))

        // Simulate Google Sheet sync cleanup: bistroEp must survive because it belongs to a Magic Mix!
        db.episodeDao().deleteEpisodesNotIn(listOf("https://sheet.example.com/only.xml"))
        assertNotNull(db.episodeDao().getEpisodeById("apple_ep_9009"))
    }

    private class AppleRoutingLoopbackServer(
        private val responder: (String) -> String
    ) : AutoCloseable {
        private val socket = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
        private val executor = Executors.newSingleThreadExecutor()
        val recordedTargets: MutableList<String> = Collections.synchronizedList(mutableListOf())

        @Volatile
        private var closed = false

        init {
            executor.execute {
                while (!closed) {
                    try {
                        val client = socket.accept()
                        client.use { s ->
                            val input = BufferedInputStream(s.getInputStream())
                            val headerBytes = ByteArray(4096)
                            val readCount = input.read(headerBytes)
                            val rawRequest = if (readCount > 0) String(headerBytes, 0, readCount, StandardCharsets.UTF_8) else ""
                            val requestLine = rawRequest.lineSequence().firstOrNull().orEmpty()
                            val target = requestLine.split(" ").getOrNull(1).orEmpty()
                            recordedTargets.add(target)

                            val body = responder(target)
                            val bodyBytes = body.toByteArray(StandardCharsets.UTF_8)
                            val headers = (
                                "HTTP/1.1 200 OK\r\n" +
                                    "Content-Type: application/json; charset=utf-8\r\n" +
                                    "Content-Length: ${bodyBytes.size}\r\n" +
                                    "Connection: close\r\n\r\n"
                                ).toByteArray(StandardCharsets.UTF_8)
                            val out = s.getOutputStream()
                            out.write(headers)
                            out.write(bodyBytes)
                            out.flush()
                        }
                    } catch (_: Exception) {
                        if (closed) break
                    }
                }
            }
        }

        fun baseUrl(): String = "http://127.0.0.1:${socket.localPort}"

        override fun close() {
            closed = true
            runCatching { socket.close() }
            executor.shutdownNow()
        }
    }
}
