package com.example.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.AppDatabase
import com.example.data.database.EpisodeTriageState
import com.example.data.database.NewEpisodeRouting
import com.example.data.database.PodcastEpisode
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TriageRoutingAndPersistenceTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun sampleEpisode(id: String, feedUrl: String = "https://example.com/feed.xml") = PodcastEpisode(
        id = id,
        title = "Episódio $id",
        description = "Descrição $id",
        creatorName = "Lydra Cast",
        creatorAvatar = "",
        topic = "Tecnologia",
        audioUrl = "https://example.com/$id.mp3",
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
        feedUrl = feedUrl
    )

    @Test
    fun `new episodes route accurately for INBOX, PLAY_NEXT, PLAY_LAST, and ARCHIVE`() = runTest {
        val dao = db.episodeDao()

        val inboxRouted = CastRssSyncHelper.upsertEpisodesPreservingUserState(
            episodeDao = dao,
            episodes = listOf(sampleEpisode("ep_inbox")),
            newEpisodeRouting = NewEpisodeRouting.INBOX
        )
        assertEquals(1, inboxRouted.size)
        assertEquals(EpisodeTriageState.INBOX.storageValue, dao.getEpisodeById("ep_inbox")?.triageState)

        val nextRouted = CastRssSyncHelper.upsertEpisodesPreservingUserState(
            episodeDao = dao,
            episodes = listOf(sampleEpisode("ep_next")),
            newEpisodeRouting = NewEpisodeRouting.PLAY_NEXT
        )
        assertEquals(1, nextRouted.size)
        assertEquals(EpisodeTriageState.QUEUED.storageValue, dao.getEpisodeById("ep_next")?.triageState)

        val lastRouted = CastRssSyncHelper.upsertEpisodesPreservingUserState(
            episodeDao = dao,
            episodes = listOf(sampleEpisode("ep_last")),
            newEpisodeRouting = NewEpisodeRouting.PLAY_LAST
        )
        assertEquals(1, lastRouted.size)
        assertEquals(EpisodeTriageState.QUEUED.storageValue, dao.getEpisodeById("ep_last")?.triageState)

        val archiveRouted = CastRssSyncHelper.upsertEpisodesPreservingUserState(
            episodeDao = dao,
            episodes = listOf(sampleEpisode("ep_archive")),
            newEpisodeRouting = NewEpisodeRouting.ARCHIVE
        )
        assertEquals(1, archiveRouted.size)
        assertEquals(EpisodeTriageState.ARCHIVED.storageValue, dao.getEpisodeById("ep_archive")?.triageState)
    }

    @Test
    fun `existing triageState and triagedAtMs are preserved across RSS refreshes`() = runTest {
        val dao = db.episodeDao()
        val originalTs = 1_700_000_123L
        dao.insertEpisode(
            sampleEpisode("ep_existing").copy(
                triageState = EpisodeTriageState.ARCHIVED.storageValue,
                triagedAtMs = originalTs
            )
        )

        val routed = CastRssSyncHelper.upsertEpisodesPreservingUserState(
            episodeDao = dao,
            episodes = listOf(sampleEpisode("ep_existing").copy(title = "Título Atualizado")),
            newEpisodeRouting = NewEpisodeRouting.PLAY_NEXT
        )

        assertTrue(routed.isEmpty())
        val stored = dao.getEpisodeById("ep_existing")!!
        assertEquals("Título Atualizado", stored.title)
        assertEquals(EpisodeTriageState.ARCHIVED.storageValue, stored.triageState)
        assertEquals(originalTs, stored.triagedAtMs)
    }

    @Test
    fun `pending inbox query returns only INBOX items for given feedUrl`() = runTest {
        val dao = db.episodeDao()
        dao.insertEpisodes(
            listOf(
                sampleEpisode("a", "https://a.com/rss").copy(triageState = EpisodeTriageState.INBOX.storageValue),
                sampleEpisode("b", "https://a.com/rss").copy(triageState = EpisodeTriageState.ARCHIVED.storageValue),
                sampleEpisode("c", "https://b.com/rss").copy(triageState = EpisodeTriageState.INBOX.storageValue)
            )
        )

        val pendingForA = dao.getPendingInboxByFeedUrl("https://a.com/rss")
        assertEquals(listOf("a"), pendingForA.map { it.id })
    }
}
