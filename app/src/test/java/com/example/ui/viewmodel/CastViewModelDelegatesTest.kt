package com.example.ui.viewmodel

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.data.repository.RemoteConfigRepository
import com.example.data.rss.RssParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CastViewModelDelegatesTest {

    @Test
    fun `toDurationSeconds parses hh_mm_ss, mm_ss, ss, and falls back to 1200 on invalid input`() {
        assertEquals(3723, "01:02:03".toDurationSeconds())
        assertEquals(930, "15:30".toDurationSeconds())
        assertEquals(45, "45".toDurationSeconds())
        assertEquals(1200, "invalid".toDurationSeconds())
        assertEquals(1200, "".toDurationSeconds())
    }

    @Test
    fun `CastViewModel nested data classes preserve defaults and values`() {
        val stats = CastViewModel.ChannelStats(
            unplayedCount = 4,
            progress = 0.75f,
            hasNew = true
        )
        assertEquals(4, stats.unplayedCount)
        assertEquals(0.75f, stats.progress, 0.0001f)
        assertTrue(stats.hasNew)
        assertEquals(0L, stats.lastEpisodePosition)
        assertEquals(0L, stats.lastEpisodeDuration)

        val opml = CastViewModel.OpmlImportSummary(
            totalFound = 10,
            importedCount = 7,
            alreadySubscribedCount = 2,
            failedCount = 1
        )
        assertEquals(10, opml.totalFound)
        assertEquals(7, opml.importedCount)
        assertEquals(2, opml.alreadySubscribedCount)
        assertEquals(1, opml.failedCount)
    }

    @Test
    fun `diversifyEpisodesByCreator interleaves creators without consecutive repeats`() {
        val episodes = listOf(
            sampleEpisode("a1", "Creator Alpha"),
            sampleEpisode("a2", "Creator Alpha"),
            sampleEpisode("a3", "Creator Alpha"),
            sampleEpisode("b1", "Creator Beta"),
            sampleEpisode("b2", "Creator Beta"),
            sampleEpisode("c1", "Creator Gamma")
        )

        val diversified = CastFeedAndDiscoveryDelegate.diversifyEpisodesByCreator(episodes)
        assertEquals(6, diversified.size)
        for (i in 0 until diversified.size - 1) {
            assertFalse(
                "Consecutive episodes from ${diversified[i].creatorName}",
                diversified[i].creatorName.equals(diversified[i + 1].creatorName, ignoreCase = true)
            )
        }
    }

    @Test
    fun `CastRadioAndLiveDelegate updates live stream, chat, speak state, and radio filters cleanly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val repo = CastRepository(app, RemoteConfigRepository(app), RssParser())
            val delegate = CastRadioAndLiveDelegate(app, scope, repo)

            assertFalse(delegate.liveRoom.value.isStreaming)
            assertTrue(delegate.activeRooms.value.isEmpty())

            // Without an authenticated Firebase user, creating a live room fails cleanly without fake rooms
            val resultDeferred = kotlinx.coroutines.CompletableDeferred<Result<String>>()
            delegate.createLiveRoom("Sala Teste") { resultDeferred.complete(it) }
            val result = kotlinx.coroutines.runBlocking {
                kotlinx.coroutines.withTimeout(3000L) { resultDeferred.await() }
            }
            assertTrue(result.isFailure)
            assertFalse(delegate.liveRoom.value.isStreaming)
            assertTrue(delegate.liveRoomError.value?.isNotBlank() == true)

            delegate.clearLiveRoomError()
            assertEquals(null, delegate.liveRoomError.value)

            delegate.sendLiveChatMessage("   ")
            assertEquals(null, delegate.liveRoomError.value)

            delegate.updateRadioSearchQuery("RTP")
            delegate.setRadioRegionFilter("Portugal")
            delegate.setRadioCategoryFilter("Notícias")
            delegate.setLiveScreenVisible(true)
            assertEquals("RTP", delegate.radioSearchQuery.value)
            assertEquals("Portugal", delegate.selectedRadioRegion.value)
            assertEquals("Notícias", delegate.selectedRadioCategory.value)
            assertTrue(delegate.isLiveScreenVisible.value)
        } finally {
            scope.cancel()
        }
    }

    private fun sampleEpisode(id: String, creator: String): PodcastEpisode = PodcastEpisode(
        id = id,
        title = "Episódio $id",
        description = "Descrição $id",
        creatorName = creator,
        creatorAvatar = "",
        topic = "Tecnologia",
        audioUrl = "https://example.com/$id.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "10:00",
        fullDurationMs = 600_000L,
        cutDuration = "10:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null
    )

    @Test
    fun `AI helpers fail gracefully without crashing when FirebaseAiEngine is uninitialized`() {
        com.example.core.ai.FirebaseAiEngine.resetForTest()
        kotlinx.coroutines.runBlocking {
            val textFailure = runCatching {
                com.example.core.ai.FirebaseAiEngine.streamText("Teste de estabilidade")
            }
            assertTrue(textFailure.isFailure)

            val jsonFailure = runCatching {
                com.example.core.ai.FirebaseAiEngine.streamStructuredJson(
                    prompt = "Teste JSON",
                    schema = com.google.firebase.ai.type.Schema.obj(emptyMap())
                )
            }
            assertTrue(jsonFailure.isFailure)

            val chatFailure = runCatching {
                com.example.core.ai.FirebaseAiEngine.streamChat(emptyList(), "Olá")
            }
            assertTrue(chatFailure.isFailure)

            val chunkResult = com.example.core.ai.FirebaseAiEngine.transcribeAudioChunk(
                audioBytes = byteArrayOf(1, 2, 3),
                mimeType = "audio/mpeg",
                title = "Teste",
                creatorName = "Autor",
                language = "pt"
            )
            assertEquals(null, chunkResult)

            val richSummary = com.example.data.api.GeminiEpisodeInsightsHelper.generateRichEpisodeSummary(
                episode = sampleEpisode("safe_1", "Criador Seguro"),
                transcriptSnippet = "Conteúdo de teste sobre finanças pessoais e tecnologia."
            )
            assertTrue(richSummary.isNotBlank())

            val rec = com.example.feature.foryou.PodcastRecommendation(
                id = "safe_rec_1",
                title = "Episódio Seguro",
                author = "Autor",
                category = "Finanças",
                theme = "Finanças",
                lang = "pt",
                region = "Portugal",
                audio = "https://example.com/safe.mp3",
                imageUrl = "",
                description = "Explicação prática sobre poupança e organização financeira.",
                fullDurationMs = 600_000L
            )
            val aiHook = com.example.feature.foryou.ForYouAiHookHelper.generateHook(rec)
            assertEquals("safe_rec_1", aiHook.episodeId)
            assertTrue(aiHook.hookLine.isNotBlank())
            assertFalse(aiHook.fromCloudAi)
        }
    }
}
