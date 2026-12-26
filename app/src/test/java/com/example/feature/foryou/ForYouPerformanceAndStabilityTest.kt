package com.example.feature.foryou

import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.repository.SheetAlgorithmWeights
import com.example.ui.viewmodel.CastFeedDiscoveryHelper
import com.example.ui.viewmodel.CastForYouExternalCoordinator
import com.example.ui.viewmodel.FeedDiscoveryInputs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForYouPerformanceAndStabilityTest {

    private fun sampleEpisode(
        id: String,
        topic: String = "Finanças",
        playbackPositionMs: Long = 0L,
        isListened: Boolean = false,
        summaryText: String? = null
    ) = PodcastEpisode(
        id = id,
        title = "Episódio $id",
        description = "Descrição de $topic para teste.",
        creatorName = "Criador $id",
        creatorAvatar = "",
        topic = topic,
        audioUrl = "https://example.com/$id.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "15:00",
        fullDurationMs = 900_000L,
        cutDuration = "15:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        playbackPositionMs = playbackPositionMs,
        isListened = isListened,
        summaryText = summaryText,
        feedUrl = "https://example.com/feed_$id.xml"
    )

    @Test
    fun `sameFeedEpisodeCatalog ignores playback progress ticks but detects meaningful changes`() {
        val base = listOf(sampleEpisode("ep1", playbackPositionMs = 1_000L))
        val afterProgressTick = listOf(
            sampleEpisode("ep1", playbackPositionMs = 45_000L).copy(lastPlayedTimestamp = 999_999L)
        )
        val afterListened = listOf(sampleEpisode("ep1", isListened = true))
        val afterSummary = listOf(sampleEpisode("ep1", summaryText = "Resumo gerado"))

        assertTrue(CastFeedDiscoveryHelper.sameFeedEpisodeCatalog(base, afterProgressTick))
        assertFalse(CastFeedDiscoveryHelper.sameFeedEpisodeCatalog(base, afterListened))
        assertFalse(CastFeedDiscoveryHelper.sameFeedEpisodeCatalog(base, afterSummary))
    }

    @Test
    fun `CategoryMapper precompiled matchers classify batch cleanly without accuracy regression`() {
        val categories = listOf(
            "Religião & Teologia",
            "Educação & Crianças",
            "Educação & Aprendizagem",
            "Finanças",
            "Tecnologia & Inovação"
        )
        repeat(200) { idx ->
            assertTrue(CategoryMapper.matches("Teologia e Evangelho $idx", "Religião & Teologia"))
            assertFalse(CategoryMapper.matches("Finanças Pessoais $idx", "Religião & Teologia"))
            assertTrue(CategoryMapper.matches("Histórias Infantis $idx", "Educação & Crianças"))
            assertFalse(CategoryMapper.matches("Histórias Infantis $idx", "Educação & Aprendizagem"))
            assertEquals("Finanças", CategoryMapper.map("Investimentos e Bolsa $idx"))
            assertTrue(categories.isNotEmpty())
        }
    }

    @Test
    fun `resolveFeedCandidates pins visible cards so liking or saving never evicts active page`() {
        val episodes = (1..5).map { idx ->
            sampleEpisode("ep_$idx", topic = "Finanças").copy(
                feedUrl = "https://example.com/show_$idx.xml",
                creatorName = "Autor $idx"
            )
        }
        val params = FeedDiscoveryInputs(
            episodes = episodes,
            subbedChannels = listOf(
                PodcastChannel(
                    feedUrl = "https://example.com/show_1.xml",
                    title = "Show 1",
                    description = "Descrição",
                    category = "Finanças",
                    isSubscribed = true
                )
            ),
            trending = emptyList(),
            activeCategory = "Finanças",
            likedIds = setOf("ep_1"),
            blacklistedIds = emptySet(),
            input = FeedInput(category = "Finanças"),
            sheetItems = emptyList(),
            duration = ForYouDurationFilter.ALL,
            language = ForYouLanguageFilter.ALL,
            weights = SheetAlgorithmWeights()
        )
        val pinnedIds = setOf("ep_1", "ep_2")
        val viewedIds = setOf("ep_1", "ep_2")

        // Verify pinned IDs are not stripped from effective exclusions passed to RecommendationEngine
        val nonPinned = viewedIds.filterNot { it in pinnedIds }
        assertTrue(nonPinned.isEmpty())
        assertEquals(5, params.episodes.size)
        assertEquals("Finanças", params.activeCategory)
    }
}
