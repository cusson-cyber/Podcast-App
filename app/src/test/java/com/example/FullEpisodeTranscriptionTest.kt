package com.example

import com.example.data.database.AiLoadStatus
import com.example.data.database.PodcastEpisode
import com.example.data.database.TranscriptSource
import com.example.data.rss.FullEpisodeTranscriber
import com.example.data.rss.TranscriptProgress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FullEpisodeTranscriptionTest {

    private fun sampleEpisode(id: String = "ep_full_1") = PodcastEpisode(
        id = id,
        title = "Episódio Completo de Teste",
        description = "Teste de transcrição integral",
        creatorName = "LydraCast Lab",
        creatorAvatar = "",
        topic = "Tecnologia",
        audioUrl = "https://example.com/audio.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "12:00",
        fullDurationMs = 720_000L,
        cutDuration = "00:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = "",
        language = "pt"
    )

    @Test
    fun transcribesAllChunksSequentiallyAndNormalizesRelativeTimestamps() = runBlocking {
        val episode = sampleEpisode()
        val invokedOffsets = mutableListOf<Long>()
        val progressEvents = mutableListOf<TranscriptProgress>()
        val partialCueCounts = mutableListOf<Int>()
        val partialStatuses = mutableListOf<Pair<TranscriptSource, AiLoadStatus>>()

        val result = FullEpisodeTranscriber.transcribeFullEpisode(
            episode = episode,
            hasUserCredential = { true },
            chunkProvider = { onChunk ->
                // Simulate 3 chunks spanning a 12-minute episode (0s, 240s, 480s)
                onChunk(FullEpisodeTranscriber.StreamChunk(0, ByteArray(16_384), "audio/mpeg", 0L, 3))
                onChunk(FullEpisodeTranscriber.StreamChunk(1, ByteArray(16_384), "audio/mpeg", 240L, 3))
                onChunk(FullEpisodeTranscriber.StreamChunk(2, ByteArray(16_384), "audio/mpeg", 480L, 3))
            },
            chunkTranscriber = { _, _, _, _, _, offsetSec ->
                invokedOffsets += offsetSec
                // Intentionally emit RELATIVE [00:00] timestamps on chunks 1 & 2 to verify alignment safety net
                when (offsetSec) {
                    0L -> "[00:05] (Ana): Bem-vindos ao episódio completo.\n[01:20] (João): Vamos começar pelo início."
                    240L -> "[00:02] (Ana): Agora na segunda parte do episódio.\n[01:45] (João): Este ponto é crucial."
                    else -> "[00:10] (Ana): Chegamos à parte final e conclusões.\n[02:15] (João): Obrigado por ouvir."
                }
            },
            onProgress = { progressEvents += it },
            onPartialTranscript = { partial ->
                partialCueCounts += partial.cues.size
                partialStatuses += (partial.source to partial.status)
            }
        )

        assertNotNull(result)
        val transcript = result!!
        assertEquals(TranscriptSource.AI_GENERATED, transcript.source)
        assertEquals(AiLoadStatus.READY, transcript.status)
        assertTrue(partialStatuses.all { it == (TranscriptSource.AI_STREAMING to AiLoadStatus.PARTIAL) })
        assertEquals(listOf(0L, 240L, 480L), invokedOffsets)
        assertEquals(6, transcript.cues.size)
        // Verify incremental publication after every chunk
        assertEquals(listOf(2, 4, 6), partialCueCounts)
        // Verify monotonic episode-wide timestamps beyond the first 3 minutes
        assertTrue(transcript.segments[2].startMs >= 240_000L)
        assertTrue(transcript.segments[4].startMs >= 480_000L)
        assertTrue(transcript.segments.zipWithNext().all { (a, b) -> b.startMs >= a.startMs })
        // Verify progress reached chunk 3/3
        assertTrue(progressEvents.any { it.currentChunk == 1 && it.totalChunks == 3 })
        assertTrue(progressEvents.any { it.currentChunk == 3 && it.totalChunks == 3 })
    }

    @Test
    fun blocksTranscriptionCleanlyWhenUserHasNoByokKey() = runBlocking {
        var called = false
        val result = FullEpisodeTranscriber.transcribeFullEpisode(
            episode = sampleEpisode(),
            hasUserCredential = { false },
            chunkProvider = { onChunk ->
                onChunk(FullEpisodeTranscriber.StreamChunk(0, ByteArray(16_384), "audio/mpeg", 0L, 1))
            },
            chunkTranscriber = { _, _, _, _, _, _ ->
                called = true
                "[00:00] Nunca deve correr"
            }
        )
        assertNull(result)
        assertEquals(false, called)
    }

    @Test
    fun survivesSingleTransientChunkFailureWithoutLosingRestOfEpisode() = runBlocking {
        val result = FullEpisodeTranscriber.transcribeFullEpisode(
            episode = sampleEpisode(),
            hasUserCredential = { true },
            chunkProvider = { onChunk ->
                onChunk(FullEpisodeTranscriber.StreamChunk(0, ByteArray(16_384), "audio/mpeg", 0L, 3))
                onChunk(FullEpisodeTranscriber.StreamChunk(1, ByteArray(16_384), "audio/mpeg", 180L, 3))
                onChunk(FullEpisodeTranscriber.StreamChunk(2, ByteArray(16_384), "audio/mpeg", 360L, 3))
            },
            chunkTranscriber = { _, _, _, _, _, offsetSec ->
                when (offsetSec) {
                    180L -> throw RuntimeException("transient timeout")
                    0L -> "[00:05] Primeira parte estável."
                    else -> "[06:05] Terceira parte recuperada."
                }
            }
        )
        assertNotNull(result)
        assertEquals(2, result!!.segments.size)
        assertEquals("Primeira parte estável.", result.segments[0].text)
        assertEquals("Terceira parte recuperada.", result.segments[1].text)
    }
}
