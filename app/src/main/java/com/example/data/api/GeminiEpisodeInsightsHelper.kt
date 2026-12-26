package com.example.data.api

import android.content.Context
import com.example.data.database.AppDatabase
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.repository.AppleCatalogMaterializer
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@JsonClass(generateAdapter = true)
data class GeminiRelatedSelectionJson(
    @param:Json(name = "insightSummary") val insightSummary: String? = null,
    @param:Json(name = "episodeIds") val episodeIds: List<String> = emptyList(),
    @param:Json(name = "showFeedUrls") val showFeedUrls: List<String> = emptyList()
)

data class RelatedEpisodeInsights(
    val episodeId: String,
    val insightSummary: String,
    val relatedShows: List<PodcastChannel>,
    val relatedEpisodes: List<PodcastEpisode>,
    val usedAi: Boolean
)

object GeminiEpisodeInsightsHelper {

    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    fun isLocalOrPlaceholderSummary(summary: String?): Boolean {
        if (summary.isNullOrBlank()) return true
        return summary.startsWith("⚠️") ||
            summary.contains("Chave Gemini pessoal não configurada") ||
            summary.contains("Não foi possível contactar o Gemini com a credencial atual") ||
            summary.contains("Adicione uma chave gratuita em Filtros") ||
            summary.contains("Adicione a sua chave API pessoal em Definições")
    }

    suspend fun generateRichEpisodeSummary(
        episode: PodcastEpisode,
        transcriptSnippet: String? = null
    ): String = withContext(Dispatchers.IO) {
        if (!GeminiClient.isAiReady()) {
            return@withContext buildLocalSummaryFallback(episode)
        }

        val cleanDesc = episode.description.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()
        val transcriptBlock = transcriptSnippet
            ?.takeIf { it.isNotBlank() }
            ?.let { "\nTrecho da transcrição real:\n${it.take(2000)}" }
            .orEmpty()

        val prompt = """
            És o curador editorial do LydraCast. Escreve um resumo estruturado e útil em Português para o episódio abaixo, usando apenas os factos fornecidos.
            Título: "${episode.title}"
            Programa/Criador: "${episode.creatorName}"
            Tema: "${episode.topic}"
            Idioma original: "${episode.language}"
            Duração: "${episode.fullDuration}"
            Descrição oficial: "${cleanDesc.take(1500)}"$transcriptBlock

            Estrutura obrigatória (em texto claro e conciso):
            Síntese: 2 frases diretas sobre o episódio.
            - Ponto-chave 1
            - Ponto-chave 2
            - Ponto-chave 3
            - Para quem é recomendado e que tema aprofundar a seguir.
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt)))),
            generationConfig = GeminiGenerationConfig(temperature = 0.45f, maxOutputTokens = 700),
            systemInstruction = GeminiContent(
                parts = listOf(GeminiPart(text = "Produz resumos claros, fiéis à descrição e sem inventar factos ou citações fictícias."))
            )
        )

        return@withContext try {
            val response = GeminiClient.executeWithUserCredential(request)
            val text = GeminiClient.extractText(response)
            text?.takeIf { it.isNotBlank() } ?: buildLocalSummaryFallback(episode)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            buildLocalSummaryFallback(episode)
        }
    }

    suspend fun summarizeTranscriptTakeaways(
        episode: PodcastEpisode,
        transcript: String
    ): String = withContext(Dispatchers.IO) {
        val cleanTranscript = transcript.trim()
        if (cleanTranscript.isBlank()) {
            return@withContext "Nenhuma transcrição disponível para extrair destaques."
        }
        if (!GeminiClient.isAiReady()) {
            return@withContext buildLocalTranscriptHighlights(cleanTranscript)
        }

        val prompt = """
            Analisa a transcrição real deste episódio de podcast ("${episode.title}" de ${episode.creatorName}) e extrai em Português:
            1. Ideia central (1-2 frases)
            2. 3 a 5 pontos-chave com referência aos timestamps presentes na transcrição (se existirem)
            3. Termos ou temas relacionados para continuar a explorar.

            Transcrição:
            ${cleanTranscript.take(6500)}
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt)))),
            generationConfig = GeminiGenerationConfig(temperature = 0.35f, maxOutputTokens = 700),
            systemInstruction = GeminiContent(
                parts = listOf(GeminiPart(text = "Extrai apenas ideias realmente presentes na transcrição fornecida."))
            )
        )

        return@withContext try {
            val response = GeminiClient.executeWithUserCredential(request)
            val text = GeminiClient.extractText(response)
            text?.takeIf { it.isNotBlank() } ?: buildLocalTranscriptHighlights(cleanTranscript)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            buildLocalTranscriptHighlights(cleanTranscript)
        }
    }

    suspend fun discoverRelatedShowsAndEpisodes(
        context: Context,
        episode: PodcastEpisode,
        catalogClient: AppleMagicMixCatalogClient = AppleMagicMixCatalogClient()
    ): RelatedEpisodeInsights = withContext(Dispatchers.IO) {
        val db = AppDatabase.getDatabase(context.applicationContext)
        val localEpisodes = db.episodeDao().getAllEpisodes().firstOrNull().orEmpty()
            .filter { it.id != episode.id && it.audioUrl != episode.audioUrl }
        val localShows = db.podcastChannelDao().getAllChannels().firstOrNull().orEmpty()
            .filter { it.feedUrl != episode.feedUrl }

        val seedQuery = buildString {
            if (episode.topic.isNotBlank() && !episode.topic.equals("Podcast", ignoreCase = true)) {
                append(episode.topic).append(' ')
            }
            append(episode.title.take(48))
        }.trim()

        val aiHint = if (GeminiClient.isAiReady()) {
            try {
                GeminiAppleMagicMixCurator.planSearchQueriesWithGemini(
                    "podcasts e episodios relacionados a ${episode.title} (${episode.topic}) de ${episode.creatorName}"
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }
        } else null

        val materialized = runCatching {
            AppleCatalogMaterializer.discoverAndMaterialize(
                context = context,
                rawPrompt = seedQuery,
                userTopics = setOf(episode.topic).filter { it.isNotBlank() }.toSet(),
                userLanguages = setOf(episode.language).filter { it.isNotBlank() }.toSet(),
                aiQueries = aiHint?.queries.orEmpty(),
                aiCountries = aiHint?.countries.orEmpty(),
                catalogClient = catalogClient
            )
        }.getOrNull()

        val candidateEpisodes = ((materialized?.episodes.orEmpty()) + localEpisodes)
            .filter { it.id != episode.id && it.audioUrl != episode.audioUrl }
            .distinctBy { it.id }
            .take(18)

        val candidateShows = ((materialized?.shows.orEmpty()) + localShows)
            .filter { it.feedUrl != episode.feedUrl && it.feedUrl.isNotBlank() }
            .distinctBy { it.feedUrl }
            .take(10)

        if (candidateEpisodes.isEmpty() && candidateShows.isEmpty()) {
            return@withContext RelatedEpisodeInsights(
                episodeId = episode.id,
                insightSummary = "Ainda não existem sugestões relacionadas disponíveis para este episódio.",
                relatedShows = emptyList(),
                relatedEpisodes = emptyList(),
                usedAi = false
            )
        }

        if (!GeminiClient.isAiReady()) {
            return@withContext buildLocalRelatedFallback(episode, candidateShows, candidateEpisodes)
        }

        val epById = candidateEpisodes.associateBy { it.id }
        val showByFeed = candidateShows.associateBy { it.feedUrl }
        val aiParsed = runCatching {
            val epsBlock = candidateEpisodes.joinToString("\n") { ep ->
                "ID=${ep.id} | Título=${ep.title.take(70)} | Programa=${ep.creatorName.take(32)} | Tema=${ep.topic}"
            }
            val showsBlock = candidateShows.joinToString("\n") { ch ->
                "FEED=${ch.feedUrl} | Nome=${ch.title.take(50)} | Cat=${ch.category}"
            }
            val prompt = """
                Episódio atual: "${episode.title}" | Programa: "${episode.creatorName}" | Tema: "${episode.topic}"
                Seleciona até 5 episodeIds EXATOS e até 4 showFeedUrls EXATOS da lista real abaixo que mais complementam este episódio, e escreve `insightSummary` (2 frases em Português explicando a ligação temática).

                Programas reais:
                ${showsBlock.ifBlank { "(nenhum)" }}

                Episódios reais:
                ${epsBlock.ifBlank { "(nenhum)" }}
            """.trimIndent()

            val rawJson = withTimeoutOrNull(8_000L) {
                val resp = GeminiClient.executeWithUserCredential(
                    GeminiRequest(
                        contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt + "\nResponde APENAS com JSON válido: {\"insightSummary\":\"...\",\"episodeIds\":[\"...\"],\"showFeedUrls\":[\"...\"]}")))),
                        generationConfig = GeminiGenerationConfig(temperature = 0.3f, maxOutputTokens = 450)
                    )
                )
                GeminiClient.stripMarkdownJsonFences(GeminiClient.extractText(resp).orEmpty())
            }.orEmpty()
            if (rawJson.isBlank()) null
            else moshi.adapter(GeminiRelatedSelectionJson::class.java).fromJson(rawJson)
        }.getOrNull()

        val pickedEpisodes = aiParsed?.episodeIds.orEmpty().mapNotNull { epById[it] }.distinctBy { it.id }.take(5)
        val pickedShows = aiParsed?.showFeedUrls.orEmpty().mapNotNull { showByFeed[it] }.distinctBy { it.feedUrl }.take(4)

        return@withContext if (pickedEpisodes.isNotEmpty() || pickedShows.isNotEmpty()) {
            RelatedEpisodeInsights(
                episodeId = episode.id,
                insightSummary = aiParsed?.insightSummary?.takeIf { it.isNotBlank() }
                    ?: "Sugestões selecionadas pelo Gemini com base no tema ${episode.topic.ifBlank { episode.creatorName }}.",
                relatedShows = pickedShows.ifEmpty { candidateShows.take(4) },
                relatedEpisodes = pickedEpisodes.ifEmpty { candidateEpisodes.take(5) },
                usedAi = true
            )
        } else {
            buildLocalRelatedFallback(episode, candidateShows, candidateEpisodes)
        }
    }

    internal fun buildLocalSummaryFallback(episode: PodcastEpisode): String {
        val cleanDesc = episode.description.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim()
        val excerpt = cleanDesc.take(220).ifBlank { "Episódio sobre ${episode.topic.ifBlank { "temas atuais" }}." }
        return buildString {
            append("Síntese: Em \"${episode.title}\" (${episode.creatorName}), o foco está em ${episode.topic.ifBlank { "atualidade" }}.")
            append("\n- ").append(excerpt)
            if (episode.fullDuration.isNotBlank()) {
                append("\n- Duração estimada: ").append(episode.fullDuration)
            }
            append("\n- Adicione a sua chave API pessoal em Definições para resumos aprofundados com Gemini.")
        }
    }

    internal fun buildLocalTranscriptHighlights(transcript: String): String {
        val lines = transcript.lines()
            .map { it.trim() }
            .filter { it.length >= 25 }
            .take(4)
        return if (lines.isEmpty()) {
            "Transcrição carregada. Adicione a sua chave API pessoal em Definições para extrair pontos-chave."
        } else {
            buildString {
                append("Trechos principais da transcrição:")
                lines.forEach { line ->
                    append("\n- ").append(line.take(160))
                }
            }
        }
    }

    internal fun buildLocalRelatedFallback(
        episode: PodcastEpisode,
        shows: List<PodcastChannel>,
        episodes: List<PodcastEpisode>
    ): RelatedEpisodeInsights {
        val topic = episode.topic.ifBlank { episode.creatorName }
        return RelatedEpisodeInsights(
            episodeId = episode.id,
            insightSummary = "Programas e episódios relacionados a $topic encontrados no catálogo local e Apple Podcasts.",
            relatedShows = shows.take(4),
            relatedEpisodes = episodes.take(5),
            usedAi = false
        )
    }
}
