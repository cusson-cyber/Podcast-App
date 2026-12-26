package com.example.feature.foryou

import com.example.data.api.AppleDirectorySearchDataSource
import com.example.data.api.AppleIdAndUrlHelper
import com.example.data.api.AppleMagicMixCatalogClient
import com.example.data.api.AppleMagicMixQueryPlanner
import com.example.data.api.ApplePodcastClient
import com.example.data.network.NetworkClient
import com.example.data.rss.RssParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

internal class ExternalForYouCategoryResolver(
    private val catalogClient: AppleMagicMixCatalogClient = AppleMagicMixCatalogClient(),
    private val rssParser: RssParser = RssParser(),
    private val httpClient: OkHttpClient = NetworkClient.okHttpClient,
    private val appleBaseUrlProvider: () -> String = { ApplePodcastClient.currentBaseUrl }
) {
    suspend fun resolveForCategory(
        category: String,
        languageFilter: ForYouLanguageFilter,
        countryFilter: ForYouCountryFilter = ForYouCountryFilter.ALL,
        durationFilter: ForYouDurationFilter,
        excludedIds: Set<String>,
        blacklistedShowIds: Set<String>,
        maxItems: Int = 12
    ): Result<List<PodcastRecommendation>> = withContext(Dispatchers.IO) {
        try {
            val spec = CategoryMapper.searchTermsForCategory(category)
            val queryBatches = buildQueryBatches(spec, languageFilter, countryFilter)
            val collected = mutableListOf<PodcastRecommendation>()

            coroutineScope {
                val directEpisodes = queryBatches.map { (term, country, langLabel) ->
                    async {
                        withTimeoutOrNull(7_000L) {
                            searchAppleEpisodes(term = term, country = country, langLabel = langLabel, category = category)
                        }.orEmpty()
                    }
                }.awaitAll().flatten()
                collected.addAll(directEpisodes)
            }

            if (collected.size < 4) {
                val primaryTerm = queryBatches.firstOrNull()?.first ?: category
                val targetCountries = when {
                    countryFilter != ForYouCountryFilter.ALL && countryFilter.code != null -> listOf(countryFilter.code!!)
                    else -> countriesForLanguage(languageFilter)
                }
                val plan = AppleMagicMixQueryPlanner.QueryPlan(
                    queries = queryBatches.map { it.first }.distinct().take(4),
                    countries = targetCountries,
                    topicTokens = (spec.ptTerms + spec.enTerms + spec.frTerms).flatMap { it.split(" ") }.filter { it.length >= 3 }.distinct().take(10),
                    languageTokens = when (languageFilter) {
                        ForYouLanguageFilter.PT -> listOf("português", "portuguese", "pt")
                        ForYouLanguageFilter.EN -> listOf("english", "inglês", "en")
                        ForYouLanguageFilter.FR -> listOf("français", "francês", "fr")
                        ForYouLanguageFilter.ALL -> emptyList()
                    },
                    targetLanguageLabel = if (languageFilter == ForYouLanguageFilter.ALL) "Qualquer" else languageFilter.label,
                    isBroadDiscovery = false
                )
                val discovery = try {
                    catalogClient.discoverForPlan(plan, maxEpisodes = 20, maxShows = 6)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                discovery?.episodes.orEmpty().forEach { ep ->
                    val safeAudio = AppleDirectorySearchDataSource.sanitizeHttpUrl(ep.audioUrl)
                    val safeTitle = ep.title.trim()
                    if (safeAudio.isNotBlank() &&
                        safeTitle.isNotBlank() &&
                        CategoryMapper.matches(ep.genre, category, "$safeTitle ${ep.showTitle} ${ep.description}")
                    ) {
                        val safeFeed = AppleDirectorySearchDataSource.sanitizeHttpUrl(ep.feedUrl).ifBlank {
                            if (ep.collectionId > 0L) "${AppleIdAndUrlHelper.APPLE_SHOW_PREFIX}${ep.collectionId}" else ""
                        }
                        val itemCat = if (spec.canonicalCategory.equals("Todos", ignoreCase = true)) {
                            CategoryMapper.map(ep.genre)
                        } else spec.canonicalCategory
                        collected.add(
                            PodcastRecommendation(
                                id = if (ep.trackId > 0L) "ext_ep_${ep.trackId}" else "ext_ep_${safeAudio.hashCode()}",
                                title = safeTitle,
                                author = ep.author.ifBlank { ep.showTitle }.ifBlank { "Catálogo Externo" },
                                category = itemCat,
                                theme = itemCat,
                                lang = inferLanguageLabel(ep.country, languageFilter),
                                region = ep.country.ifBlank { countryFilter.code ?: "PT" },
                                audio = safeAudio,
                                imageUrl = AppleDirectorySearchDataSource.sanitizeHttpUrl(ep.artworkUrl),
                                description = ep.description,
                                feedUrl = safeFeed,
                                score = ep.relevanceScore.toFloat().let { if (it.isFinite()) it.coerceAtLeast(0.5f) else 0.5f },
                                fullDurationMs = ep.durationMs.coerceIn(120_000L, 86_400_000L),
                                recommendationReason = "Fora do LydraCast · $itemCat",
                                sourceType = RecommendationSourceType.EXTERNAL_REPOSITORY,
                                isExternalSource = true,
                                collectionId = ep.collectionId
                            )
                        )
                    }
                }
            }

            val resolved = collected
                .asSequence()
                .filter { it.audio.isNotBlank() && it.title.isNotBlank() }
                .filter { it.id !in excludedIds && it.feedUrl !in blacklistedShowIds }
                .filter { CategoryMapper.matches(it.category, category, "${it.title} ${it.description}") }
                .filter { durationFilter.matches(it.fullDurationMs) }
                .filter { matchLanguage(it.lang, languageFilter) }
                .filter { countryFilter.matches(it.region) }
                .distinctBy { it.audio.substringBefore('?').trim().lowercase().ifBlank { it.id } }
                .distinctBy { "${it.title.trim().lowercase()}|${it.author.trim().lowercase()}" }
                .sortedWith(
                    compareByDescending<PodcastRecommendation> { rec ->
                        category == "Todos" ||
                            rec.category.equals(category, ignoreCase = true) ||
                            rec.theme.equals(category, ignoreCase = true)
                    }.thenByDescending { it.score }
                )
                .take(maxItems)
                .toList()
            Result.success(resolved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun buildQueryBatches(
        spec: CategorySearchSpec,
        languageFilter: ForYouLanguageFilter,
        countryFilter: ForYouCountryFilter
    ): List<Triple<String, String, String>> {
        val list = mutableListOf<Triple<String, String, String>>()
        val explicitCountryCode = countryFilter.code

        when (languageFilter) {
            ForYouLanguageFilter.PT -> {
                val c = explicitCountryCode ?: "PT"
                spec.ptTerms.take(2).forEach { list.add(Triple(it, c, "Português")) }
                if (explicitCountryCode == null) {
                    spec.ptTerms.take(2).forEach { list.add(Triple(it, "BR", "Português")) }
                }
            }
            ForYouLanguageFilter.EN -> {
                val c = explicitCountryCode ?: "US"
                spec.enTerms.take(2).forEach { list.add(Triple(it, c, "Inglês")) }
                if (explicitCountryCode == null) {
                    spec.enTerms.take(2).forEach { list.add(Triple(it, "GB", "Inglês")) }
                }
            }
            ForYouLanguageFilter.FR -> {
                val c = explicitCountryCode ?: "FR"
                spec.frTerms.take(2).forEach { list.add(Triple(it, c, "Francês")) }
                if (explicitCountryCode == null) {
                    spec.frTerms.take(1).forEach { list.add(Triple(it, "CA", "Francês")) }
                }
            }
            ForYouLanguageFilter.ALL -> {
                val c = explicitCountryCode ?: "PT"
                when (c) {
                    "CA" -> {
                        spec.enTerms.firstOrNull()?.let { list.add(Triple(it, "CA", "Inglês")) }
                        spec.frTerms.firstOrNull()?.let { list.add(Triple(it, "CA", "Francês")) }
                    }
                    "US", "GB", "AU", "IE", "ZA" -> {
                        spec.enTerms.take(2).forEach { list.add(Triple(it, c, "Inglês")) }
                    }
                    "FR", "BE", "CH" -> {
                        spec.frTerms.take(2).forEach { list.add(Triple(it, c, "Francês")) }
                    }
                    else -> {
                        spec.ptTerms.take(2).forEach { list.add(Triple(it, c, "Português")) }
                    }
                }
                if (explicitCountryCode == null) {
                    spec.ptTerms.firstOrNull()?.let { list.add(Triple(it, "BR", "Português")) }
                    spec.enTerms.firstOrNull()?.let { list.add(Triple(it, "US", "Inglês")) }
                    spec.frTerms.firstOrNull()?.let { list.add(Triple(it, "FR", "Francês")) }
                }
            }
        }
        return list.distinct().take(4)
    }

    private fun searchAppleEpisodes(
        term: String,
        country: String,
        langLabel: String,
        category: String
    ): List<PodcastRecommendation> {
        return try {
            if (term.isBlank()) return emptyList()
            val encoded = URLEncoder.encode(term.trim(), "UTF-8")
            val langParam = when (langLabel) {
                "Inglês" -> "en_us"
                "Francês" -> "fr_fr"
                else -> "pt_pt"
            }
            val base = appleBaseUrlProvider().trimEnd('/')
            val url = "$base/search?term=$encoded&media=podcast&entity=podcastEpisode&limit=15&country=$country&lang=$langParam"
            val req = Request.Builder().url(url).header("User-Agent", "LydraCast/1.0").build()
            val body = httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                resp.body?.string().orEmpty()
            }
            if (body.isBlank()) return emptyList()
            val results = JSONObject(body).optJSONArray("results") ?: return emptyList()
            val spec = CategoryMapper.searchTermsForCategory(category)
            val out = mutableListOf<PodcastRecommendation>()
            val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            val now = System.currentTimeMillis()

            for (i in 0 until results.length()) {
                val item = results.optJSONObject(i) ?: continue
                val rawAudio = item.optString("episodeUrl").ifBlank { item.optString("previewUrl") }
                val audio = AppleDirectorySearchDataSource.sanitizeHttpUrl(rawAudio)
                if (audio.isBlank()) continue
                val trackId = item.optLong("trackId", 0L)
                val collectionId = item.optLong("collectionId", 0L)
                val trackTitle = item.optString("trackName").trim()
                val showTitle = item.optString("collectionName").trim()
                val resolvedTitle = trackTitle.ifBlank { showTitle }
                if (resolvedTitle.isBlank()) continue
                val desc = RecommendationEngine.cleanHtmlAndTruncate(item.optString("description").ifBlank { showTitle }, 240)
                val genresArr = item.optJSONArray("genres")
                val primaryGenre = buildString {
                    for (g in 0 until (genresArr?.length() ?: 0)) {
                        val name = genresArr?.optJSONObject(g)?.optString("name").orEmpty()
                        if (name.isNotBlank()) append("$name ")
                    }
                    append(item.optString("primaryGenreName"))
                }.trim()
                if (!CategoryMapper.matches(primaryGenre, category, "$resolvedTitle $showTitle $desc")) continue

                val artwork = AppleDirectorySearchDataSource.sanitizeHttpUrl(item.optString("artworkUrl600"))
                    .ifBlank { AppleDirectorySearchDataSource.sanitizeHttpUrl(item.optString("artworkUrl160")) }
                    .ifBlank { AppleDirectorySearchDataSource.sanitizeHttpUrl(item.optString("artworkUrl100")) }
                val releaseMs = runCatching { iso.parse(item.optString("releaseDate"))?.time ?: 0L }.getOrDefault(0L)
                val freshness = if (releaseMs > 0L) (1f - ((now - releaseMs).coerceAtLeast(0L) / (60f * 86_400_000f))).coerceIn(0.1f, 1f) else 0.4f
                val durationMs = item.optLong("trackTimeMillis", 900_000L)
                    .takeIf { it > 0L }
                    ?.coerceIn(120_000L, 86_400_000L)
                    ?: 900_000L
                val cleanFeedUrl = AppleDirectorySearchDataSource.sanitizeHttpUrl(item.optString("feedUrl")).ifBlank {
                    if (collectionId > 0L) "${AppleIdAndUrlHelper.APPLE_SHOW_PREFIX}$collectionId" else ""
                }
                val itemCategory = if (spec.canonicalCategory.equals("Todos", ignoreCase = true)) {
                    CategoryMapper.map(primaryGenre)
                } else spec.canonicalCategory
                out.add(
                    PodcastRecommendation(
                        id = if (trackId > 0L) "ext_$trackId" else "ext_${audio.hashCode()}",
                        title = resolvedTitle,
                        author = item.optString("artistName").ifBlank { showTitle }.ifBlank { "Catálogo Externo" },
                        category = itemCategory,
                        theme = itemCategory,
                        lang = langLabel,
                        region = country,
                        audio = audio,
                        imageUrl = artwork,
                        description = desc,
                        feedUrl = cleanFeedUrl,
                        score = (0.55f + freshness * 0.3f).let { if (it.isFinite()) it else 0.65f },
                        fullDurationMs = durationMs,
                        recommendationReason = "Fora do LydraCast · $itemCategory",
                        sourceType = RecommendationSourceType.EXTERNAL_REPOSITORY,
                        isExternalSource = true,
                        collectionId = collectionId
                    )
                )
            }
            out
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun countriesForLanguage(filter: ForYouLanguageFilter): List<String> = when (filter) {
        ForYouLanguageFilter.PT -> listOf("PT", "BR")
        ForYouLanguageFilter.EN -> listOf("US", "GB", "CA")
        ForYouLanguageFilter.FR -> listOf("FR", "CA")
        ForYouLanguageFilter.ALL -> listOf("PT", "BR", "US", "GB", "FR", "CA")
    }

    private fun inferLanguageLabel(country: String, languageFilter: ForYouLanguageFilter): String = when (languageFilter) {
        ForYouLanguageFilter.PT -> "Português"
        ForYouLanguageFilter.EN -> "Inglês"
        ForYouLanguageFilter.FR -> "Francês"
        ForYouLanguageFilter.ALL -> ForYouAiHookHelper.inferLanguageLabelFromRegion(country)
    }

    internal fun matchLanguage(lang: String, filter: ForYouLanguageFilter): Boolean =
        ForYouAiHookHelper.matchLanguage(lang, filter)
}
