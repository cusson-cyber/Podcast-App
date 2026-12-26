package com.example

import com.example.data.rss.RssParser
import com.example.data.rss.TranscriptHelper
import com.example.ui.components.TranscriptParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptAndRssTest {

    @Test
    fun rssParser_extractsPodcastTranscriptPreferringTimedFormats() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:podcast="https://podcastindex.org/namespace/1.0">
              <channel>
                <title>Podcast Teste</title>
                <item>
                  <title>Episódio 1</title>
                  <enclosure url="https://cdn.example.com/ep1.mp3" type="audio/mpeg" />
                  <podcast:transcript url="https://cdn.example.com/ep1.txt" type="text/plain" />
                  <podcast:transcript url="https://cdn.example.com/ep1.vtt" type="text/vtt" />
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val episodes = RssParser().parse(xml, "https://cdn.example.com/feed.xml")
        assertEquals(1, episodes.size)
        assertEquals("https://cdn.example.com/ep1.vtt", episodes.first().transcriptUrl)
    }

    @Test
    fun transcriptHelper_parsesWebVttWithSpeakers() {
        val vtt = """
            WEBVTT
            Kind: captions
            Language: pt

            00:00:05.000 --> 00:00:10.500
            <v Ana>Olá e bem-vindos ao episódio.</v>

            00:01:12.000 --> 00:01:18.000
            <v João>Hoje falamos sobre tecnologia.</v>
        """.trimIndent()

        val parsed = TranscriptHelper.parseTranscriptContent(vtt, "https://example.com/ep.vtt", "text/vtt")
        assertNotNull(parsed)
        assertTrue(parsed!!.contains("[00:05] (Ana): Olá e bem-vindos ao episódio."))
        assertTrue(parsed.contains("[01:12] (João): Hoje falamos sobre tecnologia."))
    }

    @Test
    fun transcriptHelper_parsesSrtCues() {
        val srt = """
            1
            00:00:02,000 --> 00:00:06,000
            Primeira frase do podcast.

            2
            01:02:03,500 --> 01:02:08,000
            Segunda frase após uma hora.
        """.trimIndent()

        val parsed = TranscriptHelper.parseTranscriptContent(srt, "https://example.com/ep.srt", "application/srt")
        assertNotNull(parsed)
        assertTrue(parsed!!.contains("[00:02] Primeira frase do podcast."))
        assertTrue(parsed.contains("[01:02:03] Segunda frase após uma hora."))
    }

    @Test
    fun transcriptHelper_parsesPodcasting20Json() {
        val json = """
            {
              "version": "1.0.0",
              "segments": [
                {"startTime": 12.4, "speaker": "Host", "body": "Introdução do tema."},
                {"startTime": 75.0, "body": "Ponto principal."}
              ]
            }
        """.trimIndent()

        val parsed = TranscriptHelper.parseTranscriptContent(json, "https://example.com/ep.json", "application/json")
        assertNotNull(parsed)
        assertTrue(parsed!!.contains("[00:12] (Host): Introdução do tema."))
        assertTrue(parsed.contains("[01:15] Ponto principal."))
    }

    @Test
    fun transcriptParser_extractsSeekableSegments() {
        val raw = """
            [00:05] (Ana): Olá!
            [01:12] (João): Vamos começar.
            [01:02:03] Encerramento.
        """.trimIndent()

        val segments = TranscriptParser.parseSegments(raw)
        assertEquals(3, segments.size)
        assertEquals(5_000, segments[0].timeMs)
        assertEquals(72_000, segments[1].timeMs)
        assertEquals(3_723_000, segments[2].timeMs)
    }
}
