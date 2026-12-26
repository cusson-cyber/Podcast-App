package com.example.feature.foryou

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForYouTaxonomyAndFilterTest {

    @Test
    fun `mergeCategories guarantees Finanças and Educação & Crianças alongside Religião e Educação`() {
        val merged = CategoryMapper.mergeCategories(listOf("Todos", "Tecnologia", "Astronomia"))
        assertTrue(merged.contains("Todos"))
        assertTrue(merged.contains("Religião & Teologia"))
        assertTrue(merged.contains("Educação & Aprendizagem"))
        assertTrue(merged.contains("Educação & Crianças"))
        assertTrue(merged.contains("Finanças"))
        assertTrue(merged.contains("Tecnologia & Inovação"))
        assertTrue(merged.contains("Astronomia"))
    }

    @Test
    fun `strict matching isolates Religião & Teologia and Educação & Aprendizagem and Educação & Crianças and Finanças`() {
        assertTrue(CategoryMapper.matches("Religião & Teologia", "Religião & Teologia"))
        assertTrue(CategoryMapper.matches("Teologia Cristã", "Religião & Teologia"))
        assertFalse(CategoryMapper.matches("Tecnologia & IA", "Religião & Teologia"))
        assertFalse(CategoryMapper.matches("Pedagogia", "Religião & Teologia"))

        assertTrue(CategoryMapper.matches("Educação & Aprendizagem", "Educação & Aprendizagem"))
        assertTrue(CategoryMapper.matches("Didática e Estudo", "Educação & Aprendizagem"))
        assertFalse(CategoryMapper.matches("Educação & Crianças", "Educação & Aprendizagem"))
        assertFalse(CategoryMapper.matches("Histórias Infantis para Dormir", "Educação & Aprendizagem"))

        assertTrue(CategoryMapper.matches("Educação & Crianças", "Educação & Crianças"))
        assertTrue(CategoryMapper.matches("Contos infantis e família", "Educação & Crianças"))
        assertFalse(CategoryMapper.matches("Doutoramento em Física", "Educação & Crianças"))

        assertTrue(CategoryMapper.matches("Finanças", "Finanças"))
        assertTrue(CategoryMapper.matches("Investimentos e Bolsa", "Finanças"))
        assertFalse(CategoryMapper.matches("Marketing Digital", "Finanças"))
    }

    @Test
    fun `duration and language filters plus key moment calculation work deterministically`() {
        assertTrue(ForYouAiHookHelper.matchDuration(600_000L, ForYouDurationFilter.SHORT))
        assertFalse(ForYouAiHookHelper.matchDuration(1_800_000L, ForYouDurationFilter.SHORT))
        assertTrue(ForYouAiHookHelper.matchDuration(1_800_000L, ForYouDurationFilter.MEDIUM))
        assertTrue(ForYouAiHookHelper.matchDuration(3_000_000L, ForYouDurationFilter.LONG))

        assertTrue(ForYouAiHookHelper.matchLanguage("pt-PT", ForYouLanguageFilter.PT))
        assertFalse(ForYouAiHookHelper.matchLanguage("en-US", ForYouLanguageFilter.PT))
        assertTrue(ForYouAiHookHelper.matchLanguage("fr", ForYouLanguageFilter.FR))

        val rec = PodcastRecommendation(
            id = "ep_1",
            title = "Guia Prático de Poupança",
            author = "Finanças Hoje",
            category = "Finanças",
            theme = "Finanças",
            lang = "pt",
            region = "Portugal",
            audio = "https://example.com/fin.mp3",
            imageUrl = "",
            description = "Como organizar orçamento mensal e investimentos.",
            fullDurationMs = 1_200_000L
        )
        val keyMs = ForYouAiHookHelper.computeKeyMomentMs(rec)
        assertTrue(keyMs in 15_000L..600_000L)

        val localHook = ForYouAiHookHelper.buildLocalHook(rec)
        assertTrue(localHook.hookLine.isNotBlank())
        assertTrue(localHook.keyPoints.isNotEmpty())
    }
}
