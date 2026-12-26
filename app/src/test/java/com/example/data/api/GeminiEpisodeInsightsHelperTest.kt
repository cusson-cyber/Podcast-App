package com.example.data.api

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.ai.UserAiCredentialStore
import com.example.data.database.PodcastEpisode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class GeminiEpisodeInsightsHelperTest {

    private lateinit var context: Context
    private lateinit var store: UserAiCredentialStore
    private lateinit var originalGeminiUrl: String

    private val sampleEpisode = PodcastEpisode(
        id = "ep_cuisine_fr_1",
        title = "Vocabulaire de la cuisine française",
        description = "<p>Aprenda expressões reais de gastronomia e receitas francesas.</p>",
        creatorName = "Français Authentique",
        creatorAvatar = "https://cdn.example.com/cuisine.jpg",
        topic = "Educação",
        audioUrl = "https://cdn.example.com/cuisine.mp3",
        cutStartMs = 0L,
        cutEndMs = 300_000L,
        fullDuration = "14:30",
        fullDurationMs = 870_000L,
        cutDuration = "05:00",
        youtubeUrl = "",
        likesCount = 12,
        sharesCount = 2,
        tipsCount = 0,
        summaryText = null,
        language = "FR",
        feedUrl = "https://feeds.example.com/francais-cuisine.xml"
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = UserAiCredentialStore.getInstance(context)
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        store.installTestSecretKey(key)
        store.clearUserApiKey()
        GeminiClient.init(context)
        originalGeminiUrl = GeminiClient.currentBaseUrl
    }

    @After
    fun tearDown() {
        store.clearUserApiKey()
        store.installTestSecretKey(null)
        GeminiClient.setBaseUrl(originalGeminiUrl)
    }

    @Test
    fun `isLocalOrPlaceholderSummary detects blank and warning placeholders while accepting real summaries`() {
        assertTrue(GeminiEpisodeInsightsHelper.isLocalOrPlaceholderSummary(null))
        assertTrue(GeminiEpisodeInsightsHelper.isLocalOrPlaceholderSummary("   "))
        assertTrue(
            GeminiEpisodeInsightsHelper.isLocalOrPlaceholderSummary(
                "⚠️ Chave Gemini pessoal não configurada em Magic Mix."
            )
        )
        assertFalse(
            GeminiEpisodeInsightsHelper.isLocalOrPlaceholderSummary(
                "Síntese: Este episódio apresenta verbos essenciais da cozinha francesa."
            )
        )
    }

    @Test
    fun `summary and transcript takeaways fall back locally when no user key is saved`() = runBlocking {
        val localSummary = GeminiEpisodeInsightsHelper.generateRichEpisodeSummary(sampleEpisode)
        assertTrue(localSummary.contains(sampleEpisode.title))
        assertTrue(localSummary.contains("Definições"))

        val transcript = """
            [00:12] Bonjour à tous, aujourd'hui nous allons parler des ustensiles de cuisine.
            [01:05] Le couteau, la casserole et la poêle sont indispensables pour préparer un bon repas.
            [02:40] N'oubliez pas les épices et les herbes aromatiques pour relever vos plats.
        """.trimIndent()
        val localTakeaways = GeminiEpisodeInsightsHelper.summarizeTranscriptTakeaways(sampleEpisode, transcript)
        assertTrue(localTakeaways.contains("Trechos principais"))
        assertTrue(localTakeaways.contains("ustensiles de cuisine"))
    }

    @Test
    fun `summary, transcript takeaways, and related insights use Gemini with user BYOK key`() = runBlocking {
        store.saveUserApiKey("AIzaSyTestUserProvidedKey1234567890")

        SimpleLoopbackServer { target, body ->
            when {
                target.contains("generateContent") && body.contains("showFeedUrls") -> """
                    {
                      "candidates": [
                        {
                          "content": {
                            "parts": [
                              {
                                "text": "{\"insightSummary\":\"Episódios complementares sobre gastronomia e língua francesa.\",\"episodeIds\":[\"apple_ep_9901\"],\"showFeedUrls\":[\"https://feeds.example.com/bistro.xml\"]}"
                              }
                            ]
                          }
                        }
                      ]
                    }
                """.trimIndent()
                target.contains("generateContent") && body.contains("Analisa a transcrição real") -> """
                    {
                      "candidates": [
                        {
                          "content": {
                            "parts": [
                              {
                                "text": "Ideia central: Vocabulário prático de cozinha em francês.\n- [00:12] Utensílios básicos\n- [01:05] Preparação de receitas"
                              }
                            ]
                          }
                        }
                      ]
                    }
                """.trimIndent()
                target.contains("generateContent") -> """
                    {
                      "candidates": [
                        {
                          "content": {
                            "parts": [
                              {
                                "text": "Síntese: Guia prático em francês sobre vocabulário culinário.\n- Termos essenciais de receitas\n- Ideal para nível intermédio"
                              }
                            ]
                          }
                        }
                      ]
                    }
                """.trimIndent()
                target.contains("entity=podcastEpisode") -> """
                    {
                      "results": [
                        {
                          "wrapperType": "podcastEpisode",
                          "kind": "podcast-episode",
                          "trackId": 9901,
                          "collectionId": 7701,
                          "trackName": "Les desserts de Paris",
                          "collectionName": "Bistro Français",
                          "artistName": "Luc Chef",
                          "description": "Pâtisserie française expliquée lentement.",
                          "episodeUrl": "https://cdn.example.com/desserts.mp3",
                          "feedUrl": "https://feeds.example.com/bistro.xml",
                          "artworkUrl600": "https://cdn.example.com/bistro.jpg",
                          "trackTimeMillis": 720000,
                          "country": "FR"
                        }
                      ]
                    }
                """.trimIndent()
                target.contains("entity=podcast") -> """
                    {
                      "results": [
                        {
                          "collectionId": 7701,
                          "collectionName": "Bistro Français",
                          "artistName": "Luc Chef",
                          "feedUrl": "https://feeds.example.com/bistro.xml",
                          "artworkUrl600": "https://cdn.example.com/bistro.jpg",
                          "primaryGenreName": "Education",
                          "trackCount": 32,
                          "country": "FR"
                        }
                      ]
                    }
                """.trimIndent()
                else -> """{"results": []}"""
            }
        }.use { server ->
            GeminiClient.setBaseUrl("${server.baseUrl()}/")
            val catalogClient = AppleMagicMixCatalogClient(baseUrlProvider = { server.baseUrl() })

            val richSummary = GeminiEpisodeInsightsHelper.generateRichEpisodeSummary(
                episode = sampleEpisode,
                transcriptSnippet = "[00:12] Vocabulaire des ustensiles de cuisine."
            )
            assertTrue(richSummary.contains("Guia prático em francês"))

            val richTakeaways = GeminiEpisodeInsightsHelper.summarizeTranscriptTakeaways(
                episode = sampleEpisode,
                transcript = "[00:12] Les ustensiles et recettes."
            )
            assertTrue(richTakeaways.contains("Ideia central"))

            val related = GeminiEpisodeInsightsHelper.discoverRelatedShowsAndEpisodes(
                context = context,
                episode = sampleEpisode,
                catalogClient = catalogClient
            )
            assertTrue(related.usedAi)
            assertEquals("apple_ep_9901", related.relatedEpisodes.first().id)
            assertEquals("https://feeds.example.com/bistro.xml", related.relatedShows.first().feedUrl)
            assertTrue(server.recordedTargets.any { it.contains("generateContent") })
        }
    }

    private class SimpleLoopbackServer(
        private val responder: (target: String, body: String) -> String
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
                            val buf = ByteArray(16384)
                            val readCount = input.read(buf)
                            val raw = if (readCount > 0) String(buf, 0, readCount, StandardCharsets.UTF_8) else ""
                            val headerEnd = raw.indexOf("\r\n\r\n")
                            val headerPart = if (headerEnd >= 0) raw.substring(0, headerEnd) else raw
                            val bodyPart = if (headerEnd >= 0) raw.substring(headerEnd + 4) else ""
                            val target = headerPart.lineSequence().firstOrNull().orEmpty().split(" ").getOrNull(1).orEmpty()
                            recordedTargets.add(target)

                            val respBody = responder(target, bodyPart).toByteArray(StandardCharsets.UTF_8)
                            val headers = (
                                "HTTP/1.1 200 OK\r\n" +
                                    "Content-Type: application/json; charset=utf-8\r\n" +
                                    "Content-Length: ${respBody.size}\r\n" +
                                    "Connection: close\r\n\r\n"
                                ).toByteArray(StandardCharsets.UTF_8)
                            val out = s.getOutputStream()
                            out.write(headers)
                            out.write(respBody)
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
