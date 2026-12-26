package com.example.data.rss

import com.example.data.api.EpisodeSmartSummaryHelper
import com.example.data.database.AiLoadStatus
import com.example.data.database.ChapterSource
import com.example.data.database.EpisodeAiCacheContract
import com.example.data.database.EpisodeAiCacheEntity
import com.example.data.database.EpisodeChapter
import com.example.data.database.EpisodeTranscript
import com.example.data.database.PodcastEpisode
import com.example.data.database.TranscriptCue
import com.example.data.database.TranscriptSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptChaptersAndCacheTest {

    @Test
    fun `cache contract validates hash ttl and iso language normalization`() {
        val now = 1_700_000_000_000L
        val audioFp = EpisodeAiCacheContract.computeAudioFingerprint("https://cdn.example.com/ep1.mp3?token=abc")
        val audioFpSame = EpisodeAiCacheContract.computeAudioFingerprint("https://cdn.example.com/ep1.mp3?token=xyz")
        val feedHash = EpisodeAiCacheContract.computeFeedHash("https://feed.example.com", "https://t.vtt", "", "Notas")

        assertEquals(audioFp, audioFpSame)
        assertEquals("pt", EpisodeAiCacheContract.normalizeIsoLanguage("Português"))
        assertEquals("fr", EpisodeAiCacheContract.normalizeIsoLanguage("fr-FR"))
        assertEquals("en", EpisodeAiCacheContract.normalizeIsoLanguage("English"))

        val validCache = EpisodeAiCacheEntity(
            episodeId = "ep1",
            transcriptText = "[00:00] Olá",
            updatedAtMs = now - 1_000L,
            audioUrlFingerprint = audioFp,
            feedHash = feedHash,
            transcriptSource = TranscriptSource.AUTHOR_RSS.name,
            status = AiLoadStatus.READY.name,
            expiresAtMs = now + 60_000L
        )
        assertTrue(EpisodeAiCacheContract.isCacheValid(validCache, audioFp, feedHash, now))
        assertFalse(EpisodeAiCacheContract.isCacheValid(validCache, audioFp, "different_hash", now))
        assertFalse(
            EpisodeAiCacheContract.isCacheValid(
                validCache.copy(expiresAtMs = now - 10L),
                audioFp,
                feedHash,
                now
            )
        )
        assertFalse(
            EpisodeAiCacheContract.isCacheValid(
                validCache.copy(status = AiLoadStatus.FAILED.name),
                audioFp,
                feedHash,
                now
            )
        )
    }

    @Test
    fun `parses webvtt srt json and untimed plain text accurately`() {
        val vtt = """
            WEBVTT
            Language: fr-FR

            00:00:01.000 --> 00:00:05.500
            <v Claire>Bonjour à tous.</v>

            00:00:06.000 --> 00:00:12.000
            Bienvenue dans l'épisode.
        """.trimIndent()

        val parsedVtt = TranscriptCueParser.parseToTranscript("ep_fr", vtt, "https://x.com/ep.vtt", "text/vtt")
        assertNotNull(parsedVtt)
        assertEquals("fr", parsedVtt!!.language)
        assertTrue(parsedVtt.hasExactTimestamps)
        assertEquals(2, parsedVtt.segments.size)
        assertEquals("Claire", parsedVtt.segments[0].speaker)
        assertEquals(1_000L, parsedVtt.segments[0].startMs)
        assertEquals(5_500L, parsedVtt.segments[0].endMs)

        val srt = """
            1
            00:00:10,000 --> 00:00:14,200
            Hello world.

            2
            00:00:15,000 --> 00:00:20,000
            Second cue.
        """.trimIndent()
        val parsedSrt = TranscriptCueParser.parseToTranscript("ep_en", srt, fallbackLanguage = "en")
        assertNotNull(parsedSrt)
        assertEquals("en", parsedSrt!!.language)
        assertEquals(10_000L, parsedSrt.segments[0].startMs)
        assertEquals(14_200L, parsedSrt.segments[0].endMs)

        val json = """
            {"version":"1.0.0","language":"pt-PT","segments":[{"startTime":0,"endTime":8,"speaker":"João","body":"Introdução."},{"startTime":8.5,"body":"Tema central."}]}
        """.trimIndent()
        val parsedJson = TranscriptCueParser.parseToTranscript("ep_pt", json, "https://x.com/t.json")
        assertNotNull(parsedJson)
        assertEquals("pt", parsedJson!!.language)
        assertEquals("João", parsedJson.segments[0].speaker)
        assertEquals(8_500L, parsedJson.segments[1].startMs)

        val plain = "Primeiro parágrafo longo sem timestamps oficiais.\n\nSegundo parágrafo com mais conteúdo sobre tecnologia."
        val parsedPlain = TranscriptCueParser.parseToTranscript(
            episodeId = "ep_txt",
            rawText = plain,
            fallbackLanguage = "pt",
            episodeDurationMs = 120_000L
        )
        assertNotNull(parsedPlain)
        assertFalse(parsedPlain!!.hasExactTimestamps)
        assertEquals(2, parsedPlain.segments.size)
        assertTrue(parsedPlain.segments.last().endMs >= 120_000L)
    }

    @Test
    fun `extracts chapters from show notes and skips invalid lines`() {
        val desc = """
            <p>Neste episódio falamos sobre ciência.</p>
            <p>00:00 Introdução<br/>
            [04:30] O que é Computação Quântica<br/>
            Visita https://example.com às 14:30<br/>
            1:05:10 - Perguntas dos ouvintes</p>
        """.trimIndent()

        val chapters = ShowNotesChapterExtractor.extractChapters(desc, episodeDurationMs = 4_200_000L)
        assertEquals(3, chapters.size)
        assertEquals(ChapterSource.SHOW_NOTES_REGEX.name, chapters[0].source)
        assertEquals("Introdução", chapters[0].title)
        assertEquals(0L, chapters[0].startTimeMs)
        assertEquals(270_000L, chapters[1].startTimeMs)
        assertEquals(3_910_000L, chapters[2].startTimeMs)
        assertEquals(4_200_000L, chapters[2].endTimeMs)
    }

    @Test
    fun `binary search finds active cue efficiently on long episode over 60 min`() {
        val cues = (0 until 1800).map { idx ->
            val start = idx * 3_000L // 90 minutes total
            TranscriptCue(index = idx, startMs = start, endMs = start + 3_000L, text = "Segmento $idx")
        }
        val transcript = EpisodeTranscript(
            episodeId = "long_90m",
            source = TranscriptSource.AUTHOR_RSS,
            language = "pt",
            hasExactTimestamps = true,
            segments = cues
        )
        assertEquals(0, transcript.findActiveCueIndex(0L))
        assertEquals(600, transcript.findActiveCueIndex(1_800_500L))
        assertEquals(1799, transcript.findActiveCueIndex(5_400_000L))
    }

    @Test
    fun `smart summary parser converts plain text and links chapter refs`() {
        val ep = PodcastEpisode(
            id = "ep1", title = "Ep", description = "", creatorName = "Host", creatorAvatar = "",
            topic = "Ciência", audioUrl = "", cutStartMs = 0L, cutEndMs = 0L, fullDuration = "30:00",
            cutDuration = "10:00", youtubeUrl = "", likesCount = 0, sharesCount = 0, tipsCount = 0,
            summaryText = null
        )
        val chapters = listOf(
            EpisodeChapter(id = "c1", title = "Abertura", startTimeMs = 0L, endTimeMs = 120_000L),
            EpisodeChapter(id = "c2", title = "Debate", startTimeMs = 120_000L, endTimeMs = 600_000L)
        )
        val summary = EpisodeSmartSummaryHelper.parseFromPlainText(
            episode = ep,
            rawText = "Síntese: Uma conversa direta.\n- Ideia 1\n- Ideia 2",
            chapters = chapters
        )
        assertNotNull(summary)
        assertEquals("Uma conversa direta.", summary!!.executiveSummary)
        assertEquals(2, summary.keyTakeaways.size)
        assertEquals(2, summary.chapterRefs.size)
        assertTrue(summary.toClipboardText().contains("Debate"))
    }
}
