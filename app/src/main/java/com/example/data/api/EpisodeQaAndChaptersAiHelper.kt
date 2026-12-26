package com.example.data.api

import com.example.data.database.EpisodeChapter
import com.example.data.database.EpisodeQaMessage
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
data class AiGeneratedChapterJson(
    @param:Json(name = "title") val title: String = "",
    @param:Json(name = "startTimeSeconds") val startTimeSeconds: Double = 0.0,
    @param:Json(name = "endTimeSeconds") val endTimeSeconds: Double = 0.0,
    @param:Json(name = "summary") val summary: String = ""
)

@JsonClass(generateAdapter = true)
data class AiGeneratedChaptersPayload(
    @param:Json(name = "chapters") val chapters: List<AiGeneratedChapterJson> = emptyList()
)

object EpisodeQaAndChaptersAiHelper {
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val timestampRegex = Regex("""\[?(\d{1,2}:\d{2}(?::\d{2})?)\]?""")

    fun parseTimestampTokens(text: String): List<Pair<String, Long>> {
        if (text.isBlank()) return emptyList()
        return timestampRegex.findAll(text)
            .mapNotNull { match ->
                val raw = match.groupValues[1]
                val ms = ChapterHelper.parseTimestampToMs(raw) ?: return@mapNotNull null
                raw to ms
            }
            .distinctBy { it.first }
            .take(8)
            .toList()
    }

    suspend fun generateChaptersWithAi(
        episode: PodcastEpisode,
        transcript: String? = null
    ): List<EpisodeChapter> = withContext(Dispatchers.IO) {
        if (!GeminiClient.isAiReady()) return@withContext emptyList()
        val cleanDesc = episode.description.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()
        val totalSec = (episode.fullDurationMs / 1000L).coerceAtLeast(300L)
        val transcriptHint = transcript?.takeIf { it.isNotBlank() }?.let {
            "\nTranscrição real disponível:\n${it.take(6500)}"
        }.orEmpty()

        val prompt = """
            Gera entre 4 e 8 capítulos temáticos lógicos em Português para este episódio de podcast.
            Regras obrigatórias:
            - Primeiro capítulo começa em startTimeSeconds = 0.
            - Todos os tempos devem ser crescentes e estar entre 0 e $totalSec segundos.
            - Usa os timestamps reais da descrição ou transcrição sempre que existirem.
            - Título claro, curto (2 a 6 palavras).

            Episódio: "${episode.title}" | Programa: "${episode.creatorName}" | Tema: "${episode.topic}"
            Duração total aproximada: $totalSec segundos (${episode.fullDuration})
            Descrição: "${cleanDesc.take(2200)}"$transcriptHint
        """.trimIndent()

        val rawJson = try {
            val resp = GeminiClient.executeWithUserCredential(
                GeminiRequest(
                    contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = "$prompt\nDevolve APENAS JSON válido: {\"chapters\":[{\"title\":\"...\",\"startTimeSeconds\":0,\"endTimeSeconds\":120}]}")))),
                    generationConfig = GeminiGenerationConfig(temperature = 0.25f, maxOutputTokens = 1200)
                )
            )
            GeminiClient.stripMarkdownJsonFences(GeminiClient.extractText(resp).orEmpty())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            ""
        }

        if (rawJson.isBlank()) return@withContext emptyList()
        val parsed = runCatching {
            moshi.adapter(AiGeneratedChaptersPayload::class.java).fromJson(rawJson)
        }.getOrNull() ?: return@withContext emptyList()

        val maxMs = if (episode.fullDurationMs > 30_000L) episode.fullDurationMs else totalSec * 1000L
        val mapped = parsed.chapters.mapIndexedNotNull { idx, item ->
            val title = item.title.trim().take(72)
            if (title.isBlank()) return@mapIndexedNotNull null
            val startMs = (item.startTimeSeconds * 1000.0).toLong().coerceIn(0L, (maxMs - 5_000L).coerceAtLeast(0L))
            val endMs = (item.endTimeSeconds * 1000.0).toLong().let {
                if (it > startMs) minOf(it, maxMs) else 0L
            }
            EpisodeChapter(
                title = title.ifBlank { "Capítulo ${idx + 1}" },
                startTimeMs = startMs,
                endTimeMs = endMs,
                id = "ai_${startMs}_$idx",
                shortSummary = item.summary.trim().take(180),
                source = com.example.data.database.ChapterSource.AI_GENERATED.name
            )
        }
        ChapterHelper.normalizeChapters(mapped)
    }

    suspend fun streamEpisodeQaAnswer(
        episode: PodcastEpisode,
        transcript: String?,
        chapters: List<EpisodeChapter>,
        history: List<EpisodeQaMessage>,
        question: String,
        onPartial: (String) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!GeminiClient.isAiReady()) {
            return@withContext Result.failure(MissingAiCredentialException())
        }
        val cleanQuestion = question.trim()
        if (cleanQuestion.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Escreve uma pergunta sobre o episódio."))
        }

        val cleanDesc = episode.description.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()
        val chaptersBlock = if (chapters.isEmpty()) "(sem capítulos)" else {
            chapters.joinToString("\n") { "[${ChapterHelper.formatChapterTime(it.startTimeMs)}] ${it.title}" }
        }
        val transcriptBlock = transcript?.takeIf { it.isNotBlank() }?.take(7000) ?: "(transcrição ainda não carregada)"
        val systemInstruction = """
            És o assistente contextual do LydraCast para responder a perguntas sobre o episódio "${episode.title}" (${episode.creatorName}).
            Usa apenas os factos da descrição, resumo, capítulos e transcrição abaixo.
            Sempre que citares um momento específico da transcrição ou dos capítulos, inclui o timestamp no formato exato [MM:SS] ou [HH:MM:SS].
            Responde em Português de forma clara, objetiva e sem inventar citações.

            Tema: ${episode.topic} | Duração: ${episode.fullDuration}
            Descrição: ${cleanDesc.take(1800)}
            Resumo: ${episode.summaryText.orEmpty().take(900)}
            Capítulos:
            $chaptersBlock
            Transcrição:
            $transcriptBlock
        """.trimIndent()

        return@withContext try {
            val historyText = history.takeLast(6).joinToString("\n") {
                "${if (it.role == "model") "Assistente" else "Utilizador"}: ${it.text}"
            }
            val resp = GeminiClient.executeWithUserCredential(
                GeminiRequest(
                    contents = listOf(
                        GeminiContent(
                            parts = listOf(
                                GeminiPart(text = "$systemInstruction\n\nHistórico:\n$historyText\n\nPergunta: $cleanQuestion")
                            )
                        )
                    ),
                    generationConfig = GeminiGenerationConfig(temperature = 0.35f, maxOutputTokens = 1000)
                )
            )
            val answer = GeminiClient.extractText(resp).orEmpty().also { if (it.isNotBlank()) onPartial(it) }
            if (answer.isBlank()) {
                Result.failure(IllegalStateException("A IA não devolveu resposta para esta pergunta."))
            } else {
                Result.success(answer)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(GeminiByokHelper.formatUserFriendlyError(t), t))
        }
    }
}
