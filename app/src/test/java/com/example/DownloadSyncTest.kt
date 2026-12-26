package com.example

import com.example.data.repository.DownloadManager
import com.example.data.repository.PodcastBackupFirestoreDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadSyncTest {

    @Test
    fun `buildSafeFileName produces filesystem-safe collision-resistant mp3 filenames`() {
        val urlId1 = "https://feeds.example.com/show/ep?id=123&fmt=mp3"
        val urlId2 = "https://feeds.example.com/show/ep?id=124&fmt=mp3"

        val fileName1 = DownloadManager.buildSafeFileName(urlId1)
        val fileName2 = DownloadManager.buildSafeFileName(urlId2)

        assertTrue(fileName1.startsWith("episode_"))
        assertTrue(fileName1.endsWith(".mp3"))
        assertFalse(fileName1.contains("/"))
        assertFalse(fileName1.contains("?"))
        assertFalse(fileName1.contains(":"))
        assertNotEquals(fileName1, fileName2)
        assertEquals(fileName1, DownloadManager.buildSafeFileName(urlId1))
    }

    @Test
    fun `PodcastBackupFirestoreDto preserves downloadedEpisodeIds across conversion`() {
        val dto = PodcastBackupFirestoreDto(
            downloadedEpisodeIds = listOf("ep-101", "ep-202", "https://rss.example.com/ep3"),
            lastUpdated = 1700000000000L
        )

        val backup = dto.toBackup()

        assertEquals(
            listOf("ep-101", "ep-202", "https://rss.example.com/ep3"),
            backup.downloadedEpisodeIds
        )
        assertEquals(1700000000000L, backup.lastUpdated)
    }
}
