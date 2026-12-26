package com.example

import com.example.data.database.PodcastEpisode
import com.example.data.repository.StorageRetentionPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StorageRetentionPlannerTest {

    private fun episode(
        id: String,
        feedUrl: String = "https://example.com/feed1.xml",
        creatorName: String = "Podcast Um",
        pubDateMs: Long = 1000L,
        isListened: Boolean = false,
        audioUrl: String = "https://cdn.example.com/$id.mp3"
    ) = PodcastEpisode(
        id = id,
        title = "Episode $id",
        description = "Description $id",
        creatorName = creatorName,
        creatorAvatar = "",
        topic = "Tech",
        audioUrl = audioUrl,
        cutStartMs = 0L,
        cutEndMs = 30_000L,
        fullDuration = "30:00",
        fullDurationMs = 1_800_000L,
        cutDuration = "00:30",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null,
        feedUrl = feedUrl,
        isDownloaded = true,
        pubDateMs = pubDateMs,
        isListened = isListened
    )

    @Test
    fun `planCleanup removes completed episodes while preserving active episode`() {
        val epDoneRoom = episode("ep1", pubDateMs = 100L, isListened = true)
        val epDonePrefs = episode("ep2", pubDateMs = 200L, isListened = false)
        val epDoneButPlaying = episode("ep3", pubDateMs = 300L, isListened = true)
        val epUnplayed = episode("ep4", pubDateMs = 400L, isListened = false)

        val sizes = mapOf("ep1" to 10_000L, "ep2" to 20_000L, "ep3" to 30_000L, "ep4" to 40_000L)

        val plan = StorageRetentionPlanner.planCleanup(
            downloadedEpisodes = listOf(epDoneRoom, epDonePrefs, epDoneButPlaying, epUnplayed),
            episodeSizeBytes = { sizes[it.id] ?: 0L },
            completedIds = setOf("ep2", "ep3"),
            autoDeleteCompleted = true,
            maxPerChannel = 0,
            storageLimitMb = 0,
            activeEpisodeId = "ep3"
        )

        val deletedIds = plan.episodesToDelete.map { it.id }.toSet()
        assertEquals(setOf("ep1", "ep2"), deletedIds)
        assertEquals(2, plan.completedDeletedCount)
        assertEquals(30_000L, plan.estimatedBytesFreed)
        assertFalse("ep3" in deletedIds)
        assertFalse("ep4" in deletedIds)
    }

    @Test
    fun `planCleanup keeps newest N episodes independently per channel`() {
        val ch1 = listOf(
            episode("c1_1", feedUrl = "https://a.com/rss", creatorName = "Canal A", pubDateMs = 100L),
            episode("c1_2", feedUrl = "https://a.com/rss", creatorName = "Canal A", pubDateMs = 200L),
            episode("c1_3", feedUrl = "https://a.com/rss", creatorName = "Canal A", pubDateMs = 300L),
            episode("c1_4", feedUrl = "https://a.com/rss", creatorName = "Canal A", pubDateMs = 400L),
            episode("c1_5", feedUrl = "https://a.com/rss", creatorName = "Canal A", pubDateMs = 500L)
        )
        val ch2 = listOf(
            episode("c2_1", feedUrl = "https://b.com/rss", creatorName = "Canal B", pubDateMs = 150L),
            episode("c2_2", feedUrl = "https://b.com/rss", creatorName = "Canal B", pubDateMs = 250L)
        )

        val plan = StorageRetentionPlanner.planCleanup(
            downloadedEpisodes = ch1 + ch2,
            episodeSizeBytes = { 5_000_000L },
            completedIds = emptySet(),
            autoDeleteCompleted = false,
            maxPerChannel = 3,
            storageLimitMb = 0,
            activeEpisodeId = null
        )

        val deletedIds = plan.episodesToDelete.map { it.id }.toSet()
        assertEquals(setOf("c1_1", "c1_2"), deletedIds)
        assertEquals(2, plan.perChannelPrunedCount)
        assertEquals(10_000_000L, plan.estimatedBytesFreed)
    }

    @Test
    fun `planCleanup evicts oldest episodes first when exceeding storageLimitMb`() {
        val mb = 1024L * 1024L
        val e1 = episode("old1", pubDateMs = 100L)
        val e2 = episode("old2", pubDateMs = 200L)
        val e3 = episode("new3", pubDateMs = 300L)
        val sizes = mapOf("old1" to 40L * mb, "old2" to 40L * mb, "new3" to 40L * mb)

        val plan = StorageRetentionPlanner.planCleanup(
            downloadedEpisodes = listOf(e3, e1, e2),
            episodeSizeBytes = { sizes[it.id] ?: 0L },
            completedIds = emptySet(),
            autoDeleteCompleted = false,
            maxPerChannel = 0,
            storageLimitMb = 80, // total is 120 MB -> must remove 1 oldest (40 MB)
            activeEpisodeId = null
        )

        assertEquals(listOf("old1"), plan.episodesToDelete.map { it.id })
        assertEquals(1, plan.storageLimitPrunedCount)
        assertEquals(40L * mb, plan.estimatedBytesFreed)
    }

    @Test
    fun `selectEpisodesForAutoDownload picks newest eligible episodes per subscribed channel`() {
        val subFeed = "https://sub.com/rss"
        val unsubFeed = "https://other.com/rss"

        val candidates = StorageRetentionPlanner.selectEpisodesForAutoDownload(
            subscribedChannelFeeds = setOf(subFeed),
            allEpisodes = listOf(
                episode("s1", feedUrl = subFeed, pubDateMs = 100L),
                episode("s2", feedUrl = subFeed, pubDateMs = 200L), // already downloaded
                episode("s3", feedUrl = subFeed, pubDateMs = 300L), // failed before
                episode("s4", feedUrl = subFeed, pubDateMs = 400L, isListened = true), // completed skipped
                episode("s5", feedUrl = subFeed, pubDateMs = 500L),
                episode("s6", feedUrl = subFeed, pubDateMs = 600L),
                episode("u1", feedUrl = unsubFeed, pubDateMs = 700L)
            ),
            alreadyDownloadedIds = setOf("s2"),
            completedIds = emptySet(),
            failedIds = setOf("s3"),
            maxPerChannel = 3,
            autoDeleteCompleted = true
        )

        // Among non-completed episodes of subFeed sorted newest first: s6 (600), s5 (500), s3 (300), s2 (200), s1 (100)
        // Top 3 non-completed are s6, s5, s3 -> excluding failed s3 leaves s6, s5.
        assertEquals(listOf("s6", "s5"), candidates.map { it.id })
    }

    @Test
    fun `buildChannelBreakdowns groups episodes and computes accurate per-channel totals`() {
        val mb = 1024L * 1024L
        val e1 = episode("a1", feedUrl = "https://a.com/rss", creatorName = "Canal A", pubDateMs = 200L)
        val e2 = episode("a2", feedUrl = "https://a.com/rss", creatorName = "Canal A", pubDateMs = 100L)
        val e3 = episode("b1", feedUrl = "https://b.com/rss", creatorName = "Canal B", pubDateMs = 300L)
        val sizes = mapOf("a1" to 12L * mb, "a2" to 8L * mb, "b1" to 25L * mb)

        val breakdowns = StorageRetentionPlanner.buildChannelBreakdowns(
            downloadedEpisodes = listOf(e1, e2, e3),
            episodeSizeBytes = { sizes[it.id] ?: 0L }
        )

        assertEquals(2, breakdowns.size)
        assertEquals("Canal B", breakdowns[0].channelName)
        assertEquals(25L * mb, breakdowns[0].totalBytes)
        assertEquals(1, breakdowns[0].episodeCount)

        assertEquals("Canal A", breakdowns[1].channelName)
        assertEquals(20L * mb, breakdowns[1].totalBytes)
        assertEquals(2, breakdowns[1].episodeCount)
        assertTrue(breakdowns[1].episodes.map { it.episode.id } == listOf("a1", "a2"))
    }
}
