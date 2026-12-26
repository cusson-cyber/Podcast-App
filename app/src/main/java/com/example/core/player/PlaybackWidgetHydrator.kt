package com.example.core.player

import android.content.Context
import android.util.Log
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal object PlaybackWidgetHydrator {

    private const val TAG = "PlaybackWidgetHydrator"
    private val json = Json { ignoreUnknownKeys = true }
    private val asyncMutex = Mutex()

    @Synchronized
    fun ensureInitialized(context: Context) {
        val appCtx = context.applicationContext ?: context
        if (!PlaybackManager.hasInitializedSessionDeps()) {
            runCatching {
                val repo = CastRepository(appCtx)
                PlaybackManager.init(appCtx, repo)
            }.onFailure { e ->
                Log.w(TAG, "Failed lazy PlaybackManager initialization", e)
            }
        }
    }

    fun hydrateSyncIfNeeded(context: Context) {
        val appCtx = context.applicationContext ?: context
        ensureInitialized(appCtx)

        val fastPrefs = runCatching {
            appCtx.getSharedPreferences("user_preferences_fast", Context.MODE_PRIVATE)
        }.getOrNull() ?: return

        if (PlaybackManager.queue.value.isEmpty()) {
            val rawQueueIds = runCatching { fastPrefs.getString("playback_queue", null) }.getOrNull()
            val rawQueueSnaps = runCatching { fastPrefs.getString("queue_episode_snapshots_json", null) }.getOrNull()
            val queueIds = rawQueueIds?.split(",")?.filter { it.isNotBlank() }.orEmpty()
            if (queueIds.isNotEmpty() && !rawQueueSnaps.isNullOrBlank()) {
                val snaps = runCatching {
                    json.decodeFromString<Map<String, ActiveEpisodeSnapshotDto>>(rawQueueSnaps)
                }.getOrDefault(emptyMap())
                val hydrated = queueIds.mapNotNull { id -> snaps[id]?.toPodcastEpisode(0L) }
                if (hydrated.isNotEmpty()) {
                    PlaybackManager.setQueueQuiet(hydrated)
                }
            }
        }

        if (PlaybackManager.activeEpisodeState.value == null && PlaybackManager.mainActiveEpisode.value == null) {
            val lastId = runCatching { fastPrefs.getString("last_episode_id", null) }.getOrNull()
            val lastPos = runCatching { fastPrefs.getLong("playback_position", 0L) }.getOrDefault(0L)
            val rawSnap = runCatching { fastPrefs.getString("last_active_episode_snapshot_json", null) }.getOrNull()
            if (!lastId.isNullOrBlank() && !rawSnap.isNullOrBlank()) {
                val snap = runCatching { json.decodeFromString<ActiveEpisodeSnapshotDto>(rawSnap) }.getOrNull()
                val episode = snap?.takeIf { it.id == lastId }?.toPodcastEpisode(lastPos)
                if (episode != null && isEpisodeUnfinished(episode, lastPos)) {
                    PlaybackManager.restoreSessionIfIdle(appCtx, episode, lastPos)
                }
            }
        }
    }

    suspend fun hydrateAsyncFromStore(context: Context) = asyncMutex.withLock {
        val appCtx = context.applicationContext ?: context
        withContext(Dispatchers.Main.immediate) {
            ensureInitialized(appCtx)
        }
        val repo = PlaybackManager.getRepositoryOrNull() ?: return@withLock
        val prefs = PlaybackManager.getUserPrefsOrNull() ?: UserPreferencesRepository(appCtx)
        val startGen = PlaybackManager.sessionGeneration

        val savedSpeed = runCatching { prefs.playbackSpeedFlow.first() }.getOrNull()
        val completedIds = runCatching { prefs.completedEpisodeIdsFlow.first() }.getOrDefault(emptySet())
        val queueSnapshots = runCatching { prefs.getQueueSnapshots() }.getOrDefault(emptyMap())
        val savedQueueIds = runCatching { prefs.queueFlow.first() }.getOrDefault(emptyList())

        val hydratedQueue = if (savedQueueIds.isNotEmpty() && PlaybackManager.queue.value.isEmpty()) {
            savedQueueIds.mapNotNull { id ->
                runCatching { repo.getEpisodeById(id) }.getOrNull()
                    ?: queueSnapshots[id]?.toPodcastEpisode(0L)
            }
        } else {
            emptyList()
        }

        val currentActive = PlaybackManager.activeEpisodeState.value
        val refreshedCurrent = if (currentActive != null) {
            runCatching { repo.getEpisodeById(currentActive.id) }.getOrNull()
        } else {
            null
        }

        val restoredLast: Pair<PodcastEpisode, Long>? = if (currentActive == null) {
            val lastPlayback = runCatching { prefs.getLastPlaybackState() }.getOrNull()
            val lastId = lastPlayback?.first
            val lastPos = lastPlayback?.second ?: 0L
            if (!lastId.isNullOrBlank() && lastId !in completedIds) {
                val ep = runCatching { repo.getEpisodeById(lastId) }.getOrNull()
                    ?: runCatching { prefs.getLastActiveEpisodeSnapshot() }.getOrNull()
                        ?.takeIf { it.id == lastId }
                        ?.toPodcastEpisode(lastPos)
                if (ep != null && isEpisodeUnfinished(ep, lastPos)) ep to lastPos else null
            } else {
                null
            }
        } else {
            null
        }

        withContext(Dispatchers.Main.immediate) {
            if (savedSpeed != null && PlaybackManager.playbackSpeed.value == 1.0f && savedSpeed != 1.0f) {
                PlaybackManager.setPlaybackSpeed(savedSpeed)
            }
            if (hydratedQueue.isNotEmpty() && PlaybackManager.queue.value.isEmpty()) {
                PlaybackManager.setQueueQuiet(hydratedQueue)
            }
            if (refreshedCurrent != null && PlaybackManager.activeEpisodeState.value?.id == refreshedCurrent.id) {
                PlaybackManager.updateActiveEpisode(refreshedCurrent)
            } else if (restoredLast != null && PlaybackManager.sessionGeneration == startGen) {
                PlaybackManager.restoreSessionIfIdle(appCtx, restoredLast.first, restoredLast.second)
            }
        }
    }

    suspend fun persistQueueFromWidget(context: Context, queue: List<PodcastEpisode>) {
        val appCtx = context.applicationContext ?: context
        val prefs = PlaybackManager.getUserPrefsOrNull() ?: UserPreferencesRepository(appCtx)
        runCatching {
            prefs.updateQueue(queue.map { it.id })
            val existing = prefs.getQueueSnapshots().toMutableMap()
            queue.filter { it.id.isNotBlank() }.forEach { ep ->
                existing[ep.id] = ActiveEpisodeSnapshotDto.fromEpisode(ep)
            }
            prefs.saveQueueSnapshots(existing)
        }.onFailure { e ->
            Log.w(TAG, "Failed persisting queue from widget", e)
        }
    }

    suspend fun persistSpeedFromWidget(context: Context, speed: Float) {
        val appCtx = context.applicationContext ?: context
        val prefs = PlaybackManager.getUserPrefsOrNull() ?: UserPreferencesRepository(appCtx)
        runCatching {
            prefs.updatePlaybackSpeed(speed)
        }.onFailure { e ->
            Log.w(TAG, "Failed persisting playback speed from widget", e)
        }
    }

    private fun isEpisodeUnfinished(episode: PodcastEpisode, positionMs: Long): Boolean {
        if (episode.id.isBlank() || episode.isListened) return false
        val dur = episode.fullDurationMs
        if (dur > 0L && positionMs >= (dur * 0.95f).toLong()) return false
        return true
    }
}
