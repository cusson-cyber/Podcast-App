package com.example.data.api

import android.content.Context
import com.example.data.database.PodcastEpisode
import com.example.data.repository.AppleCatalogMaterializer
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@JsonClass(generateAdapter = true)
data class DailyBriefingJson(
    @param:Json(name = "headline") val headline: String = "",
    @param:Json(name = "summaryText") val summaryText: String = "",
    @param:Json(name = "episodeIds") val episodeIds: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class SmartQueuePlanJson(
    @param:Json(name = "title") val title: String = "",
    @param:Json(name = "reasoning") val reasoning: String = "",
    @param:Json(name = "episodeIds") val episodeIds: List<String> = emptyList()
)

data class DailyBriefingResult(
    val headline: String,
    val summaryText: String,
    val episodeIds: List<String>,
    val generatedAtMs: Long = System.currentTimeMillis(),
    val usedAi: Boolean
)

data class SmartQueuePlanResult(
    val title: String,
    val reasoning: String,
    val episodeIds: List<String>,
    val usedAi: Boolean
)

object DailyBriefingAndQueueAiHelper {
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()
    private val durationMinutesRegex = Regex("""(\d{1,3})\s*(?:min|mins|minutos|m\b)""", RegexOption.IGNORE_CASE)

    suspend fun generateDailyBriefing(
        subscribedEpisodes: List<PodcastEpisode>,
        fallbackEpisodes: List<PodcastEpisode>,
        likedTopics: Set<String>
    ): DailyBriefingResult = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        val window48hMs = 48L * 3600L * 1000L
        val pool = (subscribedEpisodes.ifEmpty { fallbackEpisodes })
            .filter { !it.isListened && it.audioUrl.isNotBlank() }
            .sortedByDescending { ep ->
                val isFresh = ep.pubDateMs > 0L && (nowMs - ep.pubDateMs) <= window48hMs
                (if (isFresh) 1_000_000_000_000L else 0L) + ep.pubDateMs
            }
            .distinctBy { it.id }
            .take(12)

        if (pool.isEmpty()) {
            return@withContext DailyBriefingResult(
                headline = "Resumo da Manhã",
                summaryText = "Subscreva ou atualize os seus podcasts para receber um briefing diário dos novos episódios.",
                episodeIds = emptyList(),
                usedAi = false
            )
        }

        if (!GeminiClient.isAiReady()) {
            return@withContext buildLocalDailyBriefing(pool)
        }

        val epById = pool.associateBy { it.id }
        val listBlock = pool.joinToString("\n") { ep ->
            "ID=${ep.id} | Programa=${ep.creatorName.take(36)} | Título=${ep.title.take(80)} | Tema=${ep.topic} | Duração=${ep.fullDuration} | Desc=${ep.description.replace(Regex("<[^>]*>"), " ").take(140)}"
        }
        val topicsHint = likedTopics.take(5).joinToString(", ").ifBlank { "Atualidade" }
        val prompt = """
            Prepara o "Resumo da Manhã" personalizado em Português para o ouvinte do LydraCast.
            Tópicos favoritos: $topicsHint.
            Seleciona até 5 IDs EXATOS da lista abaixo e escreve:
            - `headline`: título curto motivador (máx 45 caracteres).
            - `summaryText`: texto natural pronto para leitura em voz alta (3 a 5 frases conectando os principais temas dos episódios reais, sem listas pesadas).
            - `episodeIds`: array com os IDs escolhidos na melhor ordem de audição.

            Episódios disponíveis:
            $listBlock
        """.trimIndent()

        val rawJson = try {
            val resp = GeminiClient.executeWithUserCredential(
                GeminiRequest(
                    contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = "$prompt\nResponde APENAS JSON: {\"headline\":\"...\",\"summaryText\":\"...\",\"episodeIds\":[\"...\"]}")))),
                    generationConfig = GeminiGenerationConfig(temperature = 0.4f, maxOutputTokens = 800)
                )
            )
            GeminiClient.stripMarkdownJsonFences(GeminiClient.extractText(resp).orEmpty())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            ""
        }

        val parsed = runCatching { moshi.adapter(DailyBriefingJson::class.java).fromJson(rawJson) }.getOrNull()
        val picked = parsed?.episodeIds.orEmpty().mapNotNull { epById[it]?.id }.distinct()
        if (parsed != null && parsed.summaryText.isNotBlank() && picked.isNotEmpty()) {
            DailyBriefingResult(
                headline = parsed.headline.ifBlank { "Resumo da Manhã" },
                summaryText = parsed.summaryText.trim(),
                episodeIds = picked,
                usedAi = true
            )
        } else {
            buildLocalDailyBriefing(pool)
        }
    }

    suspend fun buildSmartQueue(
        context: Context,
        promptText: String,
        localEpisodes: List<PodcastEpisode>,
        completedIds: Set<String>
    ): Pair<SmartQueuePlanResult, List<PodcastEpisode>> = withContext(Dispatchers.IO) {
        val cleanPrompt = promptText.trim().ifBlank { "30 min de episódios recentes" }
        val targetMins = parseTargetMinutes(cleanPrompt)

        val appleMatches = runCatching {
            val aiHint = if (GeminiClient.isAiReady(context)) {
                GeminiAppleMagicMixCurator.planSearchQueriesWithGemini(cleanPrompt)
            } else null
            AppleCatalogMaterializer.discoverAndMaterialize(
                context = context,
                rawPrompt = cleanPrompt,
                aiQueries = aiHint?.queries.orEmpty(),
                aiCountries = aiHint?.countries.orEmpty()
            ).episodes
        }.getOrDefault(emptyList())

        val candidates = (localEpisodes.filter { it.id !in completedIds && !it.isListened } + appleMatches)
            .filter { it.audioUrl.isNotBlank() }
            .distinctBy { it.id }
            .take(28)

        if (candidates.isEmpty()) {
            return@withContext SmartQueuePlanResult(
                title = "Fila Inteligente",
                reasoning = "Não foram encontrados episódios reproduzíveis para este pedido.",
                episodeIds = emptyList(),
                usedAi = false
            ) to emptyList()
        }

        if (!GeminiClient.isAiReady(context)) {
            return@withContext buildLocalSmartQueue(cleanPrompt, targetMins, candidates)
        }

        val epById = candidates.associateBy { it.id }
        val catalogLines = candidates.joinToString("\n") { ep ->
            val mins = ((ep.fullDurationMs / 60_000L).coerceAtLeast(1L))
            "ID=${ep.id} | ${ep.title.take(65)} | ${ep.creatorName.take(28)} | Tema=${ep.topic} | Idioma=${ep.language} | ${mins}m"
        }

        val aiPrompt = """
            Monta uma fila de reprodução inteligente para o pedido: "$cleanPrompt"
            ${if (targetMins != null) "Objetivo de duração total aproximada: $targetMins minutos." else "Seleciona entre 3 e 6 episódios coerentes."}
            Escolhe apenas IDs EXATOS da lista real abaixo e ordena do primeiro ao último a reproduzir.

            Candidatos reais:
            $catalogLines
        """.trimIndent()

        val rawJson = try {
            val resp = GeminiClient.executeWithUserCredential(
                GeminiRequest(
                    contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = "$aiPrompt\nResponde APENAS JSON: {\"title\":\"...\",\"reasoning\":\"...\",\"episodeIds\":[\"...\"]}")))),
                    generationConfig = GeminiGenerationConfig(temperature = 0.35f, maxOutputTokens = 700)
                )
            )
            GeminiClient.stripMarkdownJsonFences(GeminiClient.extractText(resp).orEmpty())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            ""
        }

        val parsed = runCatching { moshi.adapter(SmartQueuePlanJson::class.java).fromJson(rawJson) }.getOrNull()
        val picked = parsed?.episodeIds.orEmpty().mapNotNull { epById[it] }.distinctBy { it.id }
        if (parsed != null && picked.isNotEmpty()) {
            SmartQueuePlanResult(
                title = parsed.title.ifBlank { "Fila Inteligente" },
                reasoning = parsed.reasoning.ifBlank { "Fila curada com ${picked.size} episódios." },
                episodeIds = picked.map { it.id },
                usedAi = true
            ) to picked
        } else {
            buildLocalSmartQueue(cleanPrompt, targetMins, candidates)
        }
    }

    internal fun parseTargetMinutes(prompt: String): Int? =
        durationMinutesRegex.find(prompt)?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(5, 240)

    internal fun buildLocalDailyBriefing(pool: List<PodcastEpisode>): DailyBriefingResult {
        val top = pool.take(4)
        val highlights = top.joinToString(" ") { "• ${it.creatorName}: ${it.title}." }
        return DailyBriefingResult(
            headline = "Resumo da Manhã (${top.size} novidades)",
            summaryText = "Tens ${top.size} episódios novos selecionados: $highlights",
            episodeIds = top.map { it.id },
            usedAi = false
        )
    }

    internal fun buildLocalSmartQueue(
        prompt: String,
        targetMinutes: Int?,
        candidates: List<PodcastEpisode>
    ): Pair<SmartQueuePlanResult, List<PodcastEpisode>> {
        val tokens = prompt.lowercase().split(Regex("\\s+")).filter { it.length >= 3 }
        val scored = candidates.sortedByDescending { ep ->
            val hay = "${ep.title} ${ep.topic} ${ep.language} ${ep.creatorName}".lowercase()
            tokens.count { hay.contains(it) }
        }
        val chosen = mutableListOf<PodcastEpisode>()
        var accMin = 0L
        val limitMin = targetMinutes?.toLong() ?: 90L
        for (ep in scored) {
            val mins = (ep.fullDurationMs / 60_000L).coerceIn(5L, 60L)
            if (chosen.isNotEmpty() && targetMinutes != null && accMin + mins > limitMin + 10L) continue
            chosen += ep
            accMin += mins
            if (chosen.size >= 6 || (targetMinutes != null && accMin >= limitMin)) break
        }
        val finalChosen = chosen.ifEmpty { scored.take(4) }
        return SmartQueuePlanResult(
            title = "Fila: ${prompt.take(28)}",
            reasoning = "Selecionados ${finalChosen.size} episódios (~${accMin.coerceAtLeast(10L)} min).",
            episodeIds = finalChosen.map { it.id },
            usedAi = false
        ) to finalChosen
    }
}
