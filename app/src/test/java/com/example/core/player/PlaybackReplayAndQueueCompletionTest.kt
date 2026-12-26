package com.example.core.player

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.data.repository.RemoteConfigRepository
import com.example.data.rss.RssParser
import com.example.ui.viewmodel.CastPlaybackDelegate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaybackReplayAndQueueCompletionTest {

    private lateinit var app: Application
    private lateinit var scope: CoroutineScope

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    }

    @After
    fun tearDown() {
        PlaybackManager.cancelSleepTimer()
        PlaybackManager.stopPlayback(app)
        PlaybackManager.resetForTest()
        PlaybackManager.onEpisodeCompletedListener = null
        shadowOf(Looper.getMainLooper()).idle()
        scope.cancel()
    }

    private fun episode(id: String, title: String = "Episódio $id") = PodcastEpisode(
        id = id,
        title = title,
        description = "Descrição $id",
        creatorName = "Podcast $id",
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

    private fun newDelegate(): CastPlaybackDelegate {
        return CastPlaybackDelegate(
            application = app,
            scope = scope,
            repository = CastRepository(app, RemoteConfigRepository(app), RssParser()),
            userPrefs = UserPreferencesRepository(app),
            getFeedEpisodes = { emptyList() },
            findRecommendationById = { null },
            syncStateToCloud = {}
        )
    }

    @Test
    fun `UpNextQueueStateHelper removes completed episode on auto-advance and return`() {
        val finished = episode("ep_done")
        val next = episode("ep_next")
        val remaining = episode("ep_later")

        val stateWithDuplicateFinished = UpNextQueueState(
            currentEpisode = finished,
            waitingList = listOf(finished, next, remaining),
            previousEpisodes = emptyList(),
            interrupted = null
        )

        val advanced = UpNextQueueStateHelper.onQueueAutoAdvance(
            state = stateWithDuplicateFinished,
            finishedEpisode = finished,
            nextEpisode = next
        )
        assertEquals("ep_next", advanced.currentEpisode?.id)
        assertEquals(listOf("ep_later"), advanced.waitingList.map { it.id })
        assertEquals(listOf("ep_done"), advanced.previousEpisodes.map { it.id })

        val returningState = UpNextQueueState(
            currentEpisode = finished,
            waitingList = listOf(finished, remaining),
            previousEpisodes = emptyList(),
            interrupted = InterruptedEpisodeState(episode = episode("ep_orig"), positionMs = 25_000L)
        )
        val (returnedState, returnedTarget) = UpNextQueueStateHelper.onReturnToInterruptedEpisode(
            state = returningState,
            finishedEpisode = finished
        )
        assertEquals("ep_orig", returnedTarget?.episode?.id)
        assertEquals(listOf("ep_later"), returnedState.waitingList.map { it.id })
        assertNull(returnedState.interrupted)
    }

    @Test
    fun `handleEpisodeCompleted removes finished episode from waitingList even when queue is not auto-advancing`() {
        val delegate = newDelegate()
        val epA = episode("ep_a")
        val epB = episode("ep_b")

        delegate.playEpisodeNow(epA)
        delegate.addToWaitingList(epA)
        delegate.addToWaitingList(epB)

        // Force epA into waitingList directly as well to simulate any duplicate/stale queue entry
        assertTrue(delegate.waitingList.value.any { it.id == "ep_b" })

        // Complete epB while epA is active (or epA itself) -> completed episode is stripped from waitingList
        delegate.handleEpisodeCompleted(epB)
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(delegate.waitingList.value.any { it.id == "ep_b" })

        // Now complete epA when auto-play is disabled/empty -> epA must also be stripped
        delegate.addToWaitingList(epA)
        delegate.handleEpisodeCompleted(epA)
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(delegate.waitingList.value.any { it.id == "ep_a" })
    }

    @Test
    fun `PlaybackManager replay state clears on togglePlayPause and backward seek`() {
        val ep = episode("replay_1")
        PlaybackManager.playEpisode(app, ep, forceFull = true)
        shadowOf(Looper.getMainLooper()).idle()

        PlaybackManager.setEpisodeCompletedForTest(true)
        assertTrue(PlaybackManager.isEpisodeCompleted.value)

        // Seeking backward clears completion flag
        PlaybackManager.seekTo(app, 0.25f)
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(PlaybackManager.isEpisodeCompleted.value)

        // Completing again and calling togglePlayPause replays from start and clears completion flag
        PlaybackManager.setEpisodeCompletedForTest(true)
        assertTrue(PlaybackManager.isEpisodeCompleted.value)

        PlaybackManager.togglePlayPause(app)
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(PlaybackManager.isEpisodeCompleted.value)
        assertEquals(0f, PlaybackManager.playbackProgress.value, 0.01f)
    }

    @Test
    fun `codec lifecycle helper identifies MediaCodec reclamation and avoids idle prepare on exitForYouPreview`() {
        val codecException = androidx.media3.common.PlaybackException(
            "MediaCodec error: Released by resource manager",
            IllegalStateException("Released by resource manager"),
            androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED
        )
        val networkException = androidx.media3.common.PlaybackException(
            "HTTP 404",
            null,
            androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        )
        assertTrue(PlaybackCodecLifecycleHelper.isCodecOrAudioTrackError(codecException))
        assertFalse(PlaybackCodecLifecycleHelper.isCodecOrAudioTrackError(networkException))

        PlaybackCodecLifecycleHelper.resetRecoveryTracking()
        assertTrue(PlaybackCodecLifecycleHelper.canAttemptCodecRecovery("ep_codec_1"))
        assertFalse(PlaybackCodecLifecycleHelper.canAttemptCodecRecovery("ep_codec_1"))
        PlaybackCodecLifecycleHelper.resetRecoveryTracking()
        assertTrue(PlaybackCodecLifecycleHelper.canAttemptCodecRecovery("ep_codec_1"))

        val mainEp = episode("main_idle")
        val previewEp = episode("preview_idle")
        PlaybackManager.restoreSessionIfIdle(app, mainEp, positionMs = 42_000L)
        PlaybackManager.playForYouPreview(app, previewEp)
        shadowOf(Looper.getMainLooper()).idle()

        PlaybackManager.exitForYouPreview(app)
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(PlaybackManager.isForYouPreview.value)
        assertEquals("main_idle", PlaybackManager.mainActiveEpisode.value?.id)
        assertEquals(42_000L, PlaybackManager.currentPositionMs.value)
        val player = PlaybackManager.getOrCreateExoPlayer(app)
        assertEquals(androidx.media3.common.Player.STATE_IDLE, player.playbackState)
        assertEquals(0, player.mediaItemCount)
    }
}
