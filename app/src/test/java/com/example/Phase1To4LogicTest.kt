package com.example

import com.example.core.player.PlaybackEffectsAndSleepController
import com.example.data.api.DailyBriefingAndQueueAiHelper
import com.example.data.api.EpisodeQaAndChaptersAiHelper
import com.example.data.database.EpisodeAiCacheEntity
import com.example.data.database.PodcastEpisode
import com.example.data.database.SmartFolderRuleSpec
import com.example.data.repository.SmartFolderRuleEngine
import com.example.data.repository.UnifiedSearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class Phase1To4LogicTest {

    @Test
    fun qaHelper_parsesDistinctTimestampTokensToMilliseconds() {
        val text = "Isso é explicado aos [01:30], depois retomado em 12:05 e novamente em [01:02:10]."
        val tokens = EpisodeQaAndChaptersAiHelper.parseTimestampTokens(text)

        assertEquals(3, tokens.size)
        assertEquals("01:30" to 90_000L, tokens[0])
        assertEquals("12:05" to 725_000L, tokens[1])
        assertEquals("01:02:10" to 3_730_000L, tokens[2])
    }

    @Test
    fun briefingHelper_parsesTargetMinutesAndBuildsLocalBriefing() {
        assertEquals(25, DailyBriefingAndQueueAiHelper.parseTargetMinutes("Quero 25 minutos de notícias de tech"))
        assertEquals(60, DailyBriefingAndQueueAiHelper.parseTargetMinutes("Caminhada de 60 min sobre ciência"))

        val eps = listOf(
            sampleEpisode("ep1", "Resumo Tech", durationMs = 900_000L),
            sampleEpisode("ep2", "IA em 2026", durationMs = 1_200_000L)
        )
        val briefing = DailyBriefingAndQueueAiHelper.buildLocalDailyBriefing(eps)
        assertEquals(2, briefing.episodeIds.size)
        assertTrue(briefing.summaryText.contains("Resumo Tech"))
    }

    @Test
    fun smartFolderRuleEngine_roundTripsJsonAndFiltersCombinableRules() {
        val rule = SmartFolderRuleSpec(
            maxDurationMinutes = 20,
            unplayedOnly = true,
            downloadedOnly = true,
            recentDays = 7,
            topicFilter = "Tecnologia",
            languageFilter = "Português"
        )
        val encoded = SmartFolderRuleEngine.encodeRule(rule)
        val decoded = SmartFolderRuleEngine.decodeRule(encoded)
        assertEquals(rule, decoded)

        val now = 1_750_000_000_000L
        val valid = sampleEpisode(
            id = "match",
            title = "Computação Quântica",
            topic = "Tecnologia",
            language = "Português",
            durationMs = 15 * 60_000L,
            isDownloaded = true,
            pubDateMs = now - 2 * 86_400_000L
        )
        val tooLong = valid.copy(id = "long", fullDurationMs = 45 * 60_000L)
        val completed = valid.copy(id = "done")
        val notOffline = valid.copy(id = "online", isDownloaded = false)
        val tooOld = valid.copy(id = "old", pubDateMs = now - 20 * 86_400_000L)

        val matched = SmartFolderRuleEngine.evaluateMatchingEpisodes(
            rule = decoded,
            allEpisodes = listOf(valid, tooLong, completed, notOffline, tooOld),
            downloadedIds = emptySet(),
            completedIds = setOf("done"),
            nowMs = now
        )
        assertEquals(listOf("match"), matched.map { it.id })
    }

    @Test
    fun unifiedSearchEngine_extractsTranscriptHitWithPrecedingTimestamp() {
        val ep = sampleEpisode("ep_tr", "Episódio com Transcrição")
        val cache = EpisodeAiCacheEntity(
            episodeId = "ep_tr",
            transcriptText = "[00:15] Boas vindas ao programa.\n[03:42] Hoje exploramos arquitetura distribuída em detalhe."
        )
        val hit = UnifiedSearchEngine.extractTranscriptHit(cache, "arquitetura", ep)
        assertNotNull(hit)
        assertEquals(222_000L, hit!!.jumpTimestampMs)
        assertTrue(hit.snippet.contains("arquitetura", ignoreCase = true))
    }

    @Test
    fun playbackSleepController_computesSmoothFadeVolume() {
        assertEquals(1.0f, PlaybackEffectsAndSleepController.computeFadeVolume(10_000L, 8_000L), 0.001f)
        assertEquals(0.5f, PlaybackEffectsAndSleepController.computeFadeVolume(4_000L, 8_000L), 0.001f)
        assertEquals(0.05f, PlaybackEffectsAndSleepController.computeFadeVolume(0L, 8_000L), 0.001f)
    }

    private fun sampleEpisode(
        id: String,
        title: String,
        topic: String = "Geral",
        language: String = "Português",
        durationMs: Long = 900_000L,
        isDownloaded: Boolean = false,
        pubDateMs: Long = 1_750_000_000_000L
    ) = PodcastEpisode(
        id = id,
        title = title,
        description = "Descrição de teste",
        creatorName = "Criador",
        creatorAvatar = "https://cdn.example.com/art.jpg",
        topic = topic,
        language = language,
        audioUrl = "https://cdn.example.com/$id.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "15:00",
        fullDurationMs = durationMs,
        cutDuration = "15:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null,
        isDownloaded = isDownloaded,
        pubDateMs = pubDateMs,
        feedUrl = "https://cdn.example.com/feed.xml"
    )
}
