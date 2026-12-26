package com.example.ui.viewmodel

import android.app.Application
import android.widget.Toast
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.feature.foryou.PodcastRecommendation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

internal object CastRecommendationPersistenceHelper {

    suspend fun toggleLike(
        repository: CastRepository,
        userPrefs: UserPreferencesRepository,
        rec: PodcastRecommendation,
        isCurrentlyLiked: Boolean
    ) {
        if (rec.id.isBlank()) return
        userPrefs.toggleLikedEpisode(rec.id)
        if (!isCurrentlyLiked) {
            val allEps = repository.allEpisodes.first()
            val existing = allEps.find { (rec.audio.isNotBlank() && it.audioUrl == rec.audio) || (it.title == rec.title && it.creatorName == rec.author) }
            if (existing != null) {
                repository.insertEpisode(existing.copy(isLiked = true))
                if (existing.id != rec.id) userPrefs.toggleLikedEpisode(existing.id)
            } else {
                repository.insertEpisode(rec.toEntity(descriptionFallback = "Recomendação curtida", isLiked = true))
            }
        }
    }

    suspend fun toggleSave(
        application: Application,
        repository: CastRepository,
        userPrefs: UserPreferencesRepository,
        rec: PodcastRecommendation,
        isCurrentlySaved: Boolean
    ) {
        if (rec.id.isBlank()) return
        userPrefs.toggleSavedEpisode(rec.id)
        if (!isCurrentlySaved) {
            val allEps = repository.allEpisodes.first()
            val existing = allEps.find { (rec.audio.isNotBlank() && it.audioUrl == rec.audio) || (it.title == rec.title && it.creatorName == rec.author) }
            if (existing != null) {
                repository.insertEpisode(existing.copy(isSavedForOffline = true))
                if (existing.id != rec.id) userPrefs.toggleSavedEpisode(existing.id)
            } else {
                repository.insertEpisode(rec.toEntity(descriptionFallback = "Recomendação salva", isSavedForOffline = true))
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(application, "Salvo na sua biblioteca!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun PodcastRecommendation.toEntity(
        descriptionFallback: String,
        isLiked: Boolean = false,
        isSavedForOffline: Boolean = false
    ): PodcastEpisode = PodcastEpisode(
        id = id,
        title = title.ifBlank { "Episódio" },
        description = description.ifBlank { descriptionFallback },
        creatorName = author.ifBlank { "Canal de Podcast" },
        creatorAvatar = imageUrl,
        topic = category.ifBlank { "Geral" },
        audioUrl = audio,
        feedUrl = feedUrl,
        youtubeUrl = youtubeUrl,
        fullDuration = "15:00",
        fullDurationMs = fullDurationMs.takeIf { it > 0L }?.coerceAtMost(86_400_000L) ?: 900_000L,
        cutDuration = "15:00",
        cutStartMs = 0,
        cutEndMs = 0,
        likesCount = if (isLiked) 1 else 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = summaryText,
        language = lang,
        isLiked = isLiked,
        isSavedForOffline = isSavedForOffline
    )

    fun filterFeedEpisodes(
        episodes: List<PodcastEpisode>,
        topics: Set<String>,
        languages: Set<String>,
        query: String,
        removedIds: Set<String>,
        loadedCount: Int
    ): List<PodcastEpisode> {
        var baseList = episodes.filter { !removedIds.contains(it.id) }
        if (topics.isNotEmpty()) {
            baseList = baseList.filter { ep ->
                topics.any { topic ->
                    val kw = topic.lowercase()
                    ep.topic.contains(kw, ignoreCase = true) ||
                        ep.title.contains(kw, ignoreCase = true) ||
                        ep.description.contains(kw, ignoreCase = true) ||
                        ep.creatorName.contains(kw, ignoreCase = true)
                }
            }
        }
        if (languages.isNotEmpty()) {
            baseList = baseList.filter { ep ->
                languages.any { selectedLang ->
                    when (selectedLang) {
                        "Português" -> ep.language.contains("portuguê", ignoreCase = true) || ep.language.equals("pt", ignoreCase = true) || ep.language.contains("portuguese", ignoreCase = true)
                        "Inglês" -> (ep.language.contains("inglê", ignoreCase = true) || ep.language.equals("en", ignoreCase = true) || ep.language.contains("english", ignoreCase = true)) && !ep.language.contains("espanho", ignoreCase = true) && !ep.language.equals("es", ignoreCase = true)
                        "Francês" -> ep.language.contains("francê", ignoreCase = true) || ep.language.equals("fr", ignoreCase = true) || ep.language.contains("french", ignoreCase = true)
                        "Espanhol" -> ep.language.contains("espanho", ignoreCase = true) || ep.language.equals("es", ignoreCase = true) || ep.language.contains("spanish", ignoreCase = true)
                        else -> ep.language.contains(selectedLang, ignoreCase = true)
                    }
                }
            }
        }
        if (query.isNotBlank() && !query.startsWith("http")) {
            baseList = baseList.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.description.contains(query, ignoreCase = true) ||
                    it.creatorName.contains(query, ignoreCase = true) ||
                    it.topic.contains(query, ignoreCase = true)
            }
        }
        return diversifyEpisodesByCreator(baseList).take(loadedCount.coerceAtLeast(1))
    }

    internal fun diversifyEpisodesByCreator(episodes: List<PodcastEpisode>): List<PodcastEpisode> {
        if (episodes.size <= 1) return episodes
        val grouped = episodes.groupBy { it.creatorName.lowercase().trim() }
            .mapValues { it.value.toMutableList() }
            .toSortedMap()
        val result = mutableListOf<PodcastEpisode>()
        var lastCreatorKey: String? = null
        while (grouped.isNotEmpty()) {
            val candidateKeys = grouped.keys.filter { it != lastCreatorKey }
            val chosenKey = if (candidateKeys.isNotEmpty()) {
                candidateKeys.maxByOrNull { grouped[it]?.size ?: 0 } ?: grouped.keys.first()
            } else {
                grouped.keys.first()
            }
            val queue = grouped[chosenKey]
            if (queue == null || queue.isEmpty()) {
                grouped.remove(chosenKey)
                continue
            }
            result.add(queue.removeAt(0))
            lastCreatorKey = chosenKey
            if (queue.isEmpty()) grouped.remove(chosenKey)
        }
        return result
    }
}
