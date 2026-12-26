package com.example.ui.viewmodel

import android.app.Application
import com.example.data.database.AppDatabase
import com.example.data.database.EpisodeTriageState
import com.example.data.database.NewEpisodeRouting
import com.example.data.database.PodcastEpisode
import com.example.data.repository.PodcastPlaybackProfileRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TriageUndoRecord(
    val episode: PodcastEpisode,
    val previousState: EpisodeTriageState,
    val previousTriagedAtMs: Long,
    val addedToQueue: Boolean,
    val label: String
)

class EpisodeTriageCoordinator(
    private val application: Application,
    private val scope: CoroutineScope,
    private val playNextInQueue: (PodcastEpisode) -> Boolean,
    private val addToQueue: (PodcastEpisode) -> Boolean,
    private val removeFromQueue: (PodcastEpisode) -> Unit,
    private val isActiveEpisode: (String) -> Boolean
) {
    private val episodeDao by lazy { AppDatabase.getDatabase(application).episodeDao() }
    private val profileRepo by lazy { PodcastPlaybackProfileRepository.getInstance(application) }

    val inboxEpisodes: StateFlow<List<PodcastEpisode>> =
        episodeDao.observeInboxEpisodes()
            .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val inboxCount: StateFlow<Int> =
        episodeDao.observeInboxCount()
            .stateIn(scope, SharingStarted.WhileSubscribed(5000), 0)

    val archivedEpisodes: StateFlow<List<PodcastEpisode>> =
        episodeDao.observeArchivedEpisodes()
            .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val archivedEpisodeIds: StateFlow<Set<String>> =
        episodeDao.observeArchivedEpisodeIds()
            .map { it.toSet() }
            .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptySet())

    private val _lastUndo = MutableStateFlow<TriageUndoRecord?>(null)
    val lastUndo: StateFlow<TriageUndoRecord?> = _lastUndo.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun triagePlayNext(episode: PodcastEpisode) {
        val previousState = EpisodeTriageState.fromStorage(episode.triageState)
        val previousTs = episode.triagedAtMs
        val added = playNextInQueue(episode)
        scope.launch(Dispatchers.IO) {
            episodeDao.updateTriageState(
                id = episode.id,
                state = EpisodeTriageState.QUEUED.storageValue,
                timestampMs = System.currentTimeMillis()
            )
            _lastUndo.value = TriageUndoRecord(
                episode = episode,
                previousState = previousState,
                previousTriagedAtMs = previousTs,
                addedToQueue = added,
                label = "Enviado para o topo da fila"
            )
            _messages.tryEmit("Enviado para o topo da fila")
        }
    }

    fun triagePlayLast(episode: PodcastEpisode) {
        val previousState = EpisodeTriageState.fromStorage(episode.triageState)
        val previousTs = episode.triagedAtMs
        val added = addToQueue(episode)
        scope.launch(Dispatchers.IO) {
            episodeDao.updateTriageState(
                id = episode.id,
                state = EpisodeTriageState.QUEUED.storageValue,
                timestampMs = System.currentTimeMillis()
            )
            _lastUndo.value = TriageUndoRecord(
                episode = episode,
                previousState = previousState,
                previousTriagedAtMs = previousTs,
                addedToQueue = added,
                label = "Adicionado ao fim da fila"
            )
            _messages.tryEmit("Adicionado ao fim da fila")
        }
    }

    fun triageArchive(episode: PodcastEpisode) {
        val previousState = EpisodeTriageState.fromStorage(episode.triageState)
        val previousTs = episode.triagedAtMs
        if (!isActiveEpisode(episode.id)) {
            removeFromQueue(episode)
        }
        scope.launch(Dispatchers.IO) {
            episodeDao.updateTriageState(
                id = episode.id,
                state = EpisodeTriageState.ARCHIVED.storageValue,
                timestampMs = System.currentTimeMillis()
            )
            _lastUndo.value = TriageUndoRecord(
                episode = episode,
                previousState = previousState,
                previousTriagedAtMs = previousTs,
                addedToQueue = false,
                label = "Episódio arquivado"
            )
            _messages.tryEmit("Episódio arquivado")
        }
    }

    fun toggleArchive(episode: PodcastEpisode) {
        val isArchived = episode.id in archivedEpisodeIds.value ||
            EpisodeTriageState.fromStorage(episode.triageState) == EpisodeTriageState.ARCHIVED
        if (isArchived) {
            val restoredState = if (episode.isListened) EpisodeTriageState.NONE else EpisodeTriageState.INBOX
            scope.launch(Dispatchers.IO) {
                episodeDao.updateTriageState(
                    id = episode.id,
                    state = restoredState.storageValue,
                    timestampMs = System.currentTimeMillis()
                )
                _messages.tryEmit("Removido do arquivo")
            }
        } else {
            triageArchive(episode)
        }
    }

    fun restoreLastUndo() {
        val undo = _lastUndo.value ?: return
        _lastUndo.value = null
        if (undo.addedToQueue && !isActiveEpisode(undo.episode.id)) {
            removeFromQueue(undo.episode)
        }
        scope.launch(Dispatchers.IO) {
            episodeDao.updateTriageState(
                id = undo.episode.id,
                state = undo.previousState.storageValue,
                timestampMs = undo.previousTriagedAtMs
            )
            _messages.tryEmit("Ação desfeita")
        }
    }

    fun clearUndo() {
        _lastUndo.value = null
    }

    fun applyAutoRoutedEpisodes(
        playNext: List<PodcastEpisode>,
        playLast: List<PodcastEpisode>
    ) {
        if (playNext.isEmpty() && playLast.isEmpty()) return
        scope.launch(Dispatchers.Main) {
            playNext.forEach { playNextInQueue(it) }
            playLast.forEach { addToQueue(it) }
        }
    }

    suspend fun applyRoutingRuleToPendingInbox(
        feedUrl: String,
        routing: NewEpisodeRouting
    ): Int = withContext(Dispatchers.IO) {
        if (feedUrl.isBlank() || routing == NewEpisodeRouting.INBOX) return@withContext 0
        val pending = episodeDao.getPendingInboxByFeedUrl(feedUrl)
        if (pending.isEmpty()) return@withContext 0
        val nowMs = System.currentTimeMillis()
        when (routing) {
            NewEpisodeRouting.PLAY_NEXT -> {
                episodeDao.updateTriageStatesBulk(pending.map { it.id }, EpisodeTriageState.QUEUED.storageValue, nowMs)
                withContext(Dispatchers.Main) {
                    pending.sortedBy { it.pubDateMs }.forEach { playNextInQueue(it) }
                }
            }
            NewEpisodeRouting.PLAY_LAST -> {
                episodeDao.updateTriageStatesBulk(pending.map { it.id }, EpisodeTriageState.QUEUED.storageValue, nowMs)
                withContext(Dispatchers.Main) {
                    pending.sortedByDescending { it.pubDateMs }.forEach { addToQueue(it) }
                }
            }
            NewEpisodeRouting.ARCHIVE -> {
                episodeDao.updateTriageStatesBulk(pending.map { it.id }, EpisodeTriageState.ARCHIVED.storageValue, nowMs)
            }
            NewEpisodeRouting.INBOX -> Unit
        }
        pending.size
    }

    fun archiveAllPending(episodes: List<PodcastEpisode>) {
        val ids = episodes.map { it.id }.filter { it.isNotBlank() }
        if (ids.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            episodeDao.updateTriageStatesBulk(ids, EpisodeTriageState.ARCHIVED.storageValue, System.currentTimeMillis())
            _messages.tryEmit("${ids.size} episódios arquivados")
        }
    }

    suspend fun autoArchiveOnCompleteIfEnabled(episode: PodcastEpisode?) {
        if (episode == null || episode.feedUrl.isBlank()) return
        val profile = runCatching { profileRepo.getProfile(episode.feedUrl) }.getOrNull() ?: return
        if (profile.autoArchiveOnComplete) {
            withContext(Dispatchers.IO) {
                episodeDao.updateTriageState(
                    id = episode.id,
                    state = EpisodeTriageState.ARCHIVED.storageValue,
                    timestampMs = System.currentTimeMillis()
                )
            }
        }
    }
}
