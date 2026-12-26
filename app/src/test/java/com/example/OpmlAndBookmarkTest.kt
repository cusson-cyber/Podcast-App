package com.example

import com.example.core.navigation.DeepLinkParser
import com.example.data.database.Bookmark
import com.example.data.database.BookmarkHelper
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.rss.OpmlManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OpmlAndBookmarkTest {

    @Test
    fun opmlManager_parsesNestedCategoriesAndDeduplicates() {
        val opml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <opml version="2.0">
              <head><title>Export</title></head>
              <body>
                <outline text="Tecnologia">
                  <outline type="rss" text="Podcast Tech &amp; IA" xmlUrl="https://feeds.example.com/tech.xml" />
                  <outline type="rss" title="Indie Dev" xmlUrl="feed://indie.example.org/rss" />
                </outline>
                <outline type="rss" text="Duplicado" xmlUrl="https://feeds.example.com/tech.xml" />
                <outline type="rss" text="Notícias" xmlUrl="http://news.example.pt/feed.rss" />
              </body>
            </opml>
        """.trimIndent()

        val entries = OpmlManager.parseOpml(opml)
        assertEquals(3, entries.size)
        assertEquals("Podcast Tech & IA", entries[0].title)
        assertEquals("Tecnologia", entries[0].category)
        assertEquals("https://indie.example.org/rss", entries[1].feedUrl)
        assertEquals("Tecnologia", entries[1].category)
        assertEquals("http://news.example.pt/feed.rss", entries[2].feedUrl)
    }

    @Test
    fun opmlManager_generatesValidXmlAndRoundTrips() {
        val channels = listOf(
            PodcastChannel(
                feedUrl = "https://cdn.example.com/a.xml",
                title = "Ciência & Futuro",
                description = "Podcast sobre ciência",
                category = "Ciências",
                isSubscribed = true
            ),
            PodcastChannel(
                feedUrl = "https://cdn.example.com/b.xml",
                title = "Cultura \"Viva\"",
                description = "Podcast sobre cultura",
                category = "Cultura",
                isSubscribed = true
            )
        )

        val xml = OpmlManager.generateOpml(channels)
        val reparsed = OpmlManager.parseOpml(xml)
        assertEquals(2, reparsed.size)
        assertEquals("Ciência & Futuro", reparsed[0].title)
        assertEquals("Ciências", reparsed[0].category)
        assertEquals("Cultura \"Viva\"", reparsed[1].title)
        assertEquals("Cultura", reparsed[1].category)
    }

    @Test
    fun opmlManager_regexFallbackHandlesUnclosedXmlTags() {
        val malformed = """
            <opml version="1.0"><body>
            <outline text="Canal A" xmlUrl="https://feeds.example.com/a.xml">
            <outline text="Canal B" xmlUrl="pcast://feeds.example.com/b.rss">
            </body></opml>
        """.trimIndent()

        val entries = OpmlManager.parseOpml(malformed)
        assertEquals(2, entries.size)
        assertEquals("https://feeds.example.com/b.rss", entries[1].feedUrl)
    }

    @Test
    fun manualRssDetectionAndNormalization_workForUrlsAndRejectKeywords() {
        assertTrue(OpmlManager.looksLikeFeedOrUrl("https://feeds.simplecast.com/test"))
        assertTrue(OpmlManager.looksLikeFeedOrUrl("feeds.simplecast.com/test"))
        assertTrue(OpmlManager.looksLikeFeedOrUrl("feed://example.com/podcast.xml"))
        assertFalse(OpmlManager.looksLikeFeedOrUrl("inteligencia artificial"))
        assertFalse(OpmlManager.looksLikeFeedOrUrl("podcast brasil"))

        assertEquals(
            "https://feeds.simplecast.com/test",
            OpmlManager.normalizeManualRssUrl("  feeds.simplecast.com/test  ")
        )
        assertEquals(
            "https://example.org/rss.xml",
            OpmlManager.normalizeManualRssUrl("feed://example.org/rss.xml")
        )
    }

    @Test
    fun bookmarkHelper_formatsTimestampsMergesAndBuildsShareLink() {
        assertEquals("04:32", BookmarkHelper.formatTimestamp(272_000L))
        assertEquals("01:02:05", BookmarkHelper.formatTimestamp(3_725_000L))

        val ep = PodcastEpisode(
            id = "ep_42",
            title = "O Futuro da IA",
            description = "Descrição",
            creatorName = "Tech Cast",
            creatorAvatar = "https://img.example.com/a.jpg",
            topic = "Tecnologia",
            audioUrl = "https://cdn.example.com/ep42.mp3",
            cutStartMs = 0L,
            cutEndMs = 0L,
            fullDuration = "30:00",
            fullDurationMs = 1_800_000L,
            cutDuration = "10:00",
            youtubeUrl = "",
            likesCount = 0,
            sharesCount = 0,
            tipsCount = 0,
            summaryText = null
        )

        val b1 = BookmarkHelper.createBookmark(ep, 272_000L, "Excelente reflexão sobre agentes", createdAtMs = 1000L)
        val merged = BookmarkHelper.mergeBookmarks(
            local = listOf(b1),
            remote = listOf(b1.copy(note = "Excelente reflexão sobre agentes autónomos", createdAtMs = 2000L))
        )
        assertEquals(1, merged.size)
        assertEquals("Excelente reflexão sobre agentes autónomos", BookmarkHelper.effectiveNote(merged.first()))

        val updated = BookmarkHelper.updateNote(merged, merged.first(), "Nova nota editada")
        assertEquals("Nova nota editada", BookmarkHelper.effectiveNote(updated.first()))

        val shareText = BookmarkHelper.buildBookmarkShareText(updated.first(), ep)
        assertTrue(shareText.contains("04:32"))
        assertTrue(shareText.contains("Nova nota editada"))
        assertTrue(shareText.contains("https://lydracast.app/episode/ep_42?t=272"))

        assertEquals("ep_42", DeepLinkParser.extractEpisodeId("https://lydracast.app/episode/ep_42?t=272"))
        assertEquals(272_000L, DeepLinkParser.extractStartPositionMs("https://lydracast.app/episode/ep_42?t=272"))
        assertNull(DeepLinkParser.extractStartPositionMs("https://lydracast.app/episode/ep_42"))
    }
}
