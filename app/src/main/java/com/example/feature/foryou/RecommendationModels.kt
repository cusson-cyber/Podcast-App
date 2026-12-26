package com.example.feature.foryou

import kotlinx.serialization.Serializable

enum class RecommendationSourceType(val label: String) {
    LIBRARY("Biblioteca"),
    LYDRACAST_DISCOVER("LydraCast"),
    EXTERNAL_REPOSITORY("Fora do LydraCast")
}

enum class ForYouDurationFilter(val label: String, val minMs: Long, val maxMs: Long) {
    ALL("Qualquer", 0L, Long.MAX_VALUE),
    SHORT("Até 15m", 1L, 15L * 60_000L),
    MEDIUM("15–40m", 15L * 60_000L + 1L, 40L * 60_000L),
    LONG("40m+", 40L * 60_000L + 1L, Long.MAX_VALUE);

    fun matches(durationMs: Long): Boolean {
        if (this == ALL || durationMs <= 0L) return this == ALL
        return durationMs in minMs..maxMs
    }
}

enum class ForYouLanguageFilter(val label: String, val code: String?) {
    ALL("Todos", null),
    PT("PT", "pt"),
    EN("EN", "en"),
    FR("FR", "fr")
}

data class ForYouFeedOriginState(
    val activeCategory: String = "Todos",
    val isSearchingExternal: Boolean = false,
    val isUsingExternalCatalog: Boolean = false,
    val externalNoticeMessage: String? = null,
    val externalError: String? = null,
    val externalResultCount: Int = 0
)

data class ForYouAiHook(
    val episodeId: String,
    val hookLine: String,
    val keyPoints: List<String> = emptyList(),
    val suggestedStartMs: Long = 45_000L,
    val fromCloudAi: Boolean = false
)

data class PodcastRecommendation(
    val id: String,
    val title: String,
    val author: String,
    val category: String,
    val theme: String,
    val lang: String,
    val region: String,
    val audio: String,
    val imageUrl: String,
    val youtubeUrl: String = "",
    val description: String = "",
    val feedUrl: String = "",
    val score: Float = 0f,
    val scoreBreakdown: ScoreBreakdown = ScoreBreakdown(),
    val summaryText: String? = null,
    val fullDurationMs: Long = 0L,
    val transcriptUrl: String = "",
    val chaptersUrl: String = "",
    val chaptersJson: String = "",
    val recommendationReason: String = "",
    val sourceType: RecommendationSourceType = RecommendationSourceType.LYDRACAST_DISCOVER,
    val isExternalSource: Boolean = false,
    val keyMomentMs: Long = 0L,
    val collectionId: Long = 0L
)

data class ScoreBreakdown(
    val authority: Float = 0f,
    val freshness: Float = 0f,
    val affinity: Float = 0f,
    val engagement: Float = 0f,
    val diversity: Float = 0f,
    val contextual: Float = 0f,
    val penaltyFatigue: Float = 0f
)

enum class ForYouCountryFilter(
    val label: String,
    val code: String?,
    private val aliases: Set<String> = emptySet()
) {
    ALL("Todos", null),
    PT("Portugal", "PT", setOf("pt", "prt", "portugal")),
    BR("Brasil", "BR", setOf("br", "bra", "brasil", "brazil")),
    FR("França", "FR", setOf("fr", "fra", "franca", "france")),
    CA("Canadá", "CA", setOf("ca", "can", "canada")),
    US("Estados Unidos", "US", setOf("us", "usa", "eua", "estados unidos", "united states")),
    GB("Reino Unido", "GB", setOf("gb", "gbr", "uk", "reino unido", "united kingdom", "inglaterra", "england"));

    fun matches(recRegion: String): Boolean {
        if (this == ALL || code == null) return true
        val trimmed = recRegion.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.equals(code, ignoreCase = true)) return true
        val norm = java.text.Normalizer.normalize(trimmed, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase()
            .trim()
        return norm in aliases
    }
}

@Serializable
data class UserBehaviorProfile(
    val completionRates: Map<String, Float> = emptyMap(),
    val categoryWeights: Map<String, Float> = emptyMap(),
    val authorWeights: Map<String, Float> = emptyMap(),
    val skippedEpisodeIds: Set<String> = emptySet(),
    val likedEpisodeIds: Set<String> = emptySet(),
    val completedEpisodeIds: Set<String> = emptySet(),
    val playCount: Map<String, Int> = emptyMap(),
    val sessionCount: Int = 0,
    val lastActiveMs: Long = 0L
)

@Serializable
data class FeedInput(
    val category: String? = null,
    val theme: String? = null,
    val excludedIds: List<String> = emptyList(),
    val language: String? = null,
    val region: String? = null,
    val refreshKey: Long = 0L,
    val channelHistory: List<String> = emptyList(),
    val blacklistedShowIds: Set<String> = emptySet(),
    val userProfile: UserBehaviorProfile = UserBehaviorProfile(),
    val recentShows: List<String> = emptyList(),
    val recentAuthors: List<String> = emptyList()
)
