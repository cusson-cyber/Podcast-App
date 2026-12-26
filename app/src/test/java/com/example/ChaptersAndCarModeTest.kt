package com.example

import com.example.core.player.AndroidAutoLibraryTree
import com.example.data.database.EpisodeChapter
import com.example.data.database.PodcastEpisode
import com.example.data.rss.ChapterHelper
import com.example.data.rss.RssParser
import com.example.ui.components.TranscriptParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ChaptersAndCarModeTest {

    @Test
    fun chapterHelper_parsesPodcasting20JsonChaptersAndFillsEndTimes() {
        val rawJson = """
            {
              "version": "1.2.0",
              "chapters": [
                { "startTime": 0, "title": "Abertura", "img": "https://cdn.example.com/c1.jpg" },
                { "startTime": 125.5, "title": "Entrevista Principal", "url": "https://example.com/topic" },
                { "startTime": 300, "title": "Oculto", "toc": false },
                { "startTime": 600, "title": "Encerramento", "endTime": 780 }
              ]
            }
        """.trimIndent()

        val chapters = ChapterHelper.parsePodcasting20JsonChapters(rawJson)
        assertEquals(3, chapters.size)
        assertEquals("Abertura", chapters[0].title)
        assertEquals(0L, chapters[0].startTimeMs)
        assertEquals(125_500L, chapters[0].endTimeMs)
        assertEquals("Entrevista Principal", chapters[1].title)
        assertEquals(125_500L, chapters[1].startTimeMs)
        assertEquals(600_000L, chapters[1].endTimeMs)
        assertEquals("Encerramento", chapters[2].title)
        assertEquals(780_000L, chapters[2].endTimeMs)

        assertEquals(0, ChapterHelper.findCurrentChapterIndex(chapters, 10_000L))
        assertEquals(1, ChapterHelper.findCurrentChapterIndex(chapters, 200_000L))
        assertEquals(2, ChapterHelper.findCurrentChapterIndex(chapters, 650_000L))
    }

    @Test
    fun rssParser_extractsPodcastChaptersUrlAndPodloveSimpleChapters() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0"
                 xmlns:podcast="https://podcastindex.org/namespace/1.0"
                 xmlns:psc="http://podlove.org/simple-chapters">
              <channel>
                <title>Podcast Capítulos</title>
                <item>
                  <title>Ep com Capítulos</title>
                  <enclosure url="https://cdn.example.com/ep.mp3" type="audio/mpeg" />
                  <podcast:chapters url="https://cdn.example.com/chapters.json" type="application/json+chapters" />
                  <psc:chapters>
                    <psc:chapter start="00:00:00.000" title="Introdução" />
                    <psc:chapter start="00:05:12.500" title="Tema Central" href="https://example.com/tema" />
                    <psc:chapter start="01:02:00" title="Perguntas" />
                  </psc:chapters>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val episodes = RssParser().parse(xml, "https://cdn.example.com/feed.xml")
        assertEquals(1, episodes.size)
        val ep = episodes.first()
        assertEquals("https://cdn.example.com/chapters.json", ep.chaptersUrl)
        val decoded = ChapterHelper.decodeStoredChapters(ep.chaptersJson)
        assertEquals(3, decoded.size)
        assertEquals("Introdução", decoded[0].title)
        assertEquals(0L, decoded[0].startTimeMs)
        assertEquals("Tema Central", decoded[1].title)
        assertEquals(312_500L, decoded[1].startTimeMs)
        assertEquals("Perguntas", decoded[2].title)
        assertEquals(3_720_000L, decoded[2].startTimeMs)
    }

    @Test
    fun transcriptParser_findsMatchingIndicesForSearchQuery() {
        val raw = """
            [00:05] (Ana): Hoje falamos de inteligência artificial.
            [00:42] (João): Também discutimos economia digital.
            [01:15] (Ana): A inteligência artificial muda a saúde.
        """.trimIndent()

        val segments = TranscriptParser.parseSegments(raw)
        val matches = TranscriptParser.findMatchingSegmentIndices(segments, "inteligência")
        assertEquals(listOf(0, 2), matches)
    }

    @Test
    fun androidAutoLibraryTree_exposesTopLevelFoldersForYouAndPagination() {
        val folders = AndroidAutoLibraryTree.buildTopLevelFolders(
            downloadsCount = 2,
            queueCount = 3,
            forYouCount = 10,
            subscriptionsCount = 4
        )
        assertEquals(
            listOf(
                AndroidAutoLibraryTree.NODE_DOWNLOADS,
                AndroidAutoLibraryTree.NODE_QUEUE,
                AndroidAutoLibraryTree.NODE_FOR_YOU,
                AndroidAutoLibraryTree.NODE_SUBSCRIPTIONS
            ),
            folders.map { it.mediaId }
        )
        assertTrue(folders.all { it.mediaMetadata.isBrowsable == true && it.mediaMetadata.isPlayable == false })

        val ep1 = sampleEpisode("ep1", "In Progress Show", posMs = 60_000L, pubMs = 100L)
        val ep2 = sampleEpisode("ep2", "Tech Today", topic = "Tecnologia", pubMs = 200L)
        val ep3 = sampleEpisode("ep3", "Blocked Show", creator = "SkipMe", pubMs = 300L)

        val forYou = AndroidAutoLibraryTree.resolveForYouCandidates(
            allEpisodes = listOf(ep2, ep3, ep1),
            historyIds = listOf("ep1"),
            dislikedShowIds = setOf("SkipMe"),
            completedIds = emptySet(),
            preferredTopics = listOf("Tecnologia")
        )
        assertEquals(listOf("ep1", "ep2"), forYou.map { it.id })

        val paged = AndroidAutoLibraryTree.paginate(forYou, page = 0, pageSize = 1)
        assertEquals(1, paged.size)
        val mediaItem = AndroidAutoLibraryTree.episodeToMediaItem(paged.first())
        assertEquals("ep:ep1", mediaItem.mediaId)
        assertNotNull(mediaItem.localConfiguration?.uri)
        assertTrue(mediaItem.mediaMetadata.isPlayable == true)
    }

    private fun sampleEpisode(
        id: String,
        title: String,
        creator: String = "Autor",
        topic: String = "Geral",
        posMs: Long = 0L,
        pubMs: Long = 0L
    ) = PodcastEpisode(
        id = id,
        title = title,
        description = "Desc",
        creatorName = creator,
        creatorAvatar = "https://cdn.example.com/art.jpg",
        topic = topic,
        audioUrl = "https://cdn.example.com/$id.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "15:00",
        fullDurationMs = 900_000L,
        cutDuration = "15:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null,
        playbackPositionMs = posMs,
        pubDateMs = pubMs
    )
}
