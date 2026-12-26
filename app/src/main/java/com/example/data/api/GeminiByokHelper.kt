package com.example.data.api

import com.example.core.ai.UserAiCredentialStore
import com.example.data.database.PodcastEpisode
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException

@JsonClass(generateAdapter = true)
data class MagicMixAiPlan(
    @param:Json(name = "mixTitle") val mixTitle: String? = null,
    @param:Json(name = "episodeIds") val episodeIds: List<String> = emptyList()
)

data class MagicMixSelectionResult(
    val title: String,
    val selectedEpisodeIds: List<String>,
    val usedAi: Boolean
)

object GeminiByokHelper {

    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    suspend fun validateUserApiKey(rawKey: String): Result<String> = withContext(Dispatchers.IO) {
        val assessment = UserAiCredentialStore.assessApiKey(rawKey)
        if (!assessment.canTestAndSave) {
            val msg = if (assessment.classification == UserAiCredentialStore.ApiKeyFormatClassification.EMPTY) {
                "Nenhuma chave API foi introduzida."
            } else {
                "Chave demasiado curta ou formato inválido (mínimo 20 caracteres, sem espaços nem links)."
            }
            return@withContext Result.failure(IllegalArgumentException(msg))
        }
        val cleaned = assessment.normalizedKey
        val request = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = "Responde apenas: OK")))),
            generationConfig = GeminiGenerationConfig(temperature = 0.0f, maxOutputTokens = 16)
        )
        return@withContext try {
            val response = GeminiClient.executeWithUserCredential(
                request = request,
                models = GeminiClient.defaultModels,
                explicitKey = cleaned
            )
            val text = GeminiClient.extractText(response)
            if (!text.isNullOrBlank()) {
                Result.success("Chave Gemini validada com sucesso!")
            } else {
                Result.failure(IllegalStateException("Resposta vazia do serviço Gemini."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun askPodcastAssistant(
        question: String,
        libraryContext: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!GeminiClient.isAiReady()) {
            return@withContext Result.failure(MissingAiCredentialException())
        }
        val cleanQuestion = question.trim()
        if (cleanQuestion.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Escreva uma pergunta ou pedido."))
        }

        val contextBlock = if (libraryContext.isNotBlank()) {
            "\n\nContexto atual da biblioteca do utilizador:\n$libraryContext"
        } else {
            ""
        }

        val request = GeminiRequest(
            contents = listOf(
                GeminiContent(
                    parts = listOf(GeminiPart(text = "$cleanQuestion$contextBlock"))
                )
            ),
            generationConfig = GeminiGenerationConfig(temperature = 0.6f, maxOutputTokens = 1024),
            systemInstruction = GeminiContent(
                parts = listOf(
                    GeminiPart(
                        text = """
                        És o curador inteligente integrado no Magic Mix do LydraCast.
                        Ajuda o utilizador a descobrir podcasts, episódios, resumos temáticos, roteiros de audição e recomendações precisas em Português.
                        Responde de forma clara, estruturada, objetiva e sem mencionar chaves, servidores internos ou limites técnicos.
                        """.trimIndent()
                    )
                )
            )
        )

        return@withContext try {
            val response = GeminiClient.executeWithUserCredential(request)
            val text = GeminiClient.extractText(response)
            if (!text.isNullOrBlank()) {
                Result.success(text)
            } else {
                Result.failure(IllegalStateException("O Gemini não devolveu conteúdo para este pedido."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatUserFriendlyError(e)))
        }
    }

    suspend fun generateMagicMixSelection(
        prompt: String,
        candidates: List<PodcastEpisode>
    ): Result<MagicMixSelectionResult> = withContext(Dispatchers.IO) {
        if (!GeminiClient.isAiReady()) {
            return@withContext Result.failure(MissingAiCredentialException())
        }
        if (candidates.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("Não existem episódios carregados na biblioteca para gerar este Mix."))
        }

        val limitedCandidates = candidates.take(45)
        val catalogText = limitedCandidates.joinToString("\n") { ep ->
            "ID=${ep.id} | Título=${ep.title.take(80)} | Canal=${ep.creatorName.take(40)} | Tema=${ep.topic.take(30)} | Desc=${ep.description.replace('\n', ' ').take(90)}"
        }

        val aiPrompt = """
            Pedido do utilizador para playlist Magic Mix: "$prompt"

            Seleciona até 10 IDs exatos da lista abaixo que melhor respondem ao pedido e cria um título curto em português (máximo 5 palavras).
            Devolve APENAS um objeto JSON válido com a estrutura exata:
            {"mixTitle": "...", "episodeIds": ["id1", "id2"]}

            Episódios disponíveis:
            $catalogText
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = aiPrompt)))),
            generationConfig = GeminiGenerationConfig(temperature = 0.3f, maxOutputTokens = 512)
        )

        return@withContext try {
            val response = GeminiClient.executeWithUserCredential(request)
            val cleaned = GeminiClient.stripMarkdownJsonFences(GeminiClient.extractText(response).orEmpty())
            val adapter = moshi.adapter(MagicMixAiPlan::class.java)
            val plan = adapter.fromJson(cleaned)
            val validIds = limitedCandidates.map { it.id }.toSet()
            val selected = plan?.episodeIds.orEmpty().filter { it in validIds }.distinct().take(10)
            if (selected.isNotEmpty()) {
                Result.success(
                    MagicMixSelectionResult(
                        title = plan?.mixTitle?.takeIf { it.isNotBlank() } ?: "Mix: ${prompt.take(28)}",
                        selectedEpisodeIds = selected,
                        usedAi = true
                    )
                )
            } else {
                Result.failure(IllegalStateException("A IA não encontrou episódios correspondentes na biblioteca."))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(IllegalStateException(formatUserFriendlyError(e)))
        }
    }

    internal fun formatUserFriendlyError(error: Throwable): String {
        val knownSecret = GeminiClient.getCredentialStore()?.getUserApiKeyOrNull()
        val raw = when (error) {
            is MissingAiCredentialException -> error.message ?: "Nenhuma chave API Gemini pessoal configurada."
            is TimeoutCancellationException ->
                "O pedido de IA demorou demasiado a responder. Tente novamente."
            is HttpException -> when (error.code()) {
                400 -> "Pedido rejeitado pela API Gemini (HTTP 400). Verifica o formato da chave API."
                401, 403 -> "Chave API pessoal inválida ou sem permissão (HTTP ${error.code()})."
                429 -> "Quota da sua chave API atingida (HTTP 429). Aguarda alguns momentos."
                else -> "Erro do servidor Gemini (HTTP ${error.code()})."
            }
            is IOException -> "Sem ligação à internet ou tempo limite excedido ao contactar o Gemini."
            else -> error.localizedMessage ?: "Erro inesperado ao comunicar com o Gemini."
        }
        return UserAiCredentialStore.redactSecrets(raw, knownSecret)
    }
}
