package com.example.ui.viewmodel

import com.example.core.player.ActiveEpisodeSnapshotDto
import com.example.core.player.InterruptedEpisodeState
import com.example.data.database.PodcastEpisode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

private data class ActiveContinuePlaybackSlice(
    val active: PodcastEpisode?,
    val interrupted: InterruptedEpisodeState?,
    val pendingReturn: InterruptedEpisodeState?,
    val queue: List<PodcastEpisode>
)

private data class LibraryContinueSlice(
    val roomContinue: List<PodcastEpisode>,
    val lastState: Triple<String, Long, ActiveEpisodeSnapshotDto?>?,
    val completedIds: Set<String>,
    val livePosMs: Long,
    val liveDurMs: Long
)

internal fun buildContinueListeningFlow(
    playbackDelegate: CastPlaybackDelegate,
    playlistDelegate: CastPlaylistAndFolderDelegate,
    liveSyncDelegate: CastLiveAndSyncDelegate,
    lastPlaybackStateFlow: Flow<Triple<String, Long, ActiveEpisodeSnapshotDto?>?>
): Flow<List<PodcastEpisode>> = combine(
    combine(
        playbackDelegate.activeRssEpisode,
        playbackDelegate.interruptedEpisode,
        playbackDelegate.pendingReturnEpisode,
        playbackDelegate.waitingList
    ) { active, interrupted, pendingReturn, queue ->
        ActiveContinuePlaybackSlice(active, interrupted, pendingReturn, queue)
    },
    combine(
        playlistDelegate.continueListening,
        lastPlaybackStateFlow,
        liveSyncDelegate.completedEpisodeIds,
        playbackDelegate.playbackPositionMs,
        playbackDelegate.playbackDurationMs
    ) { roomContinue, lastState, completedIds, posMs, durMs ->
        LibraryContinueSlice(roomContinue, lastState, completedIds, posMs, durMs)
    }
) { p1, p2 ->
    ContinueListeningMerger.merge(
        activeEpisode = p1.active,
        activePositionMs = p2.livePosMs,
        activeDurationMs = p2.liveDurMs,
        interrupted = p1.interrupted,
        pendingReturn = p1.pendingReturn,
        waitingList = p1.queue,
        roomContinueListening = p2.roomContinue,
        lastPlaybackState = p2.lastState,
        completedEpisodeIds = p2.completedIds
    )
}

object ContinueListeningMerger {
    private fun isFinished(ep: PodcastEpisode, posMs: Long, durMs: Long, completedIds: Set<String>): Boolean {
        if (ep.id in completedIds || ep.isListened) return true
        val effectiveDur = maxOf(durMs, ep.fullDurationMs)
        return effectiveDur > 0L && posMs >= (effectiveDur * 0.95f).toLong()
    }

    fun merge(
        activeEpisode: PodcastEpisode?,
        activePositionMs: Long,
        activeDurationMs: Long,
        interrupted: InterruptedEpisodeState?,
        pendingReturn: InterruptedEpisodeState?,
        waitingList: List<PodcastEpisode>,
        roomContinueListening: List<PodcastEpisode>,
        lastPlaybackState: Triple<String, Long, ActiveEpisodeSnapshotDto?>?,
        completedEpisodeIds: Set<String>
    ): List<PodcastEpisode> {
        val merged = mutableListOf<PodcastEpisode>()
        val seenIds = HashSet<String>()

        fun addCandidate(ep: PodcastEpisode?, overridePosMs: Long? = null, allowWithoutFinishCheck: Boolean = false) {
            if (ep == null || ep.id.isBlank() || ep.id in seenIds) return
            val pos = overridePosMs?.coerceAtLeast(0L) ?: ep.playbackPositionMs.coerceAtLeast(0L)
            val dur = if (ep.id == activeEpisode?.id) maxOf(activeDurationMs, ep.fullDurationMs) else ep.fullDurationMs
            if (!allowWithoutFinishCheck && isFinished(ep, pos, dur, completedEpisodeIds)) return
            if (allowWithoutFinishCheck && (ep.id in completedEpisodeIds || ep.isListened)) return
            seenIds.add(ep.id)
            merged.add(
                if (pos > 0L && pos != ep.playbackPositionMs || (dur > 0L && ep.fullDurationMs <= 0L)) {
                    ep.copy(playbackPositionMs = pos, fullDurationMs = dur)
                } else {
                    ep
                }
            )
        }

        // 1. Active episode
        activeEpisode?.let { ep ->
            addCandidate(ep, overridePosMs = maxOf(activePositionMs, ep.playbackPositionMs))
        }

        // 2. Interrupted / pending-return episodes
        interrupted?.let { addCandidate(it.episode, overridePosMs = it.positionMs) }
        pendingReturn?.let { addCandidate(it.episode, overridePosMs = it.positionMs) }

        // 3. Entire waiting queue (includes items added from For You, Discover, Channel Details, etc.)
        waitingList.forEach { queuedEp ->
            addCandidate(queuedEp, allowWithoutFinishCheck = true)
        }

        // 4. Room in-progress episodes
        roomContinueListening.forEach { roomEp ->
            addCandidate(roomEp)
        }

        // 5. Fallback snapshot from lastPlaybackState in case Room lookup lags or crash interrupted DB write
        if (lastPlaybackState != null) {
            val (lastId, lastPos, snap) = lastPlaybackState
            if (lastId.isNotBlank() && lastId !in seenIds && snap != null && snap.id == lastId) {
                addCandidate(snap.toPodcastEpisode(lastPos), overridePosMs = lastPos)
            }
        }

        return merged
    }
}
