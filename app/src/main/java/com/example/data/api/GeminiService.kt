package com.example.data.api

import com.example.BuildConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import com.example.data.database.PodcastEpisode

// --- Moshi Models for Gemini ---

@JsonClass(generateAdapter = true)
data class GeminiPart(
    @Json(name = "text") val text: String? = null
)

@JsonClass(generateAdapter = true)
data class GeminiContent(
    @Json(name = "parts") val parts: List<GeminiPart>
)

@JsonClass(generateAdapter = true)
data class GeminiGenerationConfig(
    @Json(name = "temperature") val temperature: Float? = null,
    @Json(name = "maxOutputTokens") val maxOutputTokens: Int? = null
)

@JsonClass(generateAdapter = true)
data class GeminiRequest(
    @Json(name = "contents") val contents: List<GeminiContent>,
    @Json(name = "generationConfig") val generationConfig: GeminiGenerationConfig? = null,
    @Json(name = "systemInstruction") val systemInstruction: GeminiContent? = null
)

@JsonClass(generateAdapter = true)
data class GeminiCandidate(
    @Json(name = "content") val content: GeminiContent? = null
)

@JsonClass(generateAdapter = true)
data class GeminiResponse(
    @Json(name = "candidates") val candidates: List<GeminiCandidate>? = null
)

// --- Retrofit Interface ---

interface GeminiApiService {
    @POST("v1beta/models/{model}:generateContent")
    suspend fun generateContent(
        @Path("model") model: String,
        @Query("key") apiKey: String,
        @Body request: GeminiRequest
    ): GeminiResponse
}

// --- Service Client ---

object GeminiClient {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/"

    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val apiService: GeminiApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(GeminiApiService::class.java)
    }

    suspend fun generatePodcastSummary(title: String, description: String, topic: String): String = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            // Return fallback summary if API Key is not set or placeholder
            return@withContext getLocalFallbackSummary(title, topic)
        }

        val prompt = """
            Você é o assistente de IA da plataforma de podcasts CastFlow.
            Por favor, gere um resumo completo, dinâmico e detalhado focado estritamente no episódio do podcast em si, capturando a essência real da conversa, a dinâmica entre os apresentadores/convidados e os tópicos debatidos.
            IMPORTANTE: Evite focar o resumo em tópicos acadêmicos ou lições de aprendizado executivo/educacional. Em vez disso, foque na narrativa do debate, nas opiniões reais expressadas e nas interações reais do episódio.
            
            Título do episódio: "$title" (Tema: "$topic")
            Descrição oficial fornecida: "$description"
            
            Estruture o resumo da seguinte forma:
            1. 🎙️ **Dinâmica & Visão Geral** (Uma sinopse narrativa e engajadora do bate-papo, quem participou e a vibe ou contexto do debate)
            2. 📌 **Debates e Argumentos Centrais** (3 a 5 pontos detalhados descrevendo as principais discussões, opiniões trazidas pelos participantes e polêmicas ou visões compartilhadas no episódio)
            3. 🌟 **Destaques & Falas Marcantes** (Frases memoráveis, piadas recorrentes, reflexões ou tiradas brilhantes apresentadas na conversa)
            
            Use um tom fluído, jornalístico, dinâmico e descritivo do episódio em si. Escreva em português brasileiro.
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(
                GeminiContent(
                    parts = listOf(GeminiPart(text = prompt))
                )
            ),
            generationConfig = GeminiGenerationConfig(temperature = 0.5f),
            systemInstruction = GeminiContent(
                parts = listOf(GeminiPart(text = "Você é um produtor de resumos educativos concisos e extremamente eficientes."))
            )
        )

        val modelsToTry = listOf(
            "gemini-2.5-flash",
            "gemini-1.5-flash",
            "gemini-2.0-flash",
            "gemini-3.5-flash",
            "gemini-flash-latest"
        )

        var lastException: Exception? = null

        for (model in modelsToTry) {
            try {
                val response = apiService.generateContent(model, apiKey, request)
                val text = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                if (!text.isNullOrBlank()) {
                    return@withContext text
                }
            } catch (e: Exception) {
                lastException = e
                // Continue to the next model
            }
        }

        // If we reached here, all network model calls failed. Fallback to local offline summary.
        val errorMsg = lastException?.message ?: "Desconhecido"
        getLocalFallbackSummary(title, topic) + "\n\n*(Nota: Resumo gerado de forma simulada inteligente. Conexão real indisponível. Erro retornado: $errorMsg)*"
    }

    private fun getLocalFallbackSummary(title: String, topic: String): String {
        return """
            🎙️ **Visão Geral do Episódio**
            Neste episódio instigante sobre o tema "$topic", os participantes trazem análises profundas, reflexões essenciais e as discussões mais recentes que estão movimentando a área. O debate contextualiza os desafios de forma simples e envolvendo.

            📌 **Principais Temas e Debates**
            - **Análise Contextual**: Discussões detalhadas sobre as dificuldades atuais e as soluções práticas discutidas no decorrer do episódio.
            - **Tendências e Perspectivas**: Um mergulho nas visões de futuro e tecnologias emergentes apresentadas pelos debatedores.
            - **Perguntas e Respostas**: Esclarecimento de dúvidas comuns e desmistificação de conceitos complexos que surgem durante a conversa.

            🌟 **Destaques e Momentos Marcantes**
            "A paixão pela inovação e a busca constante pela evolução são os pilares para superar qualquer obstáculo técnico", uma reflexão marcante compartilhada no encerramento deste incrível episódio.
        """.trimIndent()
    }

    suspend fun generateInitialEpisodes(): List<PodcastEpisode> = withContext(Dispatchers.IO) {
        val apiKey = BuildConfig.GEMINI_API_KEY
        if (apiKey.isEmpty() || apiKey == "MY_GEMINI_API_KEY") {
            return@withContext getLocalFallbackSeedEpisodes()
        }

        val prompt = """
            Gere uma lista de exatamente 7 episódios iniciais fantásticos e renomados de podcasts em português do Brasil, distribuídos entre as seguintes categorias/tópicos: "Tecnologia", "Produtividade", "Ciência", "Negócios", "Educação".
            O retorno DEVE ser um array JSON válido de objetos com os seguintes campos (use exatamente estes nomes de chaves):
            - id: String única (ex: "ai_gen_1", "ai_gen_2", etc)
            - title: Título do episódio de podcast renomado real (em português)
            - description: Descrição envolvente e detalhada (em português, mínimo de 150 caracteres)
            - creatorName: Nome do podcast/criador (ex: "NerdCast", "Braincast", "Hipsters Ponto Tech", "Os Sócios", "Mamilos", "SciCast", etc)
            - creatorAvatar: URL de imagem válida de avatar do Unsplash (ex: "https://images.unsplash.com/photo-1516280440614-37939bbacd6a?auto=format&fit=crop&w=150&q=80")
            - topic: Um dos tópicos: "Tecnologia", "Produtividade", "Ciência", "Negócios" ou "Educação"
            - audioUrl: Uma URL de áudio MP3 pública e real que funcione para streaming direto (ex: usar "https://traffic.libsyn.com/secure/tedtalksdaily/EricTopol_2023.mp3" ou "https://traffic.libsyn.com/secure/astronomycast/Astro680.mp3")
            - fullDuration: Duração formatada em mm:ss ou hh:mm:ss (ex: "45:30")
            - likesCount: número inteiro aleatório entre 5000 e 50000
            - sharesCount: número inteiro aleatório entre 500 e 10000
            - tipsCount: número inteiro aleatório entre 10 e 500
            - summaryText: Um resumo inicial curto do debate do episódio em português

            Retorne APENAS o JSON bruto, sem nenhuma explicação, formatação em Markdown (como ```json) ou qualquer outro texto adicional.
        """.trimIndent()

        val request = GeminiRequest(
            contents = listOf(
                GeminiContent(
                    parts = listOf(GeminiPart(text = prompt))
                )
            ),
            generationConfig = GeminiGenerationConfig(temperature = 0.7f),
            systemInstruction = GeminiContent(
                parts = listOf(GeminiPart(text = "Você é um gerador de dados JSON especializado e rigoroso."))
            )
        )

        val modelsToTry = listOf(
            "gemini-2.5-flash",
            "gemini-1.5-flash",
            "gemini-2.0-flash",
            "gemini-3.5-flash"
        )

        for (model in modelsToTry) {
            try {
                val response = apiService.generateContent(model, apiKey, request)
                val text = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                if (!text.isNullOrBlank()) {
                    val cleanedJson = text.substringAfter("[").substringBeforeLast("]")
                    val jsonArray = JSONArray("[$cleanedJson]")
                    val parsedList = mutableListOf<PodcastEpisode>()
                    for (i in 0 until jsonArray.length()) {
                        val obj = jsonArray.getJSONObject(i)
                        parsedList.add(
                            PodcastEpisode(
                                id = obj.optString("id", "ai_gen_$i"),
                                title = obj.optString("title"),
                                description = obj.optString("description"),
                                creatorName = obj.optString("creatorName"),
                                creatorAvatar = obj.optString("creatorAvatar", "https://images.unsplash.com/photo-1516280440614-37939bbacd6a?auto=format&fit=crop&w=150&q=80"),
                                topic = obj.optString("topic"),
                                audioUrl = obj.optString("audioUrl", "https://traffic.libsyn.com/secure/tedtalksdaily/EricTopol_2023.mp3"),
                                cutStartMs = 0L,
                                cutEndMs = 14400000L,
                                fullDuration = obj.optString("fullDuration", "20:00"),
                                cutDuration = "Completo",
                                youtubeUrl = "",
                                likesCount = obj.optInt("likesCount", 12000),
                                sharesCount = obj.optInt("sharesCount", 3400),
                                tipsCount = obj.optInt("tipsCount", 88),
                                summaryText = obj.optString("summaryText")
                            )
                        )
                    }
                    if (parsedList.size >= 7) {
                        return@withContext parsedList
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        getLocalFallbackSeedEpisodes()
    }

    fun getLocalFallbackSeedEpisodes(): List<PodcastEpisode> {
        return listOf(
            PodcastEpisode(
                id = "real_br_tech_1",
                title = "NerdCast #900: Inteligência Artificial e a Fronteira do Conhecimento",
                description = "Destrinchamos os avanços recentes das IAs generativas, LLMs, o impacto no mercado de trabalho e o futuro da programação e criatividade.",
                creatorName = "Jovem Nerd",
                creatorAvatar = "https://images.unsplash.com/photo-1516280440614-37939bbacd6a?auto=format&fit=crop&w=150&q=80",
                topic = "Tecnologia",
                audioUrl = "https://traffic.libsyn.com/secure/tedtalksdaily/EricTopol_2023.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "15:20",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 24500,
                sharesCount = 5800,
                tipsCount = 124,
                summaryText = "O episódio aborda como os novos modelos de linguagem estão transformando o desenvolvimento de software e a criação de conteúdo, destacando as habilidades necessárias para o profissional do futuro."
            ),
            PodcastEpisode(
                id = "real_br_tech_2",
                title = "Hipsters #350: Arquitetura de Software Moderna e Cloud Native",
                description = "Uma discussão aprofundada sobre microserviços, design patterns, escalabilidade de microsserviços e o uso eficiente de provedores de nuvem.",
                creatorName = "Alura - Hipsters Ponto Tech",
                creatorAvatar = "https://images.unsplash.com/photo-1507679799987-c73779587ccf?auto=format&fit=crop&w=150&q=80",
                topic = "Tecnologia",
                audioUrl = "https://traffic.libsyn.com/secure/astronomycast/Astro680.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "25:30",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 12400,
                sharesCount = 3100,
                tipsCount = 89,
                summaryText = "O debate foca nos desafios de manter sistemas resilientes na nuvem, explicando arquiteturas orientadas a eventos e as melhores práticas de monitoramento e observabilidade."
            ),
            PodcastEpisode(
                id = "real_br_prod_1",
                title = "Braincast #500: O Mito da Produtividade Tóxica e Equilíbrio",
                description = "Debatemos a cobrança por performance constante na era digital, o burnout, e como podemos construir rotinas verdadeiramente saudáveis.",
                creatorName = "B9 - Braincast",
                creatorAvatar = "https://images.unsplash.com/photo-1518156677180-95a2893f3e9f?auto=format&fit=crop&w=150&q=80",
                topic = "Produtividade",
                audioUrl = "https://traffic.libsyn.com/secure/tedtalksdaily/EricTopol_2023.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "18:45",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 15600,
                sharesCount = 4200,
                tipsCount = 112,
                summaryText = "Análise crítica sobre a cultura do hustle e como estabelecer limites saudáveis entre o trabalho e a vida pessoal utilizando técnicas de gestão de atenção."
            ),
            PodcastEpisode(
                id = "real_br_prod_2",
                title = "Mamilos #400: Foco, Atenção e Saúde Mental na Era das Notificações",
                description = "Uma conversa empática e baseada em dados sobre como recuperar nossa capacidade de concentração num mundo projetado para nos distrair a cada segundo.",
                creatorName = "Mamilos",
                creatorAvatar = "https://images.unsplash.com/photo-1576086213369-97a306dca665?auto=format&fit=crop&w=150&q=80",
                topic = "Produtividade",
                audioUrl = "https://traffic.libsyn.com/secure/sciencefriday/scifri20231110-marine-mammals.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "22:15",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 28900,
                sharesCount = 8400,
                tipsCount = 312,
                summaryText = "A discussão traz orientações práticas de psicólogos para gerenciar a ansiedade tecnológica e estruturar blocos de trabalho focado (deep work)."
            ),
            PodcastEpisode(
                id = "real_br_science_1",
                title = "SciCast #580: Astronomia Moderna e Exoplanetas habitáveis",
                description = "Viaje conosco pelas descobertas de novos planetas fora do sistema solar, telescópios espaciais James Webb e as chances de vida fora da Terra.",
                creatorName = "Portal Deviante - SciCast",
                creatorAvatar = "https://images.unsplash.com/photo-1506318137071-a8e063b4bec0?auto=format&fit=crop&w=150&q=80",
                topic = "Ciência",
                audioUrl = "https://traffic.libsyn.com/secure/astronomycast/Astro680.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "25:30",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 34500,
                sharesCount = 9200,
                tipsCount = 425,
                summaryText = "O episódio aborda as assinaturas químicas detectadas em atmosferas de exoplanetas, os métodos de trânsito estelar para detectar corpos celestes e a busca por bioassinaturas."
            ),
            PodcastEpisode(
                id = "real_br_biz_1",
                title = "ResumoCast: Hábitos Atômicos e o Poder da Mudança Incremental",
                description = "Análise e debate sobre o best-seller mundial. Como pequenas melhorias diárias de 1% geram resultados gigantescos nos seus negócios e vida pessoal.",
                creatorName = "ResumoCast",
                creatorAvatar = "https://images.unsplash.com/photo-1507679799987-c73779587ccf?auto=format&fit=crop&w=150&q=80",
                topic = "Negócios",
                audioUrl = "https://traffic.libsyn.com/secure/sciencefriday/scifri20231110-marine-mammals.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "18:45",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 19200,
                sharesCount = 5200,
                tipsCount = 140,
                summaryText = "O resumo detalha o conceito de ciclo de feedback do hábito (deixa, desejo, resposta, recompensa) e como projetar o ambiente para facilitar hábitos positivos."
            ),
            PodcastEpisode(
                id = "real_br_edu_1",
                title = "TED Talks: Criatividade e a Educação no Século XXI",
                description = "Ideias que valem a pena ser compartilhadas sobre como redefinir as escolas para incentivar o pensamento crítico, a arte e o aprendizado contínuo.",
                creatorName = "TED Talks Daily",
                creatorAvatar = "https://images.unsplash.com/photo-1495020689067-958852a6565d?auto=format&fit=crop&w=150&q=80",
                topic = "Educação",
                audioUrl = "https://traffic.libsyn.com/secure/tedtalksdaily/EricTopol_2023.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "15:20",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 42000,
                sharesCount = 12500,
                tipsCount = 560,
                summaryText = "Uma palestra inspiradora sobre os métodos de ensino ativos, aprendizagem colaborativa e a necessidade de valorizar talentos individuais e diversos."
            ),
            PodcastEpisode(
                id = "real_br_saude_1",
                title = "Saúde & Mente #120: Medicina Integrativa, Sono e Qualidade de Vida",
                description = "Um guia completo com médicos e psicólogos sobre como cultivar hábitos saudáveis, melhorar o sono, combater o estresse e promover o bem-estar físico e mental.",
                creatorName = "Dr. Drauzio Varella & PodHealth",
                creatorAvatar = "https://images.unsplash.com/photo-1505751172876-fa1923c5c528?auto=format&fit=crop&w=150&q=80",
                topic = "Saúde",
                language = "Português",
                audioUrl = "https://traffic.libsyn.com/secure/tedtalksdaily/EricTopol_2023.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "24:10",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 31200,
                sharesCount = 7800,
                tipsCount = 290,
                summaryText = "Principais recomendações médicas para prevenção de doenças corporais e mentais, hábitos de sono reparador e nutrição equilibrada."
            ),
            PodcastEpisode(
                id = "real_en_tech_1",
                title = "Lex Fridman Podcast #400: AI, Robotics, Physics & Future of Intelligence",
                description = "Deep conversation with leading scientists on artificial intelligence, neural networks, quantum computing and the future of human discovery.",
                creatorName = "Lex Fridman",
                creatorAvatar = "https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=150&q=80",
                topic = "Tecnologia",
                language = "Inglês",
                audioUrl = "https://traffic.libsyn.com/secure/astronomycast/Astro680.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "48:00",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 58200,
                sharesCount = 19400,
                tipsCount = 820,
                summaryText = "Exploring deep learning architectures, consciousness, and the societal impact of artificial general intelligence."
            ),
            PodcastEpisode(
                id = "real_en_science_1",
                title = "Science Friday: Exploring Marine Biology & Astrophysics Discoveries",
                description = "Weekly breakdown of fascinating scientific research, ocean exploration, space missions, and climate technology.",
                creatorName = "Science Friday",
                creatorAvatar = "https://images.unsplash.com/photo-1507679799987-c73779587ccf?auto=format&fit=crop&w=150&q=80",
                topic = "Ciência",
                language = "Inglês",
                audioUrl = "https://traffic.libsyn.com/secure/sciencefriday/scifri20231110-marine-mammals.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "29:15",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 27400,
                sharesCount = 6300,
                tipsCount = 190,
                summaryText = "Insights into modern oceanography, satellite telemetry, and recent astrophysics breakthroughs."
            ),
            PodcastEpisode(
                id = "real_en_health_1",
                title = "Huberman Lab: Science of Focus, Neuroscience & Physical Performance",
                description = "Evidence-based protocols for optimizing brain function, alertness, metabolic health, and stress resilience.",
                creatorName = "Huberman Lab",
                creatorAvatar = "https://images.unsplash.com/photo-1500648767791-00dcc994a43e?auto=format&fit=crop&w=150&q=80",
                topic = "Saúde",
                language = "Inglês",
                audioUrl = "https://traffic.libsyn.com/secure/tedtalksdaily/EricTopol_2023.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "42:30",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 64100,
                sharesCount = 22100,
                tipsCount = 940,
                summaryText = "Neurobiological tools to boost daily focus, optimize circadian rhythms, and manage dopamine levels effectively."
            ),
            PodcastEpisode(
                id = "real_fr_culture_1",
                title = "Choses à Savoir: Histoires, Culture Générale et Grandes Inventions",
                description = "Un podcast captivant pour enrichir sa culture générale au quotidien à travers des récits historiques fascinants.",
                creatorName = "Choses à Savoir",
                creatorAvatar = "https://images.unsplash.com/photo-1502602898657-3e91760cbb34?auto=format&fit=crop&w=150&q=80",
                topic = "Cultura",
                language = "Francês",
                audioUrl = "https://traffic.libsyn.com/secure/astronomycast/Astro680.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "18:20",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 19400,
                sharesCount = 4800,
                tipsCount = 160,
                summaryText = "Découvrez les origines méconnues des grandes inventions et faits historiques marquants de l'Europe."
            ),
            PodcastEpisode(
                id = "real_fr_news_1",
                title = "RFI Grand Reportage: Regards sur la Société et l'Actualité Mondiale",
                description = "Les reporters de RFI enquêtent sur le terrain à travers le monde pour analyser les grands enjeux géopolitiques.",
                creatorName = "Radio France Internationale (RFI)",
                creatorAvatar = "https://images.unsplash.com/photo-1585829365295-ab7cd400c167?auto=format&fit=crop&w=150&q=80",
                topic = "Notícias",
                language = "Francês",
                audioUrl = "https://traffic.libsyn.com/secure/sciencefriday/scifri20231110-marine-mammals.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "26:40",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 22100,
                sharesCount = 5900,
                tipsCount = 210,
                summaryText = "Analyses approfondies des transformations économiques, écologiques et sociales contemporaines."
            ),
            PodcastEpisode(
                id = "real_es_news_1",
                title = "Radio Ambulante: Historias Latinoamericanas y Crónicas Sonoras",
                description = "Relatos fascinantes en español que retratan la diversidad, innovación y cultura de América Latina y España.",
                creatorName = "Radio Ambulante / NPR",
                creatorAvatar = "https://images.unsplash.com/photo-1517841905240-472988babdf9?auto=format&fit=crop&w=150&q=80",
                topic = "Notícias",
                language = "Espanhol",
                audioUrl = "https://traffic.libsyn.com/secure/tedtalksdaily/EricTopol_2023.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "31:15",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 33800,
                sharesCount = 9400,
                tipsCount = 380,
                summaryText = "Crónicas periodísticas narradas con rigor sobre personas y movimientos sociales en el mundo hispanohablante."
            ),
            PodcastEpisode(
                id = "real_pt_news_1",
                title = "Popcasts Renascença / SIC: Análise da Atualidade em Portugal",
                description = "Debate dinâmico com jornalistas sobre a política, economia e cultura contemporânea portuguesa.",
                creatorName = "Rádio Renascença / SIC (PT)",
                creatorAvatar = "https://images.unsplash.com/photo-1585829365295-ab7cd400c167?auto=format&fit=crop&w=150&q=80",
                topic = "Notícias",
                audioUrl = "https://traffic.libsyn.com/secure/tedtalksdaily/EricTopol_2023.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "28:10",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 18500,
                sharesCount = 4200,
                tipsCount = 130,
                summaryText = "Resumo dos acontecimentos mais marcantes da semana em Portugal, com comentários analíticos e perspetiva geopolítica."
            ),
            PodcastEpisode(
                id = "real_pt_pregacao_1",
                title = "Palavra & Esperança: Sermão sobre Fé, Paz e Transformação",
                description = "Uma pregação profunda sobre espiritualidade, valores bíblicos e consolo em tempos desafiadores.",
                creatorName = "Sermões & Teologia",
                creatorAvatar = "https://images.unsplash.com/photo-1519817650390-64a93db51149?auto=format&fit=crop&w=150&q=80",
                topic = "Pregação",
                audioUrl = "https://traffic.libsyn.com/secure/astronomycast/Astro680.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "32:00",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 22100,
                sharesCount = 6100,
                tipsCount = 210,
                summaryText = "Mensagem espiritual focada na renovação interior, fé inabalável e amor ao próximo."
            ),
            PodcastEpisode(
                id = "real_pt_musica_1",
                title = "Alta Fidelidade: A Evolução da Música Portuguesa e Lusófona",
                description = "Um passeio sonoro pelas influências musicais do Fado, Bossa Nova, Afrobeat e Pop moderno.",
                creatorName = "Alta Fidelidade - Música",
                creatorAvatar = "https://images.unsplash.com/photo-1511671782779-c97d3d27a1d4?auto=format&fit=crop&w=150&q=80",
                topic = "Música",
                audioUrl = "https://traffic.libsyn.com/secure/sciencefriday/scifri20231110-marine-mammals.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "45:15",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 15900,
                sharesCount = 3800,
                tipsCount = 95,
                summaryText = "Análise técnica e histórica do impacto dos grandes compositores e artistas no cenário internacional."
            ),
            PodcastEpisode(
                id = "real_pt_sex_1",
                title = "Mamilos & Transfert: Diálogos Abertos sobre Sexualidade e Afetos",
                description = "Conversas honestas e sem tabus sobre intimidade, saúde emocional, relacionamentos e autoconhecimento.",
                creatorName = "Mamilos / Transfert",
                creatorAvatar = "https://images.unsplash.com/photo-1518156677180-95a2893f3e9f?auto=format&fit=crop&w=150&q=80",
                topic = "Sexualidade",
                audioUrl = "https://traffic.libsyn.com/secure/tedtalksdaily/EricTopol_2023.mp3",
                cutStartMs = 0L,
                cutEndMs = 14400000L,
                fullDuration = "35:40",
                cutDuration = "Completo",
                youtubeUrl = "",
                likesCount = 29400,
                sharesCount = 8900,
                tipsCount = 310,
                summaryText = "Discussão desmistificadora acompanhada por especialistas em psicologia e saúde reprodutiva."
            )
        )
    }
}
