package com.example.ui.viewmodel

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.core.player.InterruptedEpisodeState
import com.example.core.player.PlaybackManager
import com.example.core.player.UpNextQueueState
import com.example.core.player.UpNextQueueStateHelper
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.data.repository.RemoteConfigRepository
import com.example.data.rss.RssParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import android.os.Looper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class UpNextQueueAndForYouIsolationTest {

    private lateinit var app: Application
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        PlaybackManager.stopPlayback(app)
        PlaybackManager.onEpisodeCompletedListener = null
        shadowOf(Looper.getMainLooper()).idle()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }

    @After
    fun tearDown() {
        PlaybackManager.stopPlayback(app)
        PlaybackManager.onEpisodeCompletedListener = null
        shadowOf(Looper.getMainLooper()).idle()
        scope.cancel()
    }

    private fun episode(id: String, creator: String = "Podcast $id") = PodcastEpisode(
        id = id,
        title = "Episódio $id",
        description = "Descrição $id",
        creatorName = creator,
        creatorAvatar = "",
        topic = "Tecnologia",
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
        summaryText = null
    )

    @Test
    fun `enqueuePlayNext inserts at front and moves existing items without duplicates`() {
        val ep1 = episode("1")
        val ep2 = episode("2")
        val ep3 = episode("3")

        val res1 = UpNextQueueStateHelper.enqueuePlayNext(listOf(ep1, ep2), ep3)
        assertTrue(res1.changed)
        assertEquals(listOf("3", "1", "2"), res1.waitingList.map { it.id })

        val resMove = UpNextQueueStateHelper.enqueuePlayNext(res1.waitingList, ep2)
        assertTrue(resMove.changed)
        assertEquals(listOf("2", "3", "1"), resMove.waitingList.map { it.id })

        val resAlreadyFront = UpNextQueueStateHelper.enqueuePlayNext(resMove.waitingList, ep2)
        assertFalse(resAlreadyFront.changed)
        assertEquals(listOf("2", "3", "1"), resAlreadyFront.waitingList.map { it.id })
    }

    @Test
    fun `enqueuePlayLast appends to tail and prevents duplicates`() {
        val ep1 = episode("1")
        val ep2 = episode("2")

        val res1 = UpNextQueueStateHelper.enqueuePlayLast(listOf(ep1), ep2)
        assertTrue(res1.changed)
        assertEquals(listOf("1", "2"), res1.waitingList.map { it.id })

        val resDup = UpNextQueueStateHelper.enqueuePlayLast(res1.waitingList, ep1)
        assertFalse(resDup.changed)
        assertEquals(listOf("1", "2"), resDup.waitingList.map { it.id })
    }

    @Test
    fun `moveItem reorders queue cleanly and ignores out of bounds`() {
        val list = listOf(episode("1"), episode("2"), episode("3"))
        assertEquals(listOf("2", "1", "3"), UpNextQueueStateHelper.moveItem(list, 0, 1).map { it.id })
        assertEquals(listOf("1", "3", "2"), UpNextQueueStateHelper.moveItem(list, 2, 1).map { it.id })
        assertEquals(listOf("1", "2", "3"), UpNextQueueStateHelper.moveItem(list, 0, -1).map { it.id })
        assertEquals(listOf("1", "2", "3"), UpNextQueueStateHelper.moveItem(list, 0, 5).map { it.id })
    }

    @Test
    fun `onPlayEpisodeNow preserves waiting list and pushes current to previous`() {
        val current = episode("cur")
        val q1 = episode("q1")
        val q2 = episode("q2")
        val newEp = episode("new")

        val state = UpNextQueueState(
            currentEpisode = current,
            waitingList = listOf(q1, q2),
            previousEpisodes = listOf(episode("old")),
            interrupted = null
        )

        val next = UpNextQueueStateHelper.onPlayEpisodeNow(state, newEp)
        assertEquals("new", next.currentEpisode?.id)
        assertEquals(listOf("q1", "q2"), next.waitingList.map { it.id })
        assertEquals(listOf("cur", "old"), next.previousEpisodes.map { it.id })
        assertNull(next.interrupted)
    }

    @Test
    fun `pushPrevious enforces FIFO cap of 10 items and drops oldest entry`() {
        assertEquals(10, UpNextQueueStateHelper.MAX_PREVIOUS_SIZE)
        var previous = emptyList<com.example.data.database.PodcastEpisode>()
        for (i in 1..12) {
            previous = UpNextQueueStateHelper.pushPrevious(previous, episode("ep_$i"))
        }
        assertEquals(10, previous.size)
        assertEquals(
            (12 downTo 3).map { "ep_$it" },
            previous.map { it.id }
        )
        assertFalse(previous.any { it.id == "ep_1" || it.id == "ep_2" })
    }

    @Test
    fun `playing previous episode keeps queue intact and preserves original interrupted return target`() {
        val epMain = episode("main")
        val prev1 = episode("prev1")
        val prev2 = episode("prev2")
        val q1 = episode("q1")
        val q2 = episode("q2")

        val initialState = UpNextQueueState(
            currentEpisode = epMain,
            waitingList = listOf(q1, q2),
            previousEpisodes = listOf(prev1, prev2),
            interrupted = null
        )

        // Step back once to prev1
        val (afterStep1, chosen1) = UpNextQueueStateHelper.onPlayPreviousEpisode(
            state = initialState,
            currentPositionMs = 123_456L
        )
        assertEquals("prev1", chosen1?.id)
        assertEquals(listOf("q1", "q2"), afterStep1.waitingList.map { it.id })
        assertEquals("main", afterStep1.interrupted?.episode?.id)
        assertEquals(123_456L, afterStep1.interrupted?.positionMs)

        // Step back a second time to prev2 -> original interrupted episode must still be epMain
        val (afterStep2, chosen2) = UpNextQueueStateHelper.onPlayPreviousEpisode(
            state = afterStep1,
            currentPositionMs = 4_000L
        )
        assertEquals("prev2", chosen2?.id)
        assertEquals(listOf("q1", "q2"), afterStep2.waitingList.map { it.id })
        assertEquals("main", afterStep2.interrupted?.episode?.id)
        assertEquals(123_456L, afterStep2.interrupted?.positionMs)

        // Return to interrupted episode
        val (afterReturn, returned) = UpNextQueueStateHelper.onReturnToInterruptedEpisode(afterStep2)
        assertEquals("main", returned?.episode?.id)
        assertEquals(123_456L, returned?.positionMs)
        assertEquals(listOf("q1", "q2"), afterReturn.waitingList.map { it.id })
        assertNull(afterReturn.interrupted)
    }

    @Test
    fun `ForYou swipes remain completely isolated from main queue and previous stack until promoted`() {
        val repo = CastRepository(app, RemoteConfigRepository(app), RssParser())
        val userPrefs = UserPreferencesRepository(app)
        val delegate = CastPlaybackDelegate(
            application = app,
            scope = scope,
            repository = repo,
            userPrefs = userPrefs,
            getFeedEpisodes = { emptyList() },
            findRecommendationById = { null },
            syncStateToCloud = {}
        )

        val mainEp = episode("main_1")
        val q1 = episode("queue_1")
        val q2 = episode("queue_2")
        val forYou1 = episode("fy_1")
        val forYou2 = episode("fy_2")

        // Play main episode and enqueue two episodes
        delegate.playEpisodeNow(mainEp)
        assertTrue(delegate.addToWaitingList(q1))
        assertTrue(delegate.addToWaitingList(q2))
        assertEquals("main_1", delegate.activeEpisode.value?.id)
        assertEquals(listOf("queue_1", "queue_2"), delegate.waitingList.value.map { it.id })

        // Swipe / preview inside ForYou tab
        delegate.playForYouPreview(forYou1)
        delegate.playForYouPreview(forYou2)

        assertTrue(delegate.isForYouPreview.value)
        assertEquals("fy_2", delegate.previewEpisode.value?.id)
        // Main episode, waiting list, and previous history must be untouched by swipes
        assertEquals("main_1", delegate.activeEpisode.value?.id)
        assertEquals(listOf("queue_1", "queue_2"), delegate.waitingList.value.map { it.id })
        assertFalse(delegate.previousEpisodes.value.any { it.id == "fy_1" || it.id == "fy_2" })

        // Leaving ForYou exits preview and keeps queue intact
        delegate.exitForYouPreview()
        assertFalse(delegate.isForYouPreview.value)
        assertEquals("main_1", delegate.activeEpisode.value?.id)
        assertEquals(listOf("queue_1", "queue_2"), delegate.waitingList.value.map { it.id })

        // Explicit "+ Lista" from ForYou adds to official waiting list
        assertTrue(delegate.addToWaitingList(forYou1))
        assertEquals(listOf("queue_1", "queue_2", "fy_1"), delegate.waitingList.value.map { it.id })

        // Explicit promotion moves ForYou episode to main player and pushes previous main episode to Anterior
        delegate.playForYouPreview(forYou2)
        delegate.promoteForYouEpisode(forYou2, forceFull = true)
        assertFalse(delegate.isForYouPreview.value)
        assertEquals("fy_2", delegate.activeEpisode.value?.id)
        assertTrue(delegate.previousEpisodes.value.any { it.id == "main_1" })
        assertEquals(listOf("queue_1", "queue_2", "fy_1"), delegate.waitingList.value.map { it.id })
    }

    @Test
    fun `delegate reorder, playNextInQueue, clearWaitingList, and previous playback preserve consistency`() {
        val repo = CastRepository(app, RemoteConfigRepository(app), RssParser())
        val userPrefs = UserPreferencesRepository(app)
        val delegate = CastPlaybackDelegate(
            application = app,
            scope = scope,
            repository = repo,
            userPrefs = userPrefs,
            getFeedEpisodes = { emptyList() },
            findRecommendationById = { null },
            syncStateToCloud = {}
        )

        val ep1 = episode("ep1")
        val ep2 = episode("ep2")
        val ep3 = episode("ep3")
        val ep4 = episode("ep4")

        delegate.playEpisodeNow(ep1)
        delegate.addToWaitingList(ep2)
        delegate.playNextInQueue(ep3)
        assertEquals(listOf("ep3", "ep2"), delegate.waitingList.value.map { it.id })

        delegate.moveWaitingListItemDown(0)
        assertEquals(listOf("ep2", "ep3"), delegate.waitingList.value.map { it.id })

        // Play ep4 now -> ep1 moves to Anterior while queue stays [ep2, ep3]
        delegate.playEpisodeNow(ep4)
        assertEquals("ep4", delegate.activeEpisode.value?.id)
        assertEquals(listOf("ep1"), delegate.previousEpisodes.value.map { it.id })
        assertEquals(listOf("ep2", "ep3"), delegate.waitingList.value.map { it.id })

        // Step back to ep1 -> sets interrupted ep4 and preserves [ep2, ep3]
        val playedPrev = delegate.playPreviousEpisode()
        assertNotNull(playedPrev)
        assertEquals("ep1", playedPrev?.id)
        assertEquals("ep4", delegate.interruptedEpisode.value?.episode?.id)
        assertEquals(listOf("ep2", "ep3"), delegate.waitingList.value.map { it.id })

        // Return to ep4 -> clears interrupted and preserves [ep2, ep3]
        assertTrue(delegate.returnToInterruptedEpisode())
        assertEquals("ep4", delegate.activeEpisode.value?.id)
        assertNull(delegate.interruptedEpisode.value)
        assertEquals(listOf("ep2", "ep3"), delegate.waitingList.value.map { it.id })

        // Clear waiting list
        delegate.clearWaitingList()
        assertTrue(delegate.waitingList.value.isEmpty())
    }

    @Test
    fun `interrupting active episode captures pendingReturnEpisode and returns on completion`() {
        val repo = CastRepository(app, RemoteConfigRepository(app), RssParser())
        val userPrefs = UserPreferencesRepository(app)
        val delegate = CastPlaybackDelegate(
            application = app,
            scope = scope,
            repository = repo,
            userPrefs = userPrefs,
            getFeedEpisodes = { emptyList() },
            findRecommendationById = { null },
            syncStateToCloud = {}
        )

        val epOriginal = episode("orig_1")
        val epQueue = episode("queued_1")
        val epInterrupt = episode("interrupt_1")

        delegate.playEpisodeNow(epOriginal)
        delegate.addToWaitingList(epQueue)

        // Playing a new interrupting episode captures orig_1 as pendingReturn while keeping queue intact
        delegate.playEpisodeNow(epInterrupt)
        assertEquals("interrupt_1", delegate.activeEpisode.value?.id)
        assertEquals("orig_1", delegate.pendingReturnEpisode.value?.episode?.id)
        assertEquals(listOf("queued_1"), delegate.waitingList.value.map { it.id })

        // When interrupting episode finishes, playback automatically returns to orig_1 and preserves queue
        delegate.handleEpisodeCompleted(epInterrupt)
        val deadline = System.currentTimeMillis() + 3000L
        while (delegate.activeEpisode.value?.id != "orig_1" && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25L)
        }
        assertEquals("orig_1", delegate.activeEpisode.value?.id)
        assertNull(delegate.pendingReturnEpisode.value)
        assertEquals(listOf("queued_1"), delegate.waitingList.value.map { it.id })
    }

    @Test
    fun `ContinueListeningMerger combines active, interrupted, queue including For You, Room, and snapshot fallback`() {
        val active = episode("ep_active").copy(playbackPositionMs = 120_000L)
        val interrupted = com.example.core.player.InterruptedEpisodeState(
            episode = episode("ep_interrupted"),
            positionMs = 45_000L
        )
        val pending = com.example.core.player.InterruptedEpisodeState(
            episode = episode("ep_pending"),
            positionMs = 18_000L
        )
        val forYouQueued = episode("fy_queued").copy(playbackPositionMs = 0L)
        val roomEp = episode("ep_room").copy(playbackPositionMs = 90_000L)
        val finishedEp = episode("ep_done").copy(playbackPositionMs = 890_000L, fullDurationMs = 900_000L)
        val snapshotFallback = com.example.core.player.ActiveEpisodeSnapshotDto.fromEpisode(
            episode("ep_snap")
        )

        val merged = ContinueListeningMerger.merge(
            activeEpisode = active,
            activePositionMs = 150_000L,
            activeDurationMs = 900_000L,
            interrupted = interrupted,
            pendingReturn = pending,
            waitingList = listOf(forYouQueued, active), // active duplicated in queue should be deduped
            roomContinueListening = listOf(roomEp, finishedEp),
            lastPlaybackState = Triple("ep_snap", 33_000L, snapshotFallback),
            completedEpisodeIds = emptySet()
        )

        assertEquals(
            listOf("ep_active", "ep_interrupted", "ep_pending", "fy_queued", "ep_room", "ep_snap"),
            merged.map { it.id }
        )
        assertEquals(150_000L, merged.first { it.id == "ep_active" }.playbackPositionMs)
        assertEquals(45_000L, merged.first { it.id == "ep_interrupted" }.playbackPositionMs)
        assertEquals(33_000L, merged.first { it.id == "ep_snap" }.playbackPositionMs)
        assertFalse(merged.any { it.id == "ep_done" })
    }
}
