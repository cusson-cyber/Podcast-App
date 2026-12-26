package com.example.data.api

import com.example.data.database.ChapterRef
import com.example.data.database.EpisodeAiCacheContract
import com.example.data.database.EpisodeChapter
import com.example.data.database.EpisodeSmartSummary
import com.example.data.database.EpisodeTranscript
import com.example.data.database.PodcastEpisode
import com.example.data.rss.ChapterHelper
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@JsonClass(generateAdapter = true)
data class AiSmartSummaryJson(
    @param:Json(name = "executiveSummary") val executiveSummary: String = "",
    @param:Json(name = "keyTakeaways") val keyTakeaways: List<String> = emptyList(),
    @param:Json(name = "chapterStartSeconds") val chapterStartSeconds: List<Double> = emptyList()
)

object EpisodeSmartSummaryHelper {
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val bulletRegex = Regex("""^\s*(?:[-*•]|\d+[.)])\s+(.+)$""")

    /**
     * Zero-cost converter turning existing plain-text summaries + chapters into a structured
     * [EpisodeSmartSummary] with clickable chapter jump chips.
     */
    fun parseFromPlainText(
        episode: PodcastEpisode,
        rawText: String?,
        chapters: List<EpisodeChapter> = emptyList(),
        sourceOverride: String? = null
    ): EpisodeSmartSummary? {
        val text = rawText?.trim().orEmpty()
        if (text.isBlank()) return null

        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        val takeaways = mutableListOf<String>()
        val proseLines = mutableListOf<String>()

        for (line in lines) {
            val bullet = bulletRegex.matchEntire(line)
            if (bullet != null) {
                takeaways += bullet.groupValues[1].trim()
            } else {
                val cleaned = line
                    .removePrefix("Síntese:")
                    .removePrefix("Resumo:")
                    .trim()
                if (cleaned.isNotBlank()) proseLines += cleaned
            }
        }

        val executive = proseLines.joinToString(" ").trim()
            .ifBlank { takeaways.firstOrNull().orEmpty() }
            .take(500)
        val matchedRefs = buildChapterRefs(chapters, text)
        val effectiveSource = sourceOverride ?: if (GeminiEpisodeInsightsHelper.isLocalOrPlaceholderSummary(text)) {
            "LOCAL"
        } else {
            "AI"
        }

        return EpisodeSmartSummary(
            executiveSummary = executive,
            keyTakeaways = takeaways.take(6),
            chapterRefs = matchedRefs,
            source = effectiveSource,
            language = EpisodeAiCacheContract.normalizeIsoLanguage(episode.language),
            updatedAtMs = System.currentTimeMillis()
        )
    }

    fun buildLocalSmartSummary(
        episode: PodcastEpisode,
        chapters: List<EpisodeChapter> = emptyList(),
        transcript: EpisodeTranscript? = null
    ): EpisodeSmartSummary {
        val cleanDesc = episode.description
            .replace(Regex("<[^>]*>"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        val sentences = cleanDesc.split(Regex("""(?<=[.!?])\s+"""))
            .map { it.trim() }
            .filter { it.length > 20 }
        val executive = sentences.take(2).joinToString(" ")
            .ifBlank { "${episode.title} — ${episode.creatorName}" }
            .take(400)
        val takeaways = when {
            chapters.isNotEmpty() -> chapters.take(4).map {
                "[${ChapterHelper.formatChapterTime(it.startTimeMs)}] ${it.title}"
            }
            sentences.size > 2 -> sentences.drop(2).take(3)
            transcript != null && transcript.segments.isNotEmpty() ->
                transcript.segments.take(3).map { "[${it.timestampLabel}] ${it.text.take(120)}" }
            else -> emptyList()
        }
        return EpisodeSmartSummary(
            executiveSummary = executive,
            keyTakeaways = takeaways,
            chapterRefs = chapters.take(6).map { ch ->
                ChapterRef(
                    chapterId = ch.id.ifBlank { "${ch.startTimeMs}" },
                    title = ch.title,
                    startMs = ch.startTimeMs
                )
            },
            source = "LOCAL",
            language = EpisodeAiCacheContract.normalizeIsoLanguage(episode.language),
            updatedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun generateStructuredSummary(
        episode: PodcastEpisode,
        chapters: List<EpisodeChapter> = emptyList(),
        transcript: EpisodeTranscript? = null,
        transcriptFallbackText: String? = null
    ): EpisodeSmartSummary = withContext(Dispatchers.IO) {
        if (!GeminiClient.isAiReady()) {
            return@withContext buildLocalSmartSummary(episode, chapters, transcript)
        }
        val cleanDesc = episode.description.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()
        val transcriptHint = transcript?.toCompactTextForAi(maxChars = 5000)
            ?: transcriptFallbackText?.take(5000).orEmpty()
        val chaptersBlock = chapters.take(12).joinToString("\n") {
            "- [${ChapterHelper.formatChapterTime(it.startTimeMs)}] (${it.startTimeMs / 1000L}s) ${it.title}"
        }
        val lang = EpisodeAiCacheContract.normalizeIsoLanguage(episode.language)

        val prompt = """
            Produz um resumo estruturado em Português (fiel apenas aos factos abaixo, sem inventar citações).
            Episódio: "${episode.title}" | Programa: "${episode.creatorName}" | Idioma original: $lang
            Descrição: "${cleanDesc.take(1800)}"
            ${if (chaptersBlock.isNotBlank()) "Capítulos existentes:\n$chaptersBlock" else ""}
            ${if (transcriptHint.isNotBlank()) "Transcrição real:\n$transcriptHint" else ""}
            Devolve 1 síntese executiva curta (2 frases), 3 a 5 pontos-chave objetivos e os timestamps (em segundos) dos capítulos mais relevantes.
        """.trimIndent()

        val rawJson = try {
            val resp = GeminiClient.executeWithUserCredential(
                GeminiRequest(
                    contents = listOf(
                        GeminiContent(
                            parts = listOf(
                                GeminiPart(
                                    text = "$prompt\nResponde APENAS JSON válido: {\"executiveSummary\":\"...\",\"keyTakeaways\":[\"...\"],\"chapterStartSeconds\":[0]}"
                                )
                            )
                        )
                    ),
                    generationConfig = GeminiGenerationConfig(temperature = 0.3f, maxOutputTokens = 900)
                )
            )
            GeminiClient.stripMarkdownJsonFences(GeminiClient.extractText(resp).orEmpty())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            ""
        }

        val parsed = runCatching {
            moshi.adapter(AiSmartSummaryJson::class.java).fromJson(rawJson)
        }.getOrNull() ?: return@withContext buildLocalSmartSummary(episode, chapters, transcript)

        val exec = parsed.executiveSummary.trim()
        val bullets = parsed.keyTakeaways.map { it.trim() }.filter { it.isNotBlank() }.take(6)
        if (exec.isBlank() && bullets.isEmpty()) {
            return@withContext buildLocalSmartSummary(episode, chapters, transcript)
        }

        val refs = if (chapters.isNotEmpty() && parsed.chapterStartSeconds.isNotEmpty()) {
            parsed.chapterStartSeconds.mapNotNull { sec ->
                val targetMs = (sec * 1000.0).toLong().coerceAtLeast(0L)
                val idx = ChapterHelper.findCurrentChapterIndex(chapters, targetMs)
                chapters.getOrNull(idx)
            }.distinctBy { it.startTimeMs }.take(6).map { ch ->
                ChapterRef(
                    chapterId = ch.id.ifBlank { "${ch.startTimeMs}" },
                    title = ch.title,
                    startMs = ch.startTimeMs
                )
            }
        } else {
            buildChapterRefs(chapters, "$exec\n${bullets.joinToString("\n")}")
        }

        EpisodeSmartSummary(
            executiveSummary = exec,
            keyTakeaways = bullets,
            chapterRefs = refs,
            source = "AI",
            language = lang,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    private fun buildChapterRefs(chapters: List<EpisodeChapter>, text: String): List<ChapterRef> {
        if (chapters.isNotEmpty()) {
            return chapters.take(6).map { ch ->
                ChapterRef(
                    chapterId = ch.id.ifBlank { "${ch.startTimeMs}" },
                    title = ch.title,
                    startMs = ch.startTimeMs
                )
            }
        }
        return EpisodeQaAndChaptersAiHelper.parseTimestampTokens(text)
            .take(5)
            .mapIndexed { idx, (label, ms) ->
                ChapterRef(chapterId = "ts_${ms}_$idx", title = "Ir para $label", startMs = ms)
            }
    }
}
