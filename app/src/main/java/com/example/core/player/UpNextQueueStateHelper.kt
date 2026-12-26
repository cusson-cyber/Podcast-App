package com.example.core.player

import androidx.compose.runtime.Immutable
import com.example.data.database.PodcastEpisode

@Immutable
data class InterruptedEpisodeState(
    val episode: PodcastEpisode,
    val positionMs: Long = 0L
)

@Immutable
data class UpNextQueueState(
    val currentEpisode: PodcastEpisode? = null,
    val waitingList: List<PodcastEpisode> = emptyList(),
    val previousEpisodes: List<PodcastEpisode> = emptyList(),
    val interrupted: InterruptedEpisodeState? = null
)

data class EnqueueActionResult(
    val waitingList: List<PodcastEpisode>,
    val alreadyInQueue: Boolean,
    val changed: Boolean
)

object UpNextQueueStateHelper {
    const val MAX_PREVIOUS_SIZE = 30

    fun enqueuePlayNext(
        waitingList: List<PodcastEpisode>,
        episode: PodcastEpisode
    ): EnqueueActionResult {
        val existingIdx = waitingList.indexOfFirst { it.id == episode.id }
        if (existingIdx == 0) {
            return EnqueueActionResult(
                waitingList = waitingList,
                alreadyInQueue = true,
                changed = false
            )
        }
        val filtered = waitingList.filterNot { it.id == episode.id }
        return EnqueueActionResult(
            waitingList = listOf(episode) + filtered,
            alreadyInQueue = existingIdx > 0,
            changed = true
        )
    }

    fun enqueuePlayLast(
        waitingList: List<PodcastEpisode>,
        episode: PodcastEpisode
    ): EnqueueActionResult {
        if (waitingList.any { it.id == episode.id }) {
            return EnqueueActionResult(
                waitingList = waitingList,
                alreadyInQueue = true,
                changed = false
            )
        }
        return EnqueueActionResult(
            waitingList = waitingList + episode,
            alreadyInQueue = false,
            changed = true
        )
    }

    fun moveItem(
        waitingList: List<PodcastEpisode>,
        fromIndex: Int,
        toIndex: Int
    ): List<PodcastEpisode> {
        if (fromIndex !in waitingList.indices || toIndex !in waitingList.indices || fromIndex == toIndex) {
            return waitingList
        }
        val mutable = waitingList.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        return mutable
    }

    fun removeEpisodeFromWaitingList(
        waitingList: List<PodcastEpisode>,
        episodeId: String?
    ): List<PodcastEpisode> {
        if (episodeId.isNullOrBlank()) return waitingList
        return waitingList.filterNot { it.id == episodeId }
    }

    fun pushPrevious(
        previousEpisodes: List<PodcastEpisode>,
        episode: PodcastEpisode?,
        excludeId: String? = null,
        maxSize: Int = MAX_PREVIOUS_SIZE
    ): List<PodcastEpisode> {
        if (episode == null || episode.id.isBlank() || episode.id == excludeId) {
            return previousEpisodes
        }
        val updated = mutableListOf(episode)
        for (item in previousEpisodes) {
            if (item.id != episode.id && updated.size < maxSize) {
                updated.add(item)
            }
        }
        return updated
    }

    fun onPlayEpisodeNow(
        state: UpNextQueueState,
        newEpisode: PodcastEpisode
    ): UpNextQueueState {
        val nextWaiting = state.waitingList.filterNot { it.id == newEpisode.id }
        val nextPrevious = pushPrevious(
            previousEpisodes = state.previousEpisodes,
            episode = state.currentEpisode,
            excludeId = newEpisode.id
        )
        return UpNextQueueState(
            currentEpisode = newEpisode,
            waitingList = nextWaiting,
            previousEpisodes = nextPrevious,
            interrupted = null
        )
    }

    fun onPlayFromQueue(
        state: UpNextQueueState,
        queuedEpisode: PodcastEpisode
    ): UpNextQueueState {
        val nextWaiting = state.waitingList.filterNot { it.id == queuedEpisode.id }
        val nextPrevious = pushPrevious(
            previousEpisodes = state.previousEpisodes,
            episode = state.currentEpisode,
            excludeId = queuedEpisode.id
        )
        return UpNextQueueState(
            currentEpisode = queuedEpisode,
            waitingList = nextWaiting,
            previousEpisodes = nextPrevious,
            interrupted = null
        )
    }

    fun onSkipToNextInQueue(
        state: UpNextQueueState
    ): Pair<UpNextQueueState, PodcastEpisode?> {
        val next = state.waitingList.firstOrNull() ?: return state to null
        val nextWaiting = state.waitingList.drop(1)
        val nextPrevious = pushPrevious(
            previousEpisodes = state.previousEpisodes,
            episode = state.currentEpisode,
            excludeId = next.id
        )
        return UpNextQueueState(
            currentEpisode = next,
            waitingList = nextWaiting,
            previousEpisodes = nextPrevious,
            interrupted = null
        ) to next
    }

    fun onQueueAutoAdvance(
        state: UpNextQueueState,
        finishedEpisode: PodcastEpisode?,
        nextEpisode: PodcastEpisode
    ): UpNextQueueState {
        val nextWaiting = state.waitingList.filterNot {
            it.id == nextEpisode.id || (finishedEpisode != null && it.id == finishedEpisode.id)
        }
        val completedEp = finishedEpisode ?: state.currentEpisode
        val nextPrevious = pushPrevious(
            previousEpisodes = state.previousEpisodes,
            episode = completedEp,
            excludeId = nextEpisode.id
        )
        return UpNextQueueState(
            currentEpisode = nextEpisode,
            waitingList = nextWaiting,
            previousEpisodes = nextPrevious,
            interrupted = null
        )
    }

    fun onPlayPreviousEpisode(
        state: UpNextQueueState,
        currentPositionMs: Long,
        targetEpisode: PodcastEpisode? = null
    ): Pair<UpNextQueueState, PodcastEpisode?> {
        val chosen = targetEpisode ?: state.previousEpisodes.firstOrNull() ?: return state to null
        val filteredPrevious = state.previousEpisodes.filterNot { it.id == chosen.id }
        val existingInterrupted = state.interrupted
        val nextInterrupted: InterruptedEpisodeState?
        val nextPrevious: List<PodcastEpisode>

        if (existingInterrupted == null) {
            nextInterrupted = state.currentEpisode
                ?.takeIf { it.id != chosen.id }
                ?.let { InterruptedEpisodeState(episode = it, positionMs = currentPositionMs.coerceAtLeast(0L)) }
            nextPrevious = filteredPrevious
        } else {
            nextInterrupted = existingInterrupted.takeIf { it.episode.id != chosen.id }
            nextPrevious = pushPrevious(
                previousEpisodes = filteredPrevious,
                episode = state.currentEpisode,
                excludeId = chosen.id
            )
        }

        return UpNextQueueState(
            currentEpisode = chosen,
            waitingList = state.waitingList, // Never altered when playing from Anterior
            previousEpisodes = nextPrevious,
            interrupted = nextInterrupted
        ) to chosen
    }

    fun onReturnToInterruptedEpisode(
        state: UpNextQueueState,
        finishedEpisode: PodcastEpisode? = null
    ): Pair<UpNextQueueState, InterruptedEpisodeState?> {
        val interrupted = state.interrupted ?: return state to null
        val nextWaiting = removeEpisodeFromWaitingList(state.waitingList, finishedEpisode?.id)
        val nextPrevious = pushPrevious(
            previousEpisodes = state.previousEpisodes,
            episode = state.currentEpisode,
            excludeId = interrupted.episode.id
        )
        return UpNextQueueState(
            currentEpisode = interrupted.episode,
            waitingList = nextWaiting,
            previousEpisodes = nextPrevious,
            interrupted = null
        ) to interrupted
    }
}
