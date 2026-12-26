package com.example.data.api

import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@JsonClass(generateAdapter = true)
data class GeminiSearchPlanJson(
    @param:Json(name = "queries") val queries: List<String> = emptyList(),
    @param:Json(name = "countries") val countries: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GeminiCuratedMixJson(
    @param:Json(name = "mixTitle") val mixTitle: String? = null,
    @param:Json(name = "episodeIds") val episodeIds: List<String> = emptyList(),
    @param:Json(name = "showFeedUrls") val showFeedUrls: List<String> = emptyList()
)

@JsonClass(generateAdapter = true)
data class GeminiAssistantCatalogJson(
    @param:Json(name = "answer") val answer: String? = null,
    @param:Json(name = "suggestedMixTitle") val suggestedMixTitle: String? = null,
    @param:Json(name = "episodeIds") val episodeIds: List<String> = emptyList(),
    @param:Json(name = "showFeedUrls") val showFeedUrls: List<String> = emptyList()
)

data class GeminiSearchHint(
    val queries: List<String>,
    val countries: List<String>
)

data class GeminiCuratedMixResult(
    val title: String,
    val selectedEpisodeIds: List<String>,
    val selectedShowFeedUrls: List<String>,
    val usedAi: Boolean
)

data class GeminiAssistantCatalogResult(
    val answer: String,
    val suggestedMixTitle: String,
    val selectedEpisodeIds: List<String>,
    val selectedShowFeedUrls: List<String>
)

object GeminiAppleMagicMixCurator {

    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    suspend fun planSearchQueriesWithGemini(userPrompt: String): GeminiSearchHint? = withContext(Dispatchers.IO) {
        val clean = userPrompt.trim()
        if (clean.length < 3 || !GeminiClient.isAiReady()) return@withContext null

        val prompt = """
            Converte este pedido de podcasts numa lista curta de termos de pesquisa eficazes para a Apple Podcasts / iTunes Search API.
            Pedido: "$clean"
            Regras:
            - Se o utilizador pedir um tema num idioma específico (ex: cozinha em francês, negócios em inglês), gera queries no idioma alvo e também em inglês/português (máximo 4 queries curtas, 2-4 palavras cada).
            - Indica até 2 códigos de país ISO-2 adequados ao idioma/região (ex: ["FR","CA"] ou ["PT","BR"] ou ["US","GB"]).
            Responde APENAS com JSON válido:
            {"queries":["..."],"countries":["..."]}
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt)))),
            generationConfig = GeminiGenerationConfig(temperature = 0.2f, maxOutputTokens = 200)
        )

        runCatching {
            val cleaned = withTimeoutOrNull(6_000L) {
                val response = GeminiClient.executeWithUserCredential(request)
                GeminiClient.stripMarkdownJsonFences(GeminiClient.extractText(response).orEmpty())
            }.orEmpty()
            if (cleaned.isBlank()) return@runCatching null
            val parsed = moshi.adapter(GeminiSearchPlanJson::class.java).fromJson(cleaned)
            val queries = parsed?.queries.orEmpty().map { it.trim() }.filter { it.length >= 2 }.distinct().take(4)
            val countries = parsed?.countries.orEmpty().map { it.trim().uppercase() }.filter { it.length == 2 }.distinct().take(2)
            if (queries.isEmpty()) null else GeminiSearchHint(queries, countries)
        }.getOrNull()
    }

    suspend fun curateMixFromCandidates(
        prompt: String,
        candidateEpisodes: List<PodcastEpisode>,
        candidateShows: List<PodcastChannel>
    ): Result<GeminiCuratedMixResult> = withContext(Dispatchers.IO) {
        if (!GeminiClient.isAiReady()) {
            return@withContext Result.failure(MissingAiCredentialException())
        }
        if (candidateEpisodes.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Não foram encontrados episódios reais para este pedido."))
        }

        val limitedEpisodes = candidateEpisodes.distinctBy { it.id }.take(32)
        val limitedShows = candidateShows.distinctBy { it.feedUrl }.take(12)
        val validEpisodeIds = limitedEpisodes.map { it.id }.toSet()
        val validShowUrls = limitedShows.map { it.feedUrl }.toSet()

        val episodesCatalog = limitedEpisodes.joinToString("\n") { ep ->
            "ID=${ep.id} | Título=${ep.title.take(75)} | Programa=${ep.creatorName.take(36)} | Tema=${ep.topic.take(24)} | Idioma=${ep.language} | Desc=${ep.description.replace('\n', ' ').take(80)}"
        }
        val showsCatalog = limitedShows.joinToString("\n") { ch ->
            "FEED=${ch.feedUrl} | Programa=${ch.title.take(55)} | Cat=${ch.category.take(24)} | Idioma=${ch.language}"
        }

        val effectiveGoal = prompt.trim().ifBlank { "Destaques atuais e variados de podcasts" }
        val aiPrompt = """
            Pedido do utilizador para playlist Magic Mix: "$effectiveGoal"

            Regras obrigatórias:
            1. Seleciona até 10 `episodeIds` EXATOS da lista de episódios reais abaixo (nunca inventes IDs).
            2. Seleciona até 4 `showFeedUrls` EXATOS da lista de programas reais abaixo (nunca inventes URLs).
            3. Cria `mixTitle` em Português (máximo 5 palavras).
            Devolve APENAS JSON válido:
            {"mixTitle":"...","episodeIds":["..."],"showFeedUrls":["..."]}

            Programas Apple encontrados:
            ${showsCatalog.ifBlank { "(nenhum)" }}

            Episódios reais disponíveis:
            $episodesCatalog
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = aiPrompt)))),
            generationConfig = GeminiGenerationConfig(temperature = 0.25f, maxOutputTokens = 700)
        )

        return@withContext try {
            val response = GeminiClient.executeWithUserCredential(request)
            val cleaned = GeminiClient.stripMarkdownJsonFences(GeminiClient.extractText(response).orEmpty())
            val parsed = runCatching {
                moshi.adapter(GeminiCuratedMixJson::class.java).fromJson(cleaned)
            }.getOrNull()

            val selectedEpisodes = parsed?.episodeIds.orEmpty()
                .filter { it in validEpisodeIds }
                .distinct()
                .take(10)
            val selectedShows = parsed?.showFeedUrls.orEmpty()
                .filter { it in validShowUrls }
                .distinct()
                .take(4)

            if (selectedEpisodes.isNotEmpty()) {
                Result.success(
                    GeminiCuratedMixResult(
                        title = parsed?.mixTitle?.takeIf { it.isNotBlank() }
                            ?: defaultMixTitle(prompt),
                        selectedEpisodeIds = selectedEpisodes,
                        selectedShowFeedUrls = selectedShows.ifEmpty {
                            limitedShows.take(4).map { it.feedUrl }
                        },
                        usedAi = true
                    )
                )
            } else {
                Result.failure(IllegalStateException("A IA não selecionou episódios válidos da pesquisa Apple."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(GeminiByokHelper.formatUserFriendlyError(t), t))
        }
    }

    suspend fun answerAssistantWithAppleCatalog(
        question: String,
        libraryContext: String,
        candidateEpisodes: List<PodcastEpisode>,
        candidateShows: List<PodcastChannel>
    ): Result<GeminiAssistantCatalogResult> = withContext(Dispatchers.IO) {
        if (!GeminiClient.isAiReady()) {
            return@withContext Result.failure(MissingAiCredentialException())
        }
        val cleanQuestion = question.trim()
        if (cleanQuestion.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Escreva uma pergunta ou pedido."))
        }

        val limitedEpisodes = candidateEpisodes.distinctBy { it.id }.take(20)
        val limitedShows = candidateShows.distinctBy { it.feedUrl }.take(10)
        val validEpisodeIds = limitedEpisodes.map { it.id }.toSet()
        val validShowUrls = limitedShows.map { it.feedUrl }.toSet()

        val showsBlock = limitedShows.joinToString("\n") { ch ->
            "FEED=${ch.feedUrl} | Programa=${ch.title.take(55)} | Cat=${ch.category.take(24)} | Idioma=${ch.language}"
        }
        val episodesBlock = limitedEpisodes.joinToString("\n") { ep ->
            "ID=${ep.id} | Título=${ep.title.take(75)} | Programa=${ep.creatorName.take(36)} | Idioma=${ep.language} | Duração=${ep.fullDuration}"
        }

        val prompt = """
            Pedido do utilizador: "$cleanQuestion"
            ${if (libraryContext.isNotBlank()) "Contexto da biblioteca local: $libraryContext\n" else ""}
            Com base EXCLUSIVAMENTE nos programas e episódios reais do diretório Apple Podcasts listados abaixo:
            1. Escreve `answer` em Português explicando por que estes podcasts/episódios respondem ao pedido (menciona apenas programas e episódios presentes na lista, nunca inventes URLs ou episódios).
            2. Escolhe até 4 `showFeedUrls` EXATOS da lista.
            3. Escolhe até 8 `episodeIds` EXATOS da lista.
            4. Define `suggestedMixTitle` (curto, em Português, até 5 palavras).
            Devolve APENAS JSON válido:
            {"answer":"...","suggestedMixTitle":"...","showFeedUrls":["..."],"episodeIds":["..."]}

            Programas Apple reais:
            ${showsBlock.ifBlank { "(nenhum)" }}

            Episódios Apple reais:
            ${episodesBlock.ifBlank { "(nenhum)" }}
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt)))),
            generationConfig = GeminiGenerationConfig(temperature = 0.45f, maxOutputTokens = 1024),
            systemInstruction = GeminiContent(
                parts = listOf(
                    GeminiPart(
                        text = "És o curador inteligente do LydraCast. Nunca inventas episódios, feeds RSS ou ficheiros de áudio; recomendas apenas itens reais fornecidos no contexto."
                    )
                )
            )
        )

        return@withContext try {
            val response = GeminiClient.executeWithUserCredential(request)
            val rawText = GeminiClient.extractText(response).orEmpty()
            if (rawText.isBlank()) {
                return@withContext Result.failure(IllegalStateException("O Gemini não devolveu conteúdo para este pedido."))
            }
            val cleaned = GeminiClient.stripMarkdownJsonFences(rawText)
            val parsed = runCatching {
                moshi.adapter(GeminiAssistantCatalogJson::class.java).fromJson(cleaned)
            }.getOrNull()

            val answerText = parsed?.answer?.takeIf { it.isNotBlank() } ?: rawText
            val pickedEpisodeIds = parsed?.episodeIds.orEmpty()
                .filter { it in validEpisodeIds }
                .distinct()
                .take(8)
                .ifEmpty { limitedEpisodes.take(6).map { it.id } }
            val pickedShowUrls = parsed?.showFeedUrls.orEmpty()
                .filter { it in validShowUrls }
                .distinct()
                .take(4)
                .ifEmpty { limitedShows.take(4).map { it.feedUrl } }

            Result.success(
                GeminiAssistantCatalogResult(
                    answer = answerText,
                    suggestedMixTitle = parsed?.suggestedMixTitle?.takeIf { it.isNotBlank() }
                        ?: defaultMixTitle(cleanQuestion),
                    selectedEpisodeIds = pickedEpisodeIds,
                    selectedShowFeedUrls = pickedShowUrls
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.failure(IllegalStateException(GeminiByokHelper.formatUserFriendlyError(t), t))
        }
    }

    internal fun defaultMixTitle(prompt: String): String {
        val clean = prompt.trim()
        return if (clean.isBlank()) "Magic Mix · Apple" else "Mix: ${clean.take(28)}"
    }
}
