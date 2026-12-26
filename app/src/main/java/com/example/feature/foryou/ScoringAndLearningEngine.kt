package com.example.feature.foryou

import com.example.data.repository.AlgorithmConfigManager
import com.example.data.repository.SheetAlgorithmWeights
import java.util.Calendar
import kotlin.math.ln

object ScoringEngine {

    fun authorityScore(feedUrl: String?, authorName: String?): Float {
        val url = feedUrl?.lowercase() ?: ""
        return if (url.isNotBlank()) 0.3f else 0.1f
    }

    fun freshnessScore(
        pubDateMs: Long,
        isNewsCategory: Boolean,
        weights: SheetAlgorithmWeights = AlgorithmConfigManager.currentWeights
    ): Float {
        if (pubDateMs <= 0L) return 0.5f
        val ageMs = System.currentTimeMillis() - pubDateMs
        if (ageMs <= 0) return 1.0f
        val ageHours = ageMs / (1000.0 * 60 * 60)
        val decay = if (isNewsCategory) weights.newsDecayRate.toDouble() else 0.015
        val raw = (1.0 / (1.0 + decay * ageHours)).toFloat()
        return raw.coerceIn(0.05f, 1.0f)
    }

    fun affinityScore(
        category: String,
        feedUrl: String?,
        episodeId: String,
        profile: UserBehaviorProfile
    ): Float {
        val catWeight = profile.categoryWeights[category] ?: 0.5f
        val authorWeight = profile.authorWeights[feedUrl ?: ""] ?: 0.5f
        val liked = if (profile.likedEpisodeIds.contains(episodeId)) 0.3f else 0f
        val completed = if (profile.completedEpisodeIds.contains(episodeId)) -0.5f else 0f
        val skipped = if (profile.skippedEpisodeIds.contains(episodeId)) -0.8f else 0f
        return (catWeight * 0.5f + authorWeight * 0.3f + liked + completed + skipped)
            .coerceIn(-1f, 1f)
    }

    fun engagementScore(feedUrl: String?, profile: UserBehaviorProfile): Float {
        val plays = profile.playCount[feedUrl ?: ""] ?: 0
        return (ln((plays + 1).toDouble()) / ln(20.0)).toFloat().coerceIn(0f, 1f)
    }

    fun contextualBoost(
        category: String,
        weights: SheetAlgorithmWeights = AlgorithmConfigManager.currentWeights
    ): Float {
        if (!weights.contextualBoostActive) return 0f
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when {
            hour in 5..9 && category in listOf(
                "Notícias & Atualidades", "Negócios & Empreendedorismo"
            ) -> 0.2f
            hour in 10..17 && category in listOf(
                "Tecnologia & Inovação", "Educação & Ciência", "Sociedade & Cultura"
            ) -> 0.15f
            hour in 18..22 && category in listOf(
                "Comédia & Humor", "True Crime & Mistério", "Música & Entretenimento",
                "Religião & Espiritualidade"
            ) -> 0.2f
            else -> 0f
        }
    }

    fun fatiguePenalty(
        category: String,
        recentCategories: List<String>,
        weights: SheetAlgorithmWeights = AlgorithmConfigManager.currentWeights
    ): Float {
        if (!weights.fatigueActive) return 0f
        val count = recentCategories.takeLast(10).count { it == category }
        val basePenalty = weights.fatiguePenalty.coerceIn(-1f, 0f)
        return when {
            count >= 4 -> (basePenalty * 2f).coerceIn(-1f, 0f)
            count >= 2 -> basePenalty
            else -> 0f
        }
    }

    fun computeScore(
        feedUrl: String?,
        authorName: String?,
        category: String,
        episodeId: String,
        pubDateMs: Long,
        profile: UserBehaviorProfile,
        recentCategories: List<String>,
        isSubscribed: Boolean,
        weights: SheetAlgorithmWeights = AlgorithmConfigManager.currentWeights
    ): Pair<Float, ScoreBreakdown> {
        val isNews = category == "Notícias & Atualidades"
        val authority = authorityScore(feedUrl, authorName)
        val freshness = freshnessScore(pubDateMs, isNews, weights)
        val affinity = affinityScore(category, feedUrl, episodeId, profile)
        val engagement = engagementScore(feedUrl, profile)
        val contextual = contextualBoost(category, weights)
        val fatigue = fatiguePenalty(category, recentCategories, weights)
        val subBonus = if (isSubscribed) 0.25f else 0f

        val isNewUser = profile.sessionCount < 5
        val coldBoost = if (isNewUser) weights.coldStartBoost else 1.0f
        val affinityW = if (isNewUser) weights.affinityWeight * 0.4f else weights.affinityWeight
        val engagementW = if (isNewUser) weights.engagementWeight * 0.33f else weights.engagementWeight
        val authorityW = weights.authorityWeight * coldBoost
        val freshnessW = weights.freshnessWeight * coldBoost
        val contextualW = weights.contextualWeight

        val total = (
            authority * authorityW +
                freshness * freshnessW +
                affinity * affinityW +
                engagement * engagementW +
                contextual * contextualW +
                subBonus + fatigue
            ).coerceIn(0f, 1f)

        val breakdown = ScoreBreakdown(
            authority = authority,
            freshness = freshness,
            affinity = affinity,
            engagement = engagement,
            contextual = contextual,
            penaltyFatigue = fatigue
        )
        return total to breakdown
    }
}

object LearningEngine {

    private const val LEARNING_RATE = 0.1f
    private const val LIKE_BOOST = 0.3f
    private const val SKIP_PENALTY = 0.2f
    private const val COMPLETE_BOOST = 0.2f

    fun onEpisodeProgress(
        profile: UserBehaviorProfile,
        episodeId: String,
        category: String,
        feedUrl: String,
        completionRatio: Float
    ): UserBehaviorProfile {
        val newCompletions = profile.completionRates.toMutableMap()
        newCompletions[episodeId] = completionRatio

        val signal = when {
            completionRatio >= 0.85f -> COMPLETE_BOOST
            completionRatio <= 0.15f -> -SKIP_PENALTY
            else -> 0f
        }

        val newCatWeights = profile.categoryWeights.toMutableMap()
        val oldCatWeight = newCatWeights[category] ?: 0.5f
        newCatWeights[category] = (oldCatWeight + LEARNING_RATE * signal).coerceIn(0f, 1f)

        val newAuthorWeights = profile.authorWeights.toMutableMap()
        val oldAuthorWeight = newAuthorWeights[feedUrl] ?: 0.5f
        newAuthorWeights[feedUrl] = (oldAuthorWeight + LEARNING_RATE * signal).coerceIn(0f, 1f)

        val newPlayCount = profile.playCount.toMutableMap()
        newPlayCount[feedUrl] = (newPlayCount[feedUrl] ?: 0) + 1

        val newSkipped = if (completionRatio <= 0.15f) {
            profile.skippedEpisodeIds + episodeId
        } else profile.skippedEpisodeIds

        val newCompleted = if (completionRatio >= 0.85f) {
            profile.completedEpisodeIds + episodeId
        } else profile.completedEpisodeIds

        return profile.copy(
            completionRates = newCompletions,
            categoryWeights = newCatWeights,
            authorWeights = newAuthorWeights,
            playCount = newPlayCount,
            skippedEpisodeIds = newSkipped,
            completedEpisodeIds = newCompleted,
            lastActiveMs = System.currentTimeMillis()
        )
    }

    fun onLike(
        profile: UserBehaviorProfile,
        episodeId: String,
        category: String,
        feedUrl: String
    ): UserBehaviorProfile {
        val newCat = profile.categoryWeights.toMutableMap()
        newCat[category] = ((newCat[category] ?: 0.5f) + LIKE_BOOST).coerceIn(0f, 1f)

        val newAuth = profile.authorWeights.toMutableMap()
        newAuth[feedUrl] = ((newAuth[feedUrl] ?: 0.5f) + LIKE_BOOST).coerceIn(0f, 1f)

        return profile.copy(
            categoryWeights = newCat,
            authorWeights = newAuth,
            likedEpisodeIds = profile.likedEpisodeIds + episodeId
        )
    }

    fun onSubscribe(
        profile: UserBehaviorProfile,
        feedUrl: String,
        category: String
    ): UserBehaviorProfile {
        val newCat = profile.categoryWeights.toMutableMap()
        newCat[category] = ((newCat[category] ?: 0.5f) + 0.2f).coerceIn(0f, 1f)

        val newAuth = profile.authorWeights.toMutableMap()
        newAuth[feedUrl] = ((newAuth[feedUrl] ?: 0.5f) + 0.4f).coerceIn(0f, 1f)

        return profile.copy(
            categoryWeights = newCat,
            authorWeights = newAuth,
            sessionCount = profile.sessionCount + 1
        )
    }

    fun onDislike(
        profile: UserBehaviorProfile,
        feedUrl: String,
        category: String
    ): UserBehaviorProfile {
        val newCat = profile.categoryWeights.toMutableMap()
        newCat[category] = ((newCat[category] ?: 0.5f) - 0.3f).coerceIn(0f, 1f)

        val newAuth = profile.authorWeights.toMutableMap()
        newAuth[feedUrl] = ((newAuth[feedUrl] ?: 0.5f) - 0.5f).coerceIn(0f, 1f)

        return profile.copy(
            categoryWeights = newCat,
            authorWeights = newAuth
        )
    }
}
