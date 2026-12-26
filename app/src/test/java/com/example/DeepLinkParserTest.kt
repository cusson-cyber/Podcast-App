package com.example

import com.example.core.navigation.DeepLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeepLinkParserTest {

    @Test
    fun extractsEpisodeId_fromLydraCastHttpsLink() {
        val id = DeepLinkParser.extractEpisodeId("https://lydracast.app/episode/ep_42_abc")
        assertEquals("ep_42_abc", id)
    }

    @Test
    fun extractsEpisodeId_fromWwwLydraCastHttpsLink() {
        val id = DeepLinkParser.extractEpisodeId("https://www.lydracast.app/episode/rss_uuid-123")
        assertEquals("rss_uuid-123", id)
    }

    @Test
    fun extractsEpisodeId_fromLydraCastCustomScheme() {
        val id = DeepLinkParser.extractEpisodeId("lydracast://episode/ep_999")
        assertEquals("ep_999", id)
    }

    @Test
    fun extractsEpisodeId_fromLegacyCastFlowLinks() {
        assertEquals("legacy_1", DeepLinkParser.extractEpisodeId("https://castflow.app/episode/legacy_1"))
        assertEquals("legacy_2", DeepLinkParser.extractEpisodeId("castflow://episode/legacy_2"))
    }

    @Test
    fun extractsAndDecodesUrlEncodedEpisodeId() {
        val id = DeepLinkParser.extractEpisodeId("https://lydracast.app/episode/ep%20with%20spaces")
        assertEquals("ep with spaces", id)
    }

    @Test
    fun ignoresUnsupportedDomainsAndEmptyUris() {
        assertNull(DeepLinkParser.extractEpisodeId(null))
        assertNull(DeepLinkParser.extractEpisodeId(""))
        assertNull(DeepLinkParser.extractEpisodeId("https://example.com/episode/123"))
        assertNull(DeepLinkParser.extractEpisodeId("https://lydracast.app/episode/"))
    }
}
