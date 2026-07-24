package com.example.ui.viewmodel

import com.example.data.database.PodcastEpisode
import com.example.data.api.ApplePodcastClient
import kotlin.random.Random

data class PodcastRecommendation(
    val id: Long,
    val title: String,
    val author: String,
    val category: String,
    val theme: String,
    val lang: String,
    val region: String,
    val audio: String
)

data class FeedInput(
    val category: String? = null,
    val theme: String? = null,
    val excludedIds: List<String> = emptyList(),
    val language: String? = null,
    val region: String? = null
)

object RecommendationEngine {

    suspend fun getRecommendations(
        input: FeedInput,
        allEpisodes: List<PodcastEpisode>
    ): List<PodcastRecommendation> {
        // 1. Try API first as primary source
        val searchTerm = input.theme ?: input.category ?: "podcast"
        val apiResults = try {
            ApplePodcastClient.apiService.searchPodcasts(searchTerm)
                .results.map { applePodcast ->
                    PodcastRecommendation(
                        id = applePodcast.trackId,
                        title = applePodcast.trackName,
                        author = applePodcast.artistName,
                        category = input.category ?: "Geral",
                        theme = input.theme ?: "Geral",
                        lang = input.language ?: "PT",
                        region = input.region ?: "BR",
                        audio = applePodcast.previewUrl ?: ""
                    )
                }
        } catch (e: Exception) {
            emptyList<PodcastRecommendation>()
        }

        // 2. Fetch local episodes as secondary/supplementary source
        val localEpisodes = allEpisodes.filter { episode ->
            !input.excludedIds.contains(episode.id.toString())
        }.map { episode ->
            PodcastRecommendation(
                id = episode.id.hashCode().toLong().let { if (it < 0) -it else it },
                title = episode.title,
                author = episode.creatorName,
                category = input.category ?: "Geral",
                theme = input.theme ?: "Geral",
                lang = input.language ?: "PT",
                region = input.region ?: "BR",
                audio = episode.audioUrl
            )
        }

        // 3. Combine and limit to exactly 10, giving priority to API results
        return (apiResults + localEpisodes)
            .distinctBy { it.id }
            .take(10)
    }
}
