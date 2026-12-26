package com.example.data.api

import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MagicMixDynamicSuggestionsBuilderTest {

    private fun episode(
        id: String,
        title: String,
        creator: String,
        topic: String,
        lastPlayedMs: Long = 0L,
        isLiked: Boolean = false
    ) = PodcastEpisode(
        id = id,
        title = title,
        description = title,
        creatorName = creator,
        creatorAvatar = "",
        topic = topic,
        audioUrl = "https://cdn.example.com/$id.mp3",
        cutStartMs = 0L,
        cutEndMs = 300_000L,
        fullDuration = "10:00",
        fullDurationMs = 600_000L,
        cutDuration = "05:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null,
        lastPlayedTimestamp = lastPlayedMs,
        isLiked = isLiked
    )

    @Test
    fun `builds dynamic suggestions from listening history, taste, library, and Apple trending`() {
        val history = listOf(
            episode("h1", "IA Generativa", "Café Tech", "Inteligência Artificial", lastPlayedMs = 5_000L, isLiked = true),
            episode("h2", "LLMs em Produção", "Café Tech", "Inteligência Artificial", lastPlayedMs = 4_000L),
            episode("h3", "História de Lisboa", "Crónicas PT", "História", lastPlayedMs = 3_000L)
        )
        val subscribed = listOf(
            PodcastChannel(
                feedUrl = "https://feeds.example.com/ciencia.xml",
                title = "Ciência Aberta",
                description = "Podcast de ciência",
                imageUrl = "",
                category = "Astronomia",
                isSubscribed = true
            )
        )
        val trending = listOf(
            ApplePodcastResult(
                trackId = 101L,
                collectionName = "Observador Economia",
                trackName = "Observador Economia",
                artistName = "Rádio Observador",
                artworkUrl = null,
                feedUrl = "https://feeds.example.com/eco.xml",
                previewUrl = null,
                primaryGenreName = "Negócios"
            ),
            ApplePodcastResult(
                trackId = 102L,
                collectionName = "Cosmos Hoje",
                trackName = "Cosmos Hoje",
                artistName = "Astro Team",
                artworkUrl = null,
                feedUrl = "https://feeds.example.com/cosmos.xml",
                previewUrl = null,
                primaryGenreName = "Astronomia"
            )
        )

        val cards = MagicMixDynamicSuggestionsBuilder.buildSuggestions(
            DynamicSuggestionsInput(
                selectedTopics = setOf("Culinária"),
                selectedLanguages = setOf("Francês"),
                likedEpisodeIds = setOf("h1"),
                historyEpisodes = history,
                subscribedChannels = subscribed,
                allEpisodes = history,
                trendingApplePodcasts = trending
            )
        )

        assertTrue(cards.any { it.badge == "Mais ouvido" && it.title.contains("Café Tech") })
        assertTrue(cards.any { it.badge == "Seu gosto" && it.title.contains("Culinária") && it.title.contains("Francês") })
        assertTrue(cards.any { it.badge == "Na biblioteca" && it.title.contains("Ciência Aberta") })

        val trendingCards = cards.filter { it.badge == "Em alta Apple" }
        assertTrue(trendingCards.isNotEmpty())
        // Trending show matching user's library/taste ("Astronomia") should be prioritized first
        assertTrue(trendingCards.first().title.contains("Cosmos Hoje"))
        assertTrue(trendingCards.first().useAccentHighlight)

        // No duplicate titles
        assertEquals(cards.size, cards.map { it.title }.distinct().size)
    }

    @Test
    fun `falls back gracefully with discovery cards when user has no history or library yet`() {
        val cards = MagicMixDynamicSuggestionsBuilder.buildSuggestions(DynamicSuggestionsInput())
        assertTrue(cards.size >= 6)
        assertFalse(cards.any { it.badge == "Mais ouvido" })
    }
}
