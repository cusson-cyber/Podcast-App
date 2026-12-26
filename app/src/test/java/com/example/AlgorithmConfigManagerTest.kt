package com.example

import com.example.data.database.PodcastEpisode
import com.example.data.repository.AlgorithmConfigManager
import com.example.data.repository.SheetAlgorithmWeights
import com.example.feature.foryou.DiversityController
import com.example.feature.foryou.FeedInput
import com.example.feature.foryou.RecommendationEngine
import com.example.feature.foryou.ScoringEngine
import com.example.feature.foryou.UserBehaviorProfile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlgorithmConfigManagerTest {

    @Test
    fun `parseWeightsFromCsvDetailed parses all 11 parameters including TRUE and comma decimals`() {
        val csv = """
            param_key,param_value,tipo,descricao
            affinity_weight,0.35,Float,Peso da afinidade
            freshness_weight,"0,22",Float,Peso da novidade
            authority_weight,0.18,Float,Peso da autoridade
            engagement_weight,0.12,Float,Peso do engagement
            contextual_weight,0.13,Float,Peso contextual
            fatigue_penalty,-0.15,Float,Penalizacao por repeticao
            fatigue_active,FALSE,Boolean,Ativa ou desativa fadiga
            contextual_boost_active,VERDADEIRO,Boolean,Ativa ou desativa boost contextual
            news_decay_rate,0.12,Float,Taxa de decaimento
            cold_start_weight_boost,1.5,Float,Impulso inicial
            max_history_days,45,Int,Janela temporal
        """.trimIndent()

        val (weights, matchedCount) = AlgorithmConfigManager.parseWeightsFromCsvDetailed(csv)

        assertEquals(11, matchedCount)
        assertEquals(0.35f, weights.affinityWeight, 0.0001f)
        assertEquals(0.22f, weights.freshnessWeight, 0.0001f)
        assertEquals(0.18f, weights.authorityWeight, 0.0001f)
        assertEquals(0.12f, weights.engagementWeight, 0.0001f)
        assertEquals(0.13f, weights.contextualWeight, 0.0001f)
        assertEquals(-0.15f, weights.fatiguePenalty, 0.0001f)
        assertFalse(weights.fatigueActive)
        assertTrue(weights.contextualBoostActive)
        assertEquals(0.12f, weights.newsDecayRate, 0.0001f)
        assertEquals(1.5f, weights.coldStartBoost, 0.0001f)
        assertEquals(45, weights.maxHistoryDays)
    }

    @Test
    fun `parseWeightsFromCsvDetailed ignores catalog CSV without algorithm param keys`() {
        val catalogCsv = """
            id,categoryKey,categoryName,podcastName,author,sectionPlacement,rssUrl,imageUrl
            1,tech,Tecnologia,Show A,Autor A,destaques,https://example.com/rss.xml,https://example.com/img.png
        """.trimIndent()

        val defaults = SheetAlgorithmWeights()
        val (weights, matchedCount) = AlgorithmConfigManager.parseWeightsFromCsvDetailed(catalogCsv, defaults)

        assertEquals(0, matchedCount)
        assertEquals(defaults, weights)
    }

    @Test
    fun `ScoringEngine honors fatigueActive, fatiguePenalty, contextualBoostActive, newsDecayRate, and coldStartBoost`() {
        val recentCats = listOf("Tecnologia & Inovação", "Tecnologia & Inovação", "Tecnologia & Inovação")

        val activeWeights = SheetAlgorithmWeights(fatigueActive = true, fatiguePenalty = -0.18f)
        val disabledWeights = SheetAlgorithmWeights(fatigueActive = false, fatiguePenalty = -0.18f)

        assertEquals(-0.18f, ScoringEngine.fatiguePenalty("Tecnologia & Inovação", recentCats, activeWeights), 0.0001f)
        assertEquals(0f, ScoringEngine.fatiguePenalty("Tecnologia & Inovação", recentCats, disabledWeights), 0.0001f)

        val noContextWeights = SheetAlgorithmWeights(contextualBoostActive = false)
        assertEquals(0f, ScoringEngine.contextualBoost("Notícias & Atualidades", noContextWeights), 0.0001f)

        val now = System.currentTimeMillis()
        val tenHoursAgo = now - (10L * 60L * 60L * 1000L)
        val slowDecay = ScoringEngine.freshnessScore(tenHoursAgo, isNewsCategory = true, SheetAlgorithmWeights(newsDecayRate = 0.02f))
        val fastDecay = ScoringEngine.freshnessScore(tenHoursAgo, isNewsCategory = true, SheetAlgorithmWeights(newsDecayRate = 0.25f))
        assertTrue(slowDecay > fastDecay)

        val newUserProfile = UserBehaviorProfile(sessionCount = 0)
        val lowColdBoost = ScoringEngine.computeScore(
            feedUrl = "https://example.com/feed.xml",
            authorName = "Host",
            category = "Tecnologia & Inovação",
            episodeId = "ep-1",
            pubDateMs = now,
            profile = newUserProfile,
            recentCategories = emptyList(),
            isSubscribed = false,
            weights = SheetAlgorithmWeights(coldStartBoost = 1.0f, contextualBoostActive = false)
        ).first
        val highColdBoost = ScoringEngine.computeScore(
            feedUrl = "https://example.com/feed.xml",
            authorName = "Host",
            category = "Tecnologia & Inovação",
            episodeId = "ep-1",
            pubDateMs = now,
            profile = newUserProfile,
            recentCategories = emptyList(),
            isSubscribed = false,
            weights = SheetAlgorithmWeights(coldStartBoost = 1.8f, contextualBoostActive = false)
        ).first
        assertTrue(highColdBoost > lowColdBoost)
    }

    @Test
    fun `RecommendationEngine prioritizes episodes within maxHistoryDays when enough recent episodes exist`() = runBlocking {
        val now = System.currentTimeMillis()
        val recentMs = now - (2L * 86_400_000L)
        val oldMs = now - (60L * 86_400_000L)

        val episodes = (1..6).map { idx ->
            PodcastEpisode(
                id = "recent-$idx",
                title = "Episódio Recente $idx",
                description = "Descrição detalhada recente $idx",
                creatorName = "Autor $idx",
                creatorAvatar = "https://cdn.example.com/$idx.jpg",
                topic = "Technology",
                audioUrl = "https://cdn.example.com/$idx.mp3",
                cutStartMs = 0L,
                cutEndMs = 0L,
                fullDuration = "10:00",
                fullDurationMs = 600_000L,
                cutDuration = "10:00",
                youtubeUrl = "",
                likesCount = 0,
                sharesCount = 0,
                tipsCount = 0,
                summaryText = null,
                feedUrl = "https://cdn.example.com/feed-$idx.xml",
                pubDateMs = recentMs
            )
        } + PodcastEpisode(
            id = "old-1",
            title = "Episódio Antigo",
            description = "Descrição detalhada antiga",
            creatorName = "Autor Antigo",
            creatorAvatar = "https://cdn.example.com/old.jpg",
            topic = "News",
            audioUrl = "https://cdn.example.com/old.mp3",
            cutStartMs = 0L,
            cutEndMs = 0L,
            fullDuration = "10:00",
            fullDurationMs = 600_000L,
            cutDuration = "10:00",
            youtubeUrl = "",
            likesCount = 0,
            sharesCount = 0,
            tipsCount = 0,
            summaryText = null,
            feedUrl = "https://cdn.example.com/feed-old.xml",
            pubDateMs = oldMs
        )

        val (recs, _) = RecommendationEngine.getRecommendations(
            input = FeedInput(),
            allEpisodes = episodes,
            subscribedEpisodes = emptyList(),
            trendingPodcasts = emptyList(),
            weights = SheetAlgorithmWeights(maxHistoryDays = 30)
        )

        assertTrue(recs.isNotEmpty())
        assertFalse(recs.any { it.id == "old-1" })
    }

    private fun testEpisode(id: String, author: String, feedUrl: String, pubDateMs: Long): PodcastEpisode =
        PodcastEpisode(
            id = id,
            title = "Episódio $id",
            description = "Descrição completa do episódio $id",
            creatorName = author,
            creatorAvatar = "https://cdn.example.com/$id.jpg",
            topic = "Technology",
            audioUrl = "https://cdn.example.com/$id.mp3",
            cutStartMs = 0L,
            cutEndMs = 0L,
            fullDuration = "12:00",
            fullDurationMs = 720_000L,
            cutDuration = "12:00",
            youtubeUrl = "",
            likesCount = 0,
            sharesCount = 0,
            tipsCount = 0,
            summaryText = null,
            feedUrl = feedUrl,
            pubDateMs = pubDateMs
        )

    @Test
    fun `getRecommendations never places two consecutive episodes from the same show or author and respects cooldown`() = runBlocking {
        val now = System.currentTimeMillis()
        // Show A has the newest timestamps (highest score), followed by B, C, D, E
        val episodes = listOf(
            testEpisode("a1", "Show Alpha", "https://example.com/alpha.xml", now),
            testEpisode("a2", "Show Alpha", "https://example.com/alpha.xml", now - 1_000L),
            testEpisode("a3", "Show Alpha", "https://example.com/alpha.xml", now - 2_000L),
            testEpisode("b1", "Show Beta", "https://example.com/beta.xml", now - 10_000L),
            testEpisode("b2", "Show Beta", "https://example.com/beta.xml", now - 11_000L),
            testEpisode("c1", "Show Gamma", "https://example.com/gamma.xml", now - 20_000L),
            testEpisode("d1", "Show Delta", "https://example.com/delta.xml", now - 30_000L),
            testEpisode("e1", "Show Epsilon", "https://example.com/epsilon.xml", now - 40_000L)
        )

        val (recs, _) = RecommendationEngine.getRecommendations(
            input = FeedInput(),
            allEpisodes = episodes,
            subscribedEpisodes = emptyList(),
            trendingPodcasts = emptyList()
        )

        assertTrue(recs.size >= 5)
        for (i in 0 until recs.size - 1) {
            val currShow = DiversityController.normalizeShowKey(recs[i].feedUrl, recs[i].author)
            val nextShow = DiversityController.normalizeShowKey(recs[i + 1].feedUrl, recs[i + 1].author)
            assertFalse("Found consecutive show $currShow at $i", currShow == nextShow)
            assertFalse("Found consecutive author ${recs[i].author} at $i", recs[i].author.equals(recs[i + 1].author, ignoreCase = true))
        }

        val alphaIndices = recs.mapIndexedNotNull { index, rec ->
            if (rec.feedUrl == "https://example.com/alpha.xml") index else null
        }
        if (alphaIndices.size >= 2) {
            val gap = alphaIndices[1] - alphaIndices[0] - 1
            assertTrue("Expected at least 3 different shows between Show Alpha episodes, got gap=$gap", gap >= 3)
        }
    }

    @Test
    fun `getRecommendations prevents same show across batch boundary using recentShows and recentAuthors`() = runBlocking {
        val now = System.currentTimeMillis()
        val episodes = listOf(
            testEpisode("a2", "Show Alpha", "https://example.com/alpha.xml", now),
            testEpisode("b2", "Show Beta", "https://example.com/beta.xml", now - 10_000L),
            testEpisode("c2", "Show Gamma", "https://example.com/gamma.xml", now - 20_000L)
        )

        val (nextBatch, _) = RecommendationEngine.getRecommendations(
            input = FeedInput(
                recentShows = listOf(DiversityController.normalizeShowKey("https://example.com/alpha.xml", "Show Alpha")),
                recentAuthors = listOf("Show Alpha")
            ),
            allEpisodes = episodes,
            subscribedEpisodes = emptyList(),
            trendingPodcasts = emptyList()
        )

        assertTrue(nextBatch.isNotEmpty())
        assertFalse(nextBatch.first().feedUrl == "https://example.com/alpha.xml")
        assertFalse(nextBatch.first().author == "Show Alpha")
    }

    @Test
    fun `diversifyEpisodeList alternates shows when only two channels exist and never repeats consecutively`() {
        val now = System.currentTimeMillis()
        val ranked = listOf(
            testEpisode("a1", "Show Alpha", "https://example.com/alpha.xml", now),
            testEpisode("a2", "Show Alpha", "https://example.com/alpha.xml", now - 1_000L),
            testEpisode("a3", "Show Alpha", "https://example.com/alpha.xml", now - 2_000L),
            testEpisode("b1", "Show Beta", "https://example.com/beta.xml", now - 3_000L),
            testEpisode("b2", "Show Beta", "https://example.com/beta.xml", now - 4_000L)
        )

        val diversified = RecommendationEngine.diversifyEpisodeList(ranked, limit = 10)
        assertEquals(5, diversified.size)
        for (i in 0 until diversified.size - 1) {
            assertFalse(diversified[i].feedUrl == diversified[i + 1].feedUrl)
            assertFalse(diversified[i].creatorName == diversified[i + 1].creatorName)
        }
    }
}

