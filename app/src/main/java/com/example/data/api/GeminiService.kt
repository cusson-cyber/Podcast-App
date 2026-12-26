package com.example.data.api

import android.content.Context
import android.util.Base64
import com.example.core.ai.UserAiCredentialStore
import com.example.core.config.AppConfig
import com.example.data.database.PodcastEpisode
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

@JsonClass(generateAdapter = true)
data class GeminiInlineData(
    @param:Json(name = "mimeType") val mimeType: String,
    @param:Json(name = "data") val data: String
)

@JsonClass(generateAdapter = true)
data class GeminiPart(
    @param:Json(name = "text") val text: String? = null,
    @param:Json(name = "inlineData") val inlineData: GeminiInlineData? = null
)

@JsonClass(generateAdapter = true)
data class GeminiContent(
    @param:Json(name = "parts") val parts: List<GeminiPart>
)

@JsonClass(generateAdapter = true)
data class GeminiGenerationConfig(
    @param:Json(name = "temperature") val temperature: Float? = null,
    @param:Json(name = "maxOutputTokens") val maxOutputTokens: Int? = null
)

@JsonClass(generateAdapter = true)
data class GeminiRequest(
    @param:Json(name = "contents") val contents: List<GeminiContent>,
    @param:Json(name = "generationConfig") val generationConfig: GeminiGenerationConfig? = null,
    @param:Json(name = "systemInstruction") val systemInstruction: GeminiContent? = null
)

@JsonClass(generateAdapter = true)
data class GeminiCandidate(
    @param:Json(name = "content") val content: GeminiContent? = null
)

@JsonClass(generateAdapter = true)
data class GeminiResponse(
    @param:Json(name = "candidates") val candidates: List<GeminiCandidate>? = null
)

interface GeminiApiService {
    @POST("v1beta/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @Header("x-goog-api-key") apiKey: String,
        @Body request: GeminiRequest
    ): GeminiResponse
}

class MissingAiCredentialException : IllegalStateException(
    "Nenhuma chave API Gemini pessoal configurada. Adicione a sua chave em Definições."
)

typealias MissingUserApiKeyException = MissingAiCredentialException

object GeminiClient {
    internal val defaultModels = listOf(
        "gemini-2.5-flash",
        "gemini-flash-latest",
        "gemini-3.5-flash"
    )

    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .build()

    private val dynamicClient = DynamicRetrofitClient(
        serviceClass = GeminiApiService::class.java,
        externalUrlReader = { AppConfig.geminiBaseUrl },
        externalUrlWriter = { AppConfig.geminiBaseUrl = it },
        fallbackUrl = "https://generativelanguage.googleapis.com/",
        baseOkHttpClient = okHttpClient,
        converterFactory = MoshiConverterFactory.create(moshi)
    )

    @Volatile
    private var credentialStore: UserAiCredentialStore? = null

    fun init(context: Context) {
        credentialStore = UserAiCredentialStore.getInstance(context.applicationContext)
    }

    fun getCredentialStore(): UserAiCredentialStore? = credentialStore

    fun hasActiveUserCredential(context: Context? = null): Boolean {
        if (context != null && credentialStore == null) {
            init(context)
        }
        return !credentialStore?.getUserApiKeyOrNull().isNullOrBlank()
    }

    fun isAiReady(context: Context? = null): Boolean =
        hasActiveUserCredential(context)

    val currentBaseUrl: String
        get() {
            dynamicClient.getRetrofit()
            return dynamicClient.currentBaseUrl
        }

    fun setBaseUrl(url: String): Boolean = dynamicClient.setBaseUrl(url)

    internal fun currentRetrofitBaseUrl(): String = dynamicClient.getRetrofit().baseUrl().toString()

    val apiService: GeminiApiService
        get() = dynamicClient.getService()

    internal suspend fun executeWithUserCredential(
        request: GeminiRequest,
        models: List<String> = defaultModels,
        explicitKey: String? = null
    ): GeminiResponse {
        val apiKey = explicitKey?.trim()?.takeIf { it.isNotBlank() }
            ?: credentialStore?.getUserApiKeyOrNull()
            ?: throw MissingAiCredentialException()
        var lastError: Exception? = null
        for (model in models) {
            try {
                return apiService.generateContent(model, apiKey, request)
            } catch (e: retrofit2.HttpException) {
                lastError = e
                // Do not retry other models when key itself is rejected (400/401/403) or quota exhausted (429)
                if (e.code() == 400 || e.code() == 401 || e.code() == 403 || e.code() == 429) {
                    throw e
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val safeMsg = UserAiCredentialStore.redactSecrets(e.message, apiKey)
                lastError = IllegalStateException(safeMsg.ifBlank { "Falha de rede ao contactar a API Gemini." })
            }
        }
        throw lastError ?: IllegalStateException("Falha ao contactar a API Gemini.")
    }

    internal fun extractText(response: GeminiResponse): String? =
        response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text?.trim()

    internal fun stripMarkdownJsonFences(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("```")) return trimmed
        return trimmed
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
    }

    suspend fun generatePodcastRecommendations(
        userHistory: String,
        language: String,
        category: String? = null
    ): List<PodcastEpisode> = withContext(Dispatchers.IO) {
        if (!isAiReady()) {
            return@withContext emptyList()
        }

        val categoryPrompt = if (!category.isNullOrBlank() && category != "Todos" && category != "Geral") {
            "Gere uma lista de exatamente 5 podcasts reais sobre o tema específico: '$category'."
        } else {
            "Gere uma lista de exatamente 5 podcasts reais que estão em alta nos mercados: Portugal, Brasil, PALOP e Internacional."
        }

        val prompt = """
            $categoryPrompt
            Priorize criadores profissionais de mídia bem estabelecida (ex: RTP Play, SIC Notícias, Rádio Renascença, RFI em Português, BBC, CBN, Jovem Pan, NPR, France Inter).
            Idioma solicitado: $language (se for "Todas" ou "Português", priorize Português).
            Histórico recente do utilizador: ${userHistory.take(300)}

            Retorne APENAS um array JSON válido de objetos com os seguintes campos:
            - id: String única e estável (ex: "rec_cat_${category?.hashCode() ?: 0}_1")
            - channelId: String única do canal
            - title: Título real do episódio ou podcast
            - description: Breve descrição
            - creatorName: Nome da emissora/criador
            - creatorAvatar: URL válida de imagem HTTPS para a capa
            - topic: "${category ?: "Geral"}"
            - audioUrl: URL de áudio MP3 direta e funcional
            - fullDuration: Duração formatada (ex: "25:00")
            - likesCount: int
            - sharesCount: int
            - tipsCount: int
            - summaryText: Resumo informativo do episódio em 2 frases
            - region: String ("Portugal", "Brasil", "África" ou "América")

            NÃO adicione nenhuma introdução, explicação ou formatação Markdown. Apenas o JSON puro.
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt)))),
            generationConfig = GeminiGenerationConfig(temperature = 0.7f)
        )

        return@withContext try {
            val response = executeWithUserCredential(request)
            val raw = extractText(response).orEmpty()
            val cleaned = stripMarkdownJsonFences(raw)
            val listType = Types.newParameterizedType(List::class.java, PodcastEpisode::class.java)
            val adapter = moshi.adapter<List<PodcastEpisode>>(listType)
            adapter.fromJson(cleaned) ?: emptyList()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            emptyList()
        }
    }

    suspend fun generatePodcastSummary(title: String, description: String, topic: String): String = withContext(Dispatchers.IO) {
        if (!isAiReady()) {
            return@withContext getMissingCredentialSummaryMessage()
        }

        val prompt = """
            Você é o assistente de IA da plataforma de podcasts LydraCast.
            Gere um resumo completo, dinâmico e detalhado focado estritamente no episódio do podcast, capturando a essência real da conversa e os tópicos debatidos.

            Título do episódio: "$title" (Tema: "$topic")
            Descrição oficial fornecida: "$description"

            Estruture o resumo da seguinte forma:
            1. 🎙️ **Dinâmica & Visão Geral**
            2. 📌 **Debates e Argumentos Centrais**
            3. 🌟 **Destaques & Falas Marcantes**

            Use um tom fluído, jornalístico e descritivo. Escreva em português.
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt)))),
            generationConfig = GeminiGenerationConfig(temperature = 0.5f),
            systemInstruction = GeminiContent(
                parts = listOf(GeminiPart(text = "Você é um produtor de resumos educativos concisos e precisos."))
            )
        )

        return@withContext try {
            val response = executeWithUserCredential(request)
            val text = extractText(response)
            text?.takeIf { it.isNotBlank() } ?: getLocalFallbackSummary(title, topic)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            getLocalFallbackSummary(title, topic) + "\n\n*(Nota: Não foi possível contactar o serviço de IA neste momento.)*"
        }
    }

    suspend fun generateMicroSummary(description: String): String = withContext(Dispatchers.IO) {
        if (!isAiReady() || description.isBlank()) {
            return@withContext description.take(120)
        }

        val prompt = """
            Resuma a seguinte descrição de episódio em um micro-resumo atrativo de NO MÁXIMO 2 LINHAS (cerca de 20 palavras):
            "$description"

            Responda APENAS com o texto curto e nada mais.
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt)))),
            generationConfig = GeminiGenerationConfig(temperature = 0.4f, maxOutputTokens = 60)
        )

        return@withContext try {
            val response = executeWithUserCredential(request)
            val text = extractText(response)
            text?.takeIf { it.isNotBlank() } ?: description.take(120)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            description.take(120)
        }
    }

    suspend fun filterSpamAndSelectTop(episodes: List<PodcastEpisode>, category: String): List<PodcastEpisode> = withContext(Dispatchers.IO) {
        if (!isAiReady() || episodes.isEmpty()) {
            return@withContext episodes
        }

        val episodeSummaryList = episodes.joinToString("\n") { ep ->
            "ID: ${ep.id} | Titulo: ${ep.title} | Criador: ${ep.creatorName} | Desc: ${ep.description.take(100)}"
        }

        val prompt = """
            Analise os episódios abaixo e filtre feeds de teste, spams ou conteúdo sem relevância para a categoria '$category'.
            Devolva APENAS um array JSON de IDs das opções válidas (ex: ["id1", "id2"]).

            Listagem:
            $episodeSummaryList
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt)))),
            generationConfig = GeminiGenerationConfig(temperature = 0.2f)
        )

        return@withContext try {
            val response = executeWithUserCredential(request)
            val cleaned = stripMarkdownJsonFences(extractText(response).orEmpty())
            val listType = Types.newParameterizedType(List::class.java, String::class.java)
            val adapter = moshi.adapter<List<String>>(listType)
            val validIds = adapter.fromJson(cleaned) ?: emptyList()
            if (validIds.isNotEmpty()) {
                val filtered = episodes.filter { validIds.contains(it.id) }
                if (filtered.isNotEmpty()) return@withContext filtered
            }
            episodes
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            episodes
        }
    }

    suspend fun transcribeAudio(
        audioBytes: ByteArray,
        mimeType: String,
        title: String,
        creatorName: String,
        language: String,
        offsetSeconds: Long = 0L
    ): String? = withContext(Dispatchers.IO) {
        if (!hasActiveUserCredential() || audioBytes.isEmpty()) {
            return@withContext null
        }

        val h = offsetSeconds.coerceAtLeast(0L) / 3600L
        val m = (offsetSeconds.coerceAtLeast(0L) % 3600L) / 60L
        val s = offsetSeconds.coerceAtLeast(0L) % 60L
        val startLabel = if (h > 0L) String.format(java.util.Locale.US, "%02d:%02d:%02d", h, m, s)
        else String.format(java.util.Locale.US, "%02d:%02d", m, s)

        val base64Audio = Base64.encodeToString(audioBytes, Base64.NO_WRAP)
        val prompt = """
            Transcreve integral e literalmente o áudio deste segmento do podcast ("$title" de $creatorName, idioma esperado: $language).
            Este segmento começa aproximadamente em [$startLabel] do episódio completo.
            Regras obrigatórias:
            1. Transcreve TODAS as falas ouvidas do início ao fim deste segmento sem resumir ou omitir trechos.
            2. Nunca inventes falas ou conteúdo fictício.
            3. Formata cada frase/bloco com timestamp ABSOLUTO a partir de [$startLabel] no formato exato [MM:SS] ou [HH:MM:SS]:
               [$startLabel] (Locutor): Texto transcrito...
            4. Mantém o idioma original falado no áudio.
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(
                GeminiContent(
                    parts = listOf(
                        GeminiPart(inlineData = GeminiInlineData(mimeType = mimeType, data = base64Audio)),
                        GeminiPart(text = prompt)
                    )
                )
            ),
            generationConfig = GeminiGenerationConfig(temperature = 0.1f, maxOutputTokens = 8192)
        )

        return@withContext try {
            val response = executeWithUserCredential(request, models = listOf("gemini-2.5-flash", "gemini-flash-latest"))
            extractText(response)?.takeIf { it.isNotBlank() }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
    }

    private fun getMissingCredentialSummaryMessage(): String =
        "⚠️ Chave Gemini pessoal não configurada.\n\nPara ativar resumos por IA com a sua própria chave, adicione-a em Definições → Chave API Gemini."

    private fun getLocalFallbackSummary(title: String, topic: String): String {
        return """
            🎙️ **Visão Geral do Episódio**
            Em "$title" (tema: "$topic"), os participantes abordam os pontos centrais e perspetivas atuais sobre o assunto.

            📌 **Principais Temas e Debates**
            - Análise Contextual
            - Tendências e Perspectivas
            - Perguntas e Respostas

            🌟 **Destaques**
            Consulte a descrição oficial e capítulos para navegar diretamente pelos momentos principais.
        """.trimIndent()
    }
}
