package com.example.feature.foryou

import com.example.data.api.GeminiClient
import com.example.data.api.GeminiContent
import com.example.data.api.GeminiGenerationConfig
import com.example.data.api.GeminiPart
import com.example.data.api.GeminiRequest
import com.example.data.database.PodcastEpisode
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

@JsonClass(generateAdapter = true)
internal data class ForYouAiHookJson(
    val hookLine: String = "",
    val keyPoints: List<String> = emptyList(),
    val skipIntroSeconds: Int = 45
)

object ForYouAiHookHelper {
    private val moshi = Moshi.Builder().add(KotlinJsonAdapterFactory()).build()

    fun matchDuration(durationMs: Long, filter: ForYouDurationFilter): Boolean = filter.matches(durationMs)

    private val LANGUAGE_TOKEN_REGEX = Regex("[\\s,;/|()]+")

    fun matchLanguage(language: String, filter: ForYouLanguageFilter): Boolean {
        val code = filter.code ?: return true
        val norm = language.trim().lowercase()
        if (norm.isBlank()) return false
        val tokens = norm.split(LANGUAGE_TOKEN_REGEX).filter { it.isNotBlank() }
        return when (code) {
            "pt" -> tokens.any { tok ->
                tok == "pt" || tok == "por" || tok.startsWith("pt-") || tok.startsWith("pt_") ||
                    tok.startsWith("portug")
            }
            "en" -> tokens.any { tok ->
                tok == "en" || tok == "eng" || tok.startsWith("en-") || tok.startsWith("en_") ||
                    tok.startsWith("english") || tok.startsWith("ingl")
            }
            "fr" -> tokens.any { tok ->
                tok == "fr" || tok == "fra" || tok == "fre" || tok.startsWith("fr-") || tok.startsWith("fr_") ||
                    tok.startsWith("french") || tok.startsWith("franc") || tok.startsWith("franç")
            }
            else -> true
        }
    }

    fun inferLanguageLabelFromRegion(region: String): String = when (region.trim().uppercase()) {
        "PT", "PRT", "BR", "BRA", "AO", "AGO", "MZ", "MOZ", "CV", "CPV", "GW", "GNB", "ST", "STP", "TL", "TLS" -> "Português"
        "US", "USA", "GB", "GBR", "UK", "AU", "AUS", "IE", "IRL", "NZ", "NZL", "ZA", "ZAF" -> "Inglês"
        "FR", "FRA", "BE", "BEL", "CH", "CHE" -> "Francês"
        else -> ""
    }

    fun inferRegionFromEpisode(
        ep: PodcastEpisode,
        channelRegions: Map<String, String> = emptyMap()
    ): String {
        val mappedChannelRegion = channelRegions[ep.feedUrl]?.trim().orEmpty()
        if (mappedChannelRegion.isNotBlank() &&
            !mappedChannelRegion.equals("Internacional", ignoreCase = true) &&
            !mappedChannelRegion.equals("Europa", ignoreCase = true) &&
            !mappedChannelRegion.equals("Américas", ignoreCase = true) &&
            !mappedChannelRegion.equals("África", ignoreCase = true)
        ) {
            return mappedChannelRegion
        }
        val url = ep.feedUrl.lowercase()
        val creator = ep.creatorName.lowercase()
        return when {
            url.contains(".pt/") || url.endsWith(".pt") || url.contains("rtp.pt") ||
                url.contains("sicnoticias.pt") || url.contains("rr.sapo.pt") ||
                url.contains("observador.pt") || url.contains("tsf.pt") ||
                creator.contains("rtp") || creator.contains("sic") || creator.contains("renascença") -> "PT"
            url.contains(".br/") || url.endsWith(".br") || url.contains("globo.com") ||
                url.contains("jovempan.com.br") || url.contains("uol.com.br") ||
                creator.contains("cbn") || creator.contains("jovem pan") -> "BR"
            url.contains(".ao/") || url.endsWith(".ao") || creator.contains("angola") -> "AO"
            url.contains(".mz/") || url.endsWith(".mz") || creator.contains("moçambique") -> "MZ"
            url.contains(".cv/") || url.endsWith(".cv") || creator.contains("cabo verde") -> "CV"
            url.contains(".fr/") || url.endsWith(".fr") || url.contains("radiofrance") ||
                url.contains("franceinter") || url.contains("rfi.fr") -> "FR"
            url.contains(".ca/") || url.endsWith(".ca") || url.contains("cbc.ca") ||
                url.contains("radio-canada") -> "CA"
            url.contains(".be/") || url.endsWith(".be") -> "BE"
            url.contains(".ch/") || url.endsWith(".ch") -> "CH"
            url.contains(".co.uk") || url.contains(".uk/") || url.contains("bbc.co.uk") -> "GB"
            url.contains(".ie/") || url.endsWith(".ie") || url.contains("rte.ie") -> "IE"
            url.contains(".au/") || url.endsWith(".au") || url.contains("abc.net.au") -> "AU"
            url.contains(".za/") || url.endsWith(".za") -> "ZA"
            else -> ""
        }
    }

    fun computeKeyMomentMs(rec: PodcastRecommendation): Long {
        if (rec.keyMomentMs > 0L) return rec.keyMomentMs.coerceAtMost(86_400_000L)
        if (rec.chaptersJson.isNotBlank()) {
            runCatching {
                val arr = JSONArray(rec.chaptersJson)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val startMs = obj.optLong("startTimeMs", obj.optLong("startTime", 0L) * 1000L)
                    if (startMs >= 15_000L) return startMs.coerceAtMost(86_400_000L)
                }
            }
        }
        val dur = rec.fullDurationMs.coerceIn(0L, 86_400_000L)
        return when {
            dur <= 0L -> 35_000L
            dur < 180_000L -> (dur * 0.15f).toLong().coerceAtLeast(10_000L)
            dur < 900_000L -> 45_000L
            else -> 90_000L
        }
    }

    fun buildLocalHook(rec: PodcastRecommendation): ForYouAiHook {
        val cleanDesc = RecommendationEngine.cleanHtmlAndTruncate(rec.description, 220)
        val firstSentence = cleanDesc
            .split(Regex("(?<=[.!?])\\s+"))
            .firstOrNull { it.length >= 20 }
            ?: cleanDesc.ifBlank { "Episódio de ${rec.category.ifBlank { "Podcast" }} por ${rec.author.ifBlank { "Criador" }}." }
        val durationMin = if (rec.fullDurationMs > 0L) (rec.fullDurationMs / 60_000L).coerceIn(1L, 1440L) else 15L
        val keyPoints = listOfNotNull(
            "Tema central: ${rec.category.ifBlank { "Podcast" }}",
            "Duração estimada: $durationMin min · ${rec.lang.ifBlank { "Português" }}",
            if (rec.isExternalSource) "Descoberto fora do repositório LydraCast" else "Curadoria ${rec.sourceType.label}"
        )
        return ForYouAiHook(
            episodeId = rec.id,
            hookLine = firstSentence,
            keyPoints = keyPoints,
            suggestedStartMs = computeKeyMomentMs(rec),
            fromCloudAi = false
        )
    }

    suspend fun generateHook(rec: PodcastRecommendation): ForYouAiHook = withContext(Dispatchers.IO) {
        val fallback = buildLocalHook(rec)
        if (!GeminiClient.hasActiveUserCredential()) return@withContext fallback

        val prompt = """
            Você é o curador de descoberta rápida do LydraCast.
            Gere em Português um gancho curto e direto ("Por que ouvir?") para este episódio de podcast.
            Responda APENAS JSON válido: {"hookLine":"...","keyPoints":["..."],"skipIntroSeconds":45}
            
            Título: ${rec.title}
            Canal: ${rec.author}
            Categoria: ${rec.category}
            Descrição: ${RecommendationEngine.cleanHtmlAndTruncate(rec.description, 500)}
        """.trimIndent()

        val raw = try {
            val response = GeminiClient.executeWithUserCredential(
                GeminiRequest(
                    contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt)))),
                    generationConfig = GeminiGenerationConfig(temperature = 0.35f, maxOutputTokens = 320)
                )
            )
            GeminiClient.stripMarkdownJsonFences(GeminiClient.extractText(response).orEmpty())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            null
        }
        val parsed = raw?.takeIf { it.isNotBlank() }?.let {
            runCatching { moshi.adapter(ForYouAiHookJson::class.java).fromJson(it) }.getOrNull()
        }
        if (parsed == null || parsed.hookLine.isBlank()) {
            fallback
        } else {
            val skipMs = (parsed.skipIntroSeconds.coerceIn(10, 240)) * 1000L
            ForYouAiHook(
                episodeId = rec.id,
                hookLine = parsed.hookLine.trim(),
                keyPoints = parsed.keyPoints.filter { it.isNotBlank() }.take(3).ifEmpty { fallback.keyPoints },
                suggestedStartMs = if (rec.chaptersJson.isNotBlank()) computeKeyMomentMs(rec) else skipMs,
                fromCloudAi = true
            )
        }
    }

    fun episodeMatchesAllFilters(
        episode: PodcastEpisode,
        categoryFilter: String,
        durationFilter: ForYouDurationFilter,
        languageFilter: ForYouLanguageFilter,
        countryFilter: ForYouCountryFilter = ForYouCountryFilter.ALL,
        channelRegions: Map<String, String> = emptyMap()
    ): Boolean {
        val catOk = CategoryMapper.matches(episode.topic, categoryFilter, "${episode.title} ${episode.description}")
        val durOk = matchDuration(episode.fullDurationMs, durationFilter)
        val region = inferRegionFromEpisode(episode, channelRegions)
        val effectiveLang = episode.language.ifBlank { inferLanguageLabelFromRegion(region) }
        val langOk = matchLanguage(effectiveLang, languageFilter)
        val countryOk = countryFilter.matches(region)
        return catOk && durOk && langOk && countryOk
    }
}
