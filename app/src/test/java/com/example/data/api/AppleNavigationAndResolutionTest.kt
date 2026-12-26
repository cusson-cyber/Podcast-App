package com.example.data.api

import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.repository.AppleCatalogMaterializer
import com.example.data.rss.LydraRssResolver
import com.example.data.rss.PodcastUrlResolver
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class AppleNavigationAndResolutionTest {

    private var previousBaseUrl: String = "https://itunes.apple.com/"

    @Before
    fun setUp() {
        previousBaseUrl = ApplePodcastClient.currentBaseUrl
        NavigationStagingCache.clear()
    }

    @After
    fun tearDown() {
        NavigationStagingCache.clear()
        ApplePodcastClient.setBaseUrl(previousBaseUrl)
    }

    @Test
    fun `extractAppleCollectionId handles synthetic prefixes and Apple web URLs`() {
        assertEquals(123456L, AppleIdAndUrlHelper.extractAppleCollectionId("apple_show_123456"))
        assertEquals(654321L, AppleIdAndUrlHelper.extractAppleCollectionId("apple_654321"))
        assertEquals(
            987654L,
            AppleIdAndUrlHelper.extractAppleCollectionId("https://podcasts.apple.com/pt/podcast/ciencia/id987654?i=112233")
        )
        assertNull(AppleIdAndUrlHelper.extractAppleCollectionId("apple_ep_777888"))
        assertNull(AppleIdAndUrlHelper.extractAppleCollectionId("apple_url_999"))
        assertNull(AppleIdAndUrlHelper.extractAppleCollectionId("http://127.0.0.1:1/empty-feed.xml"))
    }

    @Test
    fun `extractAppleEpisodeTrackId parses track ids and ignores non-Apple episode ids`() {
        assertEquals(777888L, AppleIdAndUrlHelper.extractAppleEpisodeTrackId("apple_ep_777888"))
        assertEquals(
            112233L,
            AppleIdAndUrlHelper.extractAppleEpisodeTrackId("https://podcasts.apple.com/us/podcast/show/id987654?i=112233")
        )
        assertEquals(555444L, AppleIdAndUrlHelper.extractAppleEpisodeTrackId("555444"))
        assertNull(AppleIdAndUrlHelper.extractAppleEpisodeTrackId("rss_abc123"))
        assertNull(AppleIdAndUrlHelper.extractAppleEpisodeTrackId("123"))
    }

    @Test
    fun `resolveChannelNavTarget cascades across feedUrl, collectionId, and creatorName`() {
        assertEquals(
            "https://feeds.example.com/rss.xml",
            AppleIdAndUrlHelper.resolveChannelNavTarget(
                feedUrl = "https://feeds.example.com/rss.xml",
                channelId = "apple_111",
                creatorName = "Host"
            )
        )
        assertEquals(
            "apple_show_111",
            AppleIdAndUrlHelper.resolveChannelNavTarget(
                feedUrl = "",
                channelId = "apple_111",
                creatorName = "Host"
            )
        )
        assertEquals(
            "apple_search:Observador Cast",
            AppleIdAndUrlHelper.resolveChannelNavTarget(
                feedUrl = "",
                channelId = "local_id",
                creatorName = "Observador Cast"
            )
        )
        assertEquals(
            "",
            AppleIdAndUrlHelper.resolveChannelNavTarget(
                feedUrl = "",
                channelId = "",
                creatorName = "Apple Podcasts"
            )
        )
    }

    @Test
    fun `normalizeFeedUrlVariants generates http, https, and trailing slash variants`() {
        val variants = AppleIdAndUrlHelper.normalizeFeedUrlVariants("http://feeds.example.org/show/")
        assertTrue(variants.contains("http://feeds.example.org/show/"))
        assertTrue(variants.contains("http://feeds.example.org/show"))
        assertTrue(variants.contains("https://feeds.example.org/show/"))
        assertTrue(variants.contains("https://feeds.example.org/show"))
    }

    @Test
    fun `ApplePodcastResponse Moshi tolerates nullable collectionName, trackName, and artistName`() {
        val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(ApplePodcastResponse::class.java)
        val raw = """
            {
              "resultCount": 1,
              "results": [
                {
                  "trackId": 100200,
                  "collectionName": null,
                  "artistName": null,
                  "feedUrl": "https://cdn.example.com/feed.xml"
                }
              ]
            }
        """.trimIndent()

        val parsed = adapter.fromJson(raw)
        assertNotNull(parsed)
        assertEquals(1, parsed?.results?.size)
        assertEquals(100200L, parsed?.results?.first()?.trackId)
        assertNull(parsed?.results?.first()?.collectionName)
        assertNull(parsed?.results?.first()?.artistName)
        assertEquals("", parsed?.results?.first()?.trackName)
    }

    @Test
    fun `directory and catalog parsers retain Apple shows with collectionId when feedUrl is omitted`() {
        val json = """
            {
              "results": [
                {
                  "collectionId": 445566,
                  "collectionName": "Apple Only Show",
                  "artistName": "RTP",
                  "artworkUrl160": "https://cdn.example.com/160.jpg",
                  "primaryGenreName": "News"
                },
                {
                  "collectionName": "Missing Both Feed And Id",
                  "artistName": "Nobody"
                }
              ]
            }
        """.trimIndent()

        val dirParsed = AppleDirectorySearchDataSource.parseSearchResponse(json)
        assertEquals(1, dirParsed.size)
        assertEquals("apple_show_445566", dirParsed.first().feedUrl)
        assertEquals(445566L, dirParsed.first().collectionId)
        assertEquals("https://cdn.example.com/160.jpg", dirParsed.first().artworkUrl)

        val mixParsed = AppleMagicMixCatalogClient.parseShowSearchResponse(json)
        assertEquals(1, mixParsed.size)
        assertEquals("apple_show_445566", mixParsed.first().feedUrl)
        assertEquals(445566L, mixParsed.first().collectionId)

        val channel = AppleCatalogMaterializer.toPodcastChannel(mixParsed.first())
        assertNotNull(channel)
        assertEquals("apple_show_445566", channel?.feedUrl)
        assertEquals("apple_445566", channel?.channelId)
    }

    @Test
    fun `PodcastUrlResolver recognizes direct signed audio URLs without scraping HTML`() = runBlocking {
        val signedMp3 = "https://127.0.0.1:1/media/ep01.mp3?token=abc123&expires=999"
        val anchoredM4a = "https://127.0.0.1:1/media/ep02.m4a?aid=1#t=42"
        val webPage = "https://example.com/episodes/123"

        assertTrue(PodcastUrlResolver.hasDirectAudioExtension(signedMp3))
        assertTrue(PodcastUrlResolver.hasDirectAudioExtension(anchoredM4a))
        assertFalse(PodcastUrlResolver.hasDirectAudioExtension(webPage))

        assertEquals(signedMp3, PodcastUrlResolver.resolveAudioUrl(signedMp3))
        assertEquals(anchoredM4a, PodcastUrlResolver.resolveAudioUrl(anchoredM4a))
    }

    @Test
    fun `LydraRssResolver and AppleIdAndUrlHelper resolve Apple show and episode IDs via lookup`() = runBlocking {
        val showLookupJson = """
            {
              "resultCount": 1,
              "results": [
                {
                  "wrapperType": "collection",
                  "collectionId": 554433,
                  "collectionName": "Cultura Digital",
                  "artistName": "Estúdio Sul",
                  "feedUrl": "https://feeds.example.net/cultura.xml",
                  "artworkUrl600": "https://cdn.example.net/cultura600.jpg",
                  "primaryGenreName": "Technology",
                  "trackCount": 18
                }
              ]
            }
        """.trimIndent()
        val epLookupJson = """
            {
              "resultCount": 1,
              "results": [
                {
                  "wrapperType": "podcastEpisode",
                  "kind": "podcast-episode",
                  "trackId": 998877,
                  "collectionId": 554433,
                  "trackName": "Futuro do Áudio",
                  "collectionName": "Cultura Digital",
                  "artistName": "Estúdio Sul",
                  "episodeUrl": "https://cdn.example.net/ep998877.mp3?sign=ok",
                  "artworkUrl600": "https://cdn.example.net/ep600.jpg",
                  "trackTimeMillis": 1800000,
                  "releaseDate": "2026-03-10T10:00:00Z"
                }
              ]
            }
        """.trimIndent()

        LoopbackLookupServer { target ->
            when {
                target.contains("id=554433") -> showLookupJson
                target.contains("id=998877") -> epLookupJson
                else -> """{"results":[]}"""
            }
        }.use { server ->
            ApplePodcastClient.setBaseUrl("${server.baseUrl()}/")

            val resolvedFromWeb = LydraRssResolver.resolveRssUrl("https://podcasts.apple.com/pt/podcast/cultura/id554433")
            val resolvedFromSynthetic = LydraRssResolver.resolveRssUrl("apple_show_554433")
            assertEquals("https://feeds.example.net/cultura.xml", resolvedFromWeb)
            assertEquals("https://feeds.example.net/cultura.xml", resolvedFromSynthetic)

            val epCandidate = AppleIdAndUrlHelper.lookupEpisodeByTrackId(998877L, baseUrl = server.baseUrl())
            assertNotNull(epCandidate)
            val materialized = AppleCatalogMaterializer.toPodcastEpisode(epCandidate!!, linkedShow = null)
            assertNotNull(materialized)
            assertEquals("apple_ep_998877", materialized?.id)
            assertEquals("apple_show_554433", materialized?.feedUrl)
            assertEquals("https://cdn.example.net/ep998877.mp3?sign=ok", materialized?.audioUrl)

            val audioFallback = AppleIdAndUrlHelper.resolveEpisodeAudioFallback(
                PodcastEpisode(
                    id = "apple_ep_998877",
                    title = "Futuro do Áudio",
                    description = "Desc",
                    creatorName = "Estúdio Sul",
                    creatorAvatar = "",
                    topic = "Podcast",
                    audioUrl = "",
                    cutStartMs = 0L,
                    cutEndMs = 600_000L,
                    fullDuration = "30:00",
                    fullDurationMs = 1_800_000L,
                    cutDuration = "10:00",
                    youtubeUrl = "",
                    likesCount = 0,
                    sharesCount = 0,
                    tipsCount = 0,
                    summaryText = null,
                    feedUrl = "apple_show_554433"
                ),
                baseUrl = server.baseUrl()
            )
            assertEquals("https://cdn.example.net/ep998877.mp3?sign=ok", audioFallback)
        }
    }

    @Test
    fun `NavigationStagingCache matches episodes and channels across normalized keys and collection IDs`() {
        val channel = PodcastChannel(
            feedUrl = "https://feeds.example.com/podcast/",
            channelId = "apple_321321",
            title = "Ciência Hoje",
            description = "Podcast semanal",
            category = "Ciência"
        )
        val episode = PodcastEpisode(
            id = "apple_ep_765",
            title = "Episódio 1",
            description = "Resumo",
            creatorName = "Ciência Hoje",
            creatorAvatar = "",
            topic = "Ciência",
            audioUrl = "https://cdn.example.com/1.mp3",
            cutStartMs = 0L,
            cutEndMs = 600_000L,
            fullDuration = "15:00",
            fullDurationMs = 900_000L,
            cutDuration = "10:00",
            youtubeUrl = "",
            likesCount = 0,
            sharesCount = 0,
            tipsCount = 0,
            summaryText = null,
            channelId = channel.channelId,
            feedUrl = channel.feedUrl
        )

        NavigationStagingCache.stageChannel(channel)
        NavigationStagingCache.stageEpisode(episode)

        assertEquals(episode, NavigationStagingCache.getEpisode("apple_ep_765"))
        assertEquals(channel, NavigationStagingCache.getChannel("http://feeds.example.com/podcast"))
        assertEquals(channel, NavigationStagingCache.getChannel("apple_show_321321"))
        assertEquals(channel, NavigationStagingCache.getChannel("https://podcasts.apple.com/pt/podcast/ci/id321321"))
    }

    private class LoopbackLookupServer(
        private val router: (String) -> String
    ) : AutoCloseable {
        private val serverSocket = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        private val executor = Executors.newSingleThreadExecutor()
        val recordedTargets: MutableList<String> = Collections.synchronizedList(mutableListOf())

        @Volatile
        private var running = true

        init {
            executor.submit {
                while (running) {
                    val socket = try {
                        serverSocket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    try {
                        socket.use { s ->
                            val input = BufferedInputStream(s.getInputStream())
                            val headers = mutableListOf<String>()
                            while (true) {
                                val line = readLine(input) ?: break
                                if (line.isEmpty()) break
                                headers.add(line)
                            }
                            val target = headers.firstOrNull().orEmpty().split(" ").getOrNull(1).orEmpty()
                            if (target.isNotEmpty()) recordedTargets.add(target)
                            val body = router(target)
                            val bytes = body.toByteArray(StandardCharsets.UTF_8)
                            val response = (
                                "HTTP/1.1 200 OK\r\n" +
                                    "Content-Type: application/json; charset=utf-8\r\n" +
                                    "Content-Length: ${bytes.size}\r\n" +
                                    "Connection: close\r\n\r\n"
                                ).toByteArray(StandardCharsets.US_ASCII)
                            val out = s.getOutputStream()
                            out.write(response)
                            out.write(bytes)
                            out.flush()
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }

        private fun readLine(input: BufferedInputStream): String? {
            val sb = StringBuilder()
            var prev = -1
            while (true) {
                val b = input.read()
                if (b == -1) return if (sb.isEmpty()) null else sb.toString()
                if (b == '\n'.code) {
                    if (prev == '\r'.code && sb.isNotEmpty()) sb.deleteCharAt(sb.length - 1)
                    return sb.toString()
                }
                sb.append(b.toChar())
                prev = b
            }
        }

        fun baseUrl(): String = "http://127.0.0.1:${serverSocket.localPort}"

        override fun close() {
            running = false
            runCatching { serverSocket.close() }
            executor.shutdownNow()
        }
    }
}
