package com.example.core.player

import android.content.Context
import android.util.Log
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.data.repository.CloudSyncRepository
import com.example.data.repository.DownloadManager
import com.example.feature.foryou.LearningEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal object PlaybackPersistenceHelper {

    fun flushListeningTime(
        scope: CoroutineScope,
        repository: CastRepository?,
        userPrefs: UserPreferencesRepository?,
        seconds: Float,
        tag: String
    ) {
        if (seconds < 0.5f) return
        val now = System.currentTimeMillis()
        scope.launch(Dispatchers.IO) {
            try {
                repository?.incrementListeningTime(seconds)
                userPrefs?.recordListeningTime(seconds, now)
            } catch (e: Exception) {
                Log.w(tag, "Failed to flush listening time", e)
            }
        }
    }

    fun recordProgressAsync(
        scope: CoroutineScope,
        repository: CastRepository?,
        userPrefs: UserPreferencesRepository?,
        episode: PodcastEpisode,
        positionMs: Long,
        nonCancellable: Boolean = false
    ) {
        val coroutineContext = if (nonCancellable) NonCancellable + Dispatchers.IO else Dispatchers.IO
        scope.launch(coroutineContext) {
            runCatching {
                repository?.recordEpisodeProgress(episode, positionMs)
                userPrefs?.savePlaybackState(
                    episodeId = episode.id,
                    positionMs = positionMs,
                    snapshot = ActiveEpisodeSnapshotDto.fromEpisode(episode)
                )
            }
        }
    }

    fun updateSimpleProgressAsync(
        scope: CoroutineScope,
        repository: CastRepository?,
        userPrefs: UserPreferencesRepository?,
        episode: PodcastEpisode,
        positionMs: Long
    ) {
        scope.launch(Dispatchers.IO) {
            repository?.updateEpisodeProgress(episode.id, positionMs)
            userPrefs?.savePlaybackState(
                episodeId = episode.id,
                positionMs = positionMs,
                snapshot = ActiveEpisodeSnapshotDto.fromEpisode(episode)
            )
        }
    }

    fun recordPlaybackStartedAsync(
        scope: CoroutineScope,
        repository: CastRepository?,
        userPrefs: UserPreferencesRepository?,
        episode: PodcastEpisode,
        startPos: Long
    ) {
        scope.launch(NonCancellable + Dispatchers.IO) {
            runCatching {
                repository?.recordEpisodePlaybackStarted(episode, startPos, System.currentTimeMillis())
                userPrefs?.savePlaybackState(
                    episodeId = episode.id,
                    positionMs = startPos,
                    snapshot = ActiveEpisodeSnapshotDto.fromEpisode(episode)
                )
            }
        }
    }

    suspend fun recordPlaybackStartAndHistory(
        userPrefs: UserPreferencesRepository?,
        repository: CastRepository?,
        episode: PodcastEpisode,
        positionMs: Long
    ) {
        val now = System.currentTimeMillis()
        userPrefs?.addToHistory(episode.id)
        userPrefs?.saveHistoryEpisodeSnapshot(episode)
        runCatching {
            repository?.recordEpisodePlaybackStarted(episode, positionMs, now)
        }
    }

    fun handleEpisodeCompletion(
        scope: CoroutineScope,
        context: Context,
        repository: CastRepository?,
        userPrefs: UserPreferencesRepository?,
        finishedEp: PodcastEpisode,
        completedPos: Long,
        onMarkListenedInUi: (PodcastEpisode) -> Unit,
        onAutoDeletedInUi: (PodcastEpisode) -> Unit,
        onDownloadsUpdated: () -> Unit,
        tag: String
    ) {
        val appCtx = context.applicationContext
        scope.launch(NonCancellable + Dispatchers.IO) {
            try {
                repository?.recordEpisodePlaybackStarted(finishedEp, completedPos, System.currentTimeMillis())
                repository?.markEpisodeListened(finishedEp.id)
                userPrefs?.markEpisodeCompleted(finishedEp.id)
                val autoDelete = userPrefs?.autoDeleteCompletedDownloadsFlow?.first() == true
                if (autoDelete) {
                    val dm = DownloadManager(appCtx)
                    val dbEp = repository?.getEpisodeById(finishedEp.id) ?: finishedEp
                    if (dm.isDownloaded(dbEp) || dbEp.isDownloaded) {
                        dm.deleteDownload(dbEp)
                        CloudSyncRepository.getInstance(appCtx).syncDownloadedEpisode(finishedEp.id, false)
                        withContext(Dispatchers.Main) {
                            onAutoDeletedInUi(finishedEp)
                        }
                        onDownloadsUpdated()
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        onMarkListenedInUi(finishedEp)
                    }
                }
            } catch (e: Exception) {
                Log.w(tag, "Failed handling episode completion / auto-delete", e)
            }
        }
    }

    fun trackLearningProgress(
        scope: CoroutineScope,
        userPrefs: UserPreferencesRepository?,
        episode: PodcastEpisode,
        ratio: Float
    ) {
        scope.launch(Dispatchers.IO) {
            userPrefs?.let { prefs ->
                val profile = prefs.userBehaviorProfileFlow.first()
                val updated = LearningEngine.onEpisodeProgress(
                    profile = profile,
                    episodeId = episode.id,
                    category = episode.topic,
                    feedUrl = episode.feedUrl,
                    completionRatio = ratio
                )
                prefs.updateUserBehaviorProfile(updated)
            }
        }
    }

    fun toggleFavoriteEpisode(
        scope: CoroutineScope,
        context: Context,
        repository: CastRepository?,
        userPrefs: UserPreferencesRepository?,
        episode: PodcastEpisode,
        onStateUpdated: (PodcastEpisode) -> Unit
    ) {
        val isLiked = !episode.isLiked
        val updated = episode.copy(isLiked = isLiked)
        onStateUpdated(updated)
        PlaybackManager.updateNotificationThrottled(context)

        scope.launch(Dispatchers.IO) {
            runCatching {
                if (repository != null) {
                    val existing = repository.getEpisodeById(episode.id)
                    if (existing == null) {
                        repository.insertEpisode(updated)
                    } else {
                        repository.toggleLikeEpisode(episode.id)
                    }
                }
                userPrefs?.savePlaybackState(
                    episodeId = updated.id,
                    positionMs = PlaybackManager.currentPositionMs.value,
                    snapshot = ActiveEpisodeSnapshotDto.fromEpisode(updated)
                )
            }

            if (isLiked) {
                runCatching {
                    userPrefs?.let { prefs ->
                        val profile = prefs.userBehaviorProfileFlow.first()
                        val behaviorUpdated = LearningEngine.onLike(
                            profile = profile,
                            episodeId = episode.id,
                            category = episode.topic,
                            feedUrl = episode.feedUrl
                        )
                        prefs.updateUserBehaviorProfile(behaviorUpdated)
                        CloudSyncRepository.getInstance(context).uploadBackup()
                    }
                }
            }
        }
    }

    fun toggleSaveCurrentEpisode(
        scope: CoroutineScope,
        context: Context,
        repository: CastRepository?,
        episode: PodcastEpisode,
        onActiveEpisodeUpdated: (PodcastEpisode) -> Unit
    ) {
        scope.launch(Dispatchers.IO) {
            val dm = DownloadManager(context.applicationContext)
            val syncRepo = CloudSyncRepository.getInstance(context.applicationContext)
            val prefs = UserPreferencesRepository(context.applicationContext)
            val dbEp = repository?.getEpisodeById(episode.id) ?: episode
            if (dm.isDownloaded(dbEp)) {
                dm.deleteDownload(dbEp)
                syncRepo.syncDownloadedEpisode(dbEp.id, false)
            } else {
                val wifiOnly = prefs.downloadWifiOnlyFlow.first()
                val ok = dm.downloadEpisode(dbEp, wifiOnly = wifiOnly)
                if (ok) {
                    syncRepo.syncDownloadedEpisode(dbEp.id, true)
                }
            }
            val nowDownloaded = dm.isDownloaded(dbEp)
            val updated = repository?.getEpisodeById(episode.id) ?: episode.copy(
                isDownloaded = nowDownloaded,
                isSavedForOffline = nowDownloaded,
                localFilePath = if (nowDownloaded) dm.getLocalFileForEpisode(episode.id).absolutePath else null
            )
            withContext(Dispatchers.Main) {
                onActiveEpisodeUpdated(updated)
                PlaybackArtworkAndWidgets.updateAllWidgets(context)
                PodcastPlaybackService.updateNotification(context, allowStartService = false)
            }
        }
    }
}
