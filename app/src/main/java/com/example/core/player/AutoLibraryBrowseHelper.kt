package com.example.core.player

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import com.example.data.UserPreferencesRepository
import com.example.data.database.AppDatabase
import com.example.data.database.PodcastEpisode
import com.example.data.repository.DownloadManager
import kotlinx.coroutines.flow.first
import java.io.File

internal object AutoLibraryBrowseHelper {

    suspend fun loadChildrenForParent(context: Context, parentId: String): List<MediaItem> {
        val db = AppDatabase.getDatabase(context)
        val dm = DownloadManager(context)
        val prefs = UserPreferencesRepository(context)

        return when {
            parentId == AndroidAutoLibraryTree.NODE_ROOT -> {
                val downloadsCount = db.episodeDao().getOfflineEpisodes().first().size
                val queueCount = PlaybackManager.queue.value.size.takeIf { it > 0 }
                    ?: prefs.queueFlow.first().size
                val forYouCount = db.episodeDao().getAllEpisodes().first().size
                val subsCount = db.podcastChannelDao().getSubscribedChannels().first().size
                AndroidAutoLibraryTree.buildTopLevelFolders(
                    downloadsCount = downloadsCount,
                    queueCount = queueCount,
                    forYouCount = forYouCount,
                    subscriptionsCount = subsCount
                )
            }
            parentId == AndroidAutoLibraryTree.NODE_DOWNLOADS -> {
                db.episodeDao().getOfflineEpisodes().first()
                    .filter { dm.isDownloaded(it) || it.isDownloaded || it.isSavedForOffline }
                    .map { episodeToPlayableItem(it, dm) }
            }
            parentId == AndroidAutoLibraryTree.NODE_QUEUE -> {
                val liveQueue = PlaybackManager.queue.value
                val queueEpisodes = if (liveQueue.isNotEmpty()) {
                    liveQueue
                } else {
                    prefs.queueFlow.first().mapNotNull { id -> db.episodeDao().getEpisodeById(id) }
                }
                queueEpisodes.map { episodeToPlayableItem(it, dm) }
            }
            parentId == AndroidAutoLibraryTree.NODE_FOR_YOU -> {
                val allEpisodes = db.episodeDao().getAllEpisodes().first()
                val historyIds = prefs.historyEpisodeIdsFlow.first()
                val dislikedShows = prefs.blacklistedShowIdsFlow.first()
                val completedIds = prefs.completedEpisodeIdsFlow.first()
                val behaviorProfile = prefs.userBehaviorProfileFlow.first()
                val selectedTopic = prefs.selectedTopicFlow.first()
                val preferredTopics = buildList {
                    if (!selectedTopic.isNullOrBlank()) add(selectedTopic)
                    addAll(
                        behaviorProfile.categoryWeights.entries
                            .sortedByDescending { it.value }
                            .take(4)
                            .map { it.key }
                    )
                }
                AndroidAutoLibraryTree.resolveForYouCandidates(
                    allEpisodes = allEpisodes,
                    historyIds = historyIds,
                    dislikedShowIds = dislikedShows,
                    completedIds = completedIds,
                    preferredTopics = preferredTopics
                ).take(40).map { episodeToPlayableItem(it, dm) }
            }
            parentId == AndroidAutoLibraryTree.NODE_SUBSCRIPTIONS -> {
                db.podcastChannelDao().getSubscribedChannels().first()
                    .map { AndroidAutoLibraryTree.channelToFolderItem(it) }
            }
            parentId.startsWith(AndroidAutoLibraryTree.CHANNEL_PREFIX) -> {
                val feedUrl = AndroidAutoLibraryTree.decodeChannelFeedUrl(parentId) ?: return emptyList()
                db.episodeDao().getEpisodesByFeedUrl(feedUrl).first()
                    .map { episodeToPlayableItem(it, dm) }
            }
            else -> emptyList()
        }
    }

    suspend fun resolveMediaItemById(context: Context, mediaId: String): MediaItem? {
        val db = AppDatabase.getDatabase(context)
        val dm = DownloadManager(context)
        return when {
            mediaId == AndroidAutoLibraryTree.NODE_ROOT -> AndroidAutoLibraryTree.buildRootItem()
            mediaId == AndroidAutoLibraryTree.NODE_DOWNLOADS ->
                AndroidAutoLibraryTree.buildCategoryFolder(mediaId, "Transferências", "Episódios offline")
            mediaId == AndroidAutoLibraryTree.NODE_QUEUE ->
                AndroidAutoLibraryTree.buildCategoryFolder(mediaId, "Fila", "Fila de reprodução")
            mediaId == AndroidAutoLibraryTree.NODE_FOR_YOU ->
                AndroidAutoLibraryTree.buildCategoryFolder(mediaId, "Para Você", "Recomendações personalizadas")
            mediaId == AndroidAutoLibraryTree.NODE_SUBSCRIPTIONS ->
                AndroidAutoLibraryTree.buildCategoryFolder(mediaId, "Subscrições", "Os seus podcasts")
            mediaId.startsWith(AndroidAutoLibraryTree.CHANNEL_PREFIX) -> {
                val feedUrl = AndroidAutoLibraryTree.decodeChannelFeedUrl(mediaId) ?: return null
                db.podcastChannelDao().getChannelByUrl(feedUrl)?.let {
                    AndroidAutoLibraryTree.channelToFolderItem(it)
                }
            }
            else -> {
                val epId = AndroidAutoLibraryTree.decodeEpisodeId(mediaId)
                val episode = PlaybackManager.activeEpisodeState.value?.takeIf { it.id == epId }
                    ?: PlaybackManager.queue.value.firstOrNull { it.id == epId }
                    ?: db.episodeDao().getEpisodeById(epId)
                episode?.let { episodeToPlayableItem(it, dm) }
            }
        }
    }

    suspend fun resolveEpisodesFromMediaItems(
        context: Context,
        mediaItems: List<MediaItem>
    ): List<PodcastEpisode> {
        val db = AppDatabase.getDatabase(context)
        val results = mutableListOf<PodcastEpisode>()
        for (item in mediaItems) {
            val rawId = item.mediaId
            val queryText = item.requestMetadata.searchQuery
            if (!queryText.isNullOrBlank()) {
                val matches = AndroidAutoLibraryTree.filterSearchMatches(
                    db.episodeDao().getAllEpisodes().first(),
                    queryText
                )
                results.addAll(matches.take(10))
                continue
            }
            val epId = AndroidAutoLibraryTree.decodeEpisodeId(rawId)
            val episode = PlaybackManager.activeEpisodeState.value?.takeIf { it.id == epId }
                ?: PlaybackManager.queue.value.firstOrNull { it.id == epId }
                ?: db.episodeDao().getEpisodeById(epId)
            if (episode != null) {
                results.add(episode)
            }
        }
        return results
    }

    fun episodeToPlayableItem(episode: PodcastEpisode, dm: DownloadManager): MediaItem {
        val localFile = episode.localFilePath
            ?.takeIf { it.isNotBlank() }
            ?.let { File(it) }
            ?.takeIf { it.exists() && it.length() > 0L }
            ?: dm.getLocalFileForEpisode(episode.id).takeIf { it.exists() && it.length() > 0L }
        val playableUri = if (localFile != null) Uri.fromFile(localFile).toString() else episode.audioUrl
        return AndroidAutoLibraryTree.episodeToMediaItem(episode, playableUri)
    }
}
