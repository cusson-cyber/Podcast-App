package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ai.AiCredentialStatus
import com.example.core.player.InterruptedEpisodeState
import com.example.core.player.PlaybackHandoffCandidate
import com.example.data.UserPreferencesRepository
import com.example.data.api.RelatedEpisodeInsights
import com.example.data.database.Bookmark
import com.example.data.database.CollectionFolder
import com.example.data.database.EpisodeChapter
import com.example.data.database.EpisodeEntity
import com.example.data.database.LiveRoom
import com.example.data.database.Playlist
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.database.RadioStationEntity
import com.example.data.database.RssChannel
import com.example.data.database.ScheduledRecordingEntity
import com.example.data.database.SmartFolder
import com.example.data.database.SmartFolderWithPodcasts
import com.example.data.database.UserSessionState
import com.example.data.repository.DownloadManager
import com.example.data.repository.LydraSheetRepository
import com.example.feature.foryou.FeedInput
import com.example.feature.foryou.PodcastRecommendation
import com.example.core.player.PlaybackManager
import com.example.data.repository.PodcastPlaybackProfileRepository
import com.example.ui.theme.AppTheme
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class CastViewModel(application: Application) : AndroidViewModel(application) {
    data class ChannelStats(
        val unplayedCount: Int,
        val progress: Float,
        val hasNew: Boolean,
        val lastEpisodePosition: Long = 0L,
        val lastEpisodeDuration: Long = 0L
    )

    data class OpmlImportSummary(
        val totalFound: Int,
        val importedCount: Int,
        val alreadySubscribedCount: Int,
        val failedCount: Int
    )

    private val delegateExceptionHandler = CoroutineExceptionHandler { _, t -> android.util.Log.e("CastViewModel", "Uncaught coroutine error", t) }
    private val delegateScope = CoroutineScope(viewModelScope.coroutineContext + SupervisorJob(viewModelScope.coroutineContext[Job]) + delegateExceptionHandler)
    private val delegates = CastViewModelDelegates(application, delegateScope)

    val lydraSheetRepository: LydraSheetRepository = delegates.lydraSheetRepository
    val userPrefs: UserPreferencesRepository = delegates.userPrefs

    private val storageDelegate get() = delegates.storageDelegate
    private val playbackDelegate get() = delegates.playbackDelegate
    private val bookmarksChaptersDelegate get() = delegates.bookmarksChaptersDelegate
    private val liveSyncDelegate get() = delegates.liveSyncDelegate
    private val radioLiveDelegate get() = delegates.radioLiveDelegate
    private val playlistDelegate get() = delegates.playlistDelegate
    private val channelDelegate get() = delegates.channelDelegate
    private val feedSearchDelegate get() = delegates.feedSearchDelegate
    private val feedDelegate get() = delegates.feedDelegate
    internal val transcriptDelegate get() = delegates.transcriptDelegate
    private val mediaImportDelegate get() = delegates.mediaImportDelegate
    private val aiDelegate get() = delegates.aiDelegate
    private val episodeAiDelegate get() = delegates.episodeAiDelegate
    private val briefingDelegate get() = delegates.briefingDelegate

    // Playlists & Folders
    val manualPlaylists = playlistDelegate.manualPlaylists
    val magicMixes = playlistDelegate.magicMixes
    val isCreatingMagicMix: StateFlow<Boolean> = playlistDelegate.isCreatingMagicMix
    val lastCreatedMagicMix: StateFlow<MagicMixCreatedSummary?> = playlistDelegate.lastCreatedMagicMixSummary
    val continueListening: StateFlow<List<PodcastEpisode>> = buildContinueListeningFlow(
        playbackDelegate, playlistDelegate, liveSyncDelegate, userPrefs.lastPlaybackStateFlow
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recentSubscribed = playlistDelegate.recentSubscribed
    val heardYesterday = playlistDelegate.heardYesterday
    val playlists = playlistDelegate.playlists
    val smartFolders: StateFlow<List<SmartFolder>> = playlistDelegate.smartFolders
    val smartFoldersWithPodcasts: StateFlow<List<SmartFolderWithPodcasts>> = playlistDelegate.smartFoldersWithPodcasts
    val collectionFolders: StateFlow<List<CollectionFolder>> = playlistDelegate.collectionFolders
    internal val folderCustomization: SmartFolderCustomizationCoordinator = playlistDelegate.folderCustomization
    val triage: EpisodeTriageCoordinator get() = delegates.triageCoordinator
    fun createManualPlaylist(name: String) = playlistDelegate.createManualPlaylist(name)
    fun addEpisodeToPlaylist(playlistId: String, episodeId: String) = playlistDelegate.addEpisodeToPlaylist(playlistId, episodeId)
    fun removeEpisodeFromPlaylist(playlistId: String, episodeId: String) = playlistDelegate.removeEpisodeFromPlaylist(playlistId, episodeId)
    fun removeEpisodeFromMagicMix(mixId: String, episodeId: String) = playlistDelegate.removeEpisodeFromMagicMix(mixId, episodeId)
    fun createMagicMix(prompt: String, onMissingCredential: (() -> Unit)? = null, onCompleted: ((Boolean, String) -> Unit)? = null) =
        playlistDelegate.createMagicMix(prompt, onMissingCredential, onCompleted)
    fun createLocalMagicMix(prompt: String, onCompleted: ((Boolean, String) -> Unit)? = null) =
        playlistDelegate.createLocalMagicMix(prompt, onCompleted)
    fun clearLastCreatedMagicMix() = playlistDelegate.clearLastCreatedMagicMix()
    fun saveCuratedMagicMix(title: String, prompt: String, episodes: List<PodcastEpisode>, suggestedShows: List<PodcastChannel> = emptyList(), usedAi: Boolean = true, onCompleted: ((Boolean, String) -> Unit)? = null) =
        playlistDelegate.saveCuratedEpisodesAsMagicMix(title, prompt, episodes, suggestedShows, usedAi, onCompleted)
    fun deleteMagicMix(mixId: String) = playlistDelegate.deleteMagicMix(mixId)
    fun deleteManualPlaylist(playlistId: String) = playlistDelegate.deleteManualPlaylist(playlistId)
    fun createPlaylist(name: String, theme: String, episodes: List<PodcastEpisode>) = playlistDelegate.createPlaylist(name, theme, episodes)
    fun deletePlaylist(playlist: Playlist) = playlistDelegate.deletePlaylist(playlist)
    fun getSmartFolderWithPodcasts(folderId: String): Flow<SmartFolderWithPodcasts?> = playlistDelegate.getSmartFolderWithPodcasts(folderId)
    fun createSmartFolder(title: String, description: String = "", isAutoGenerated: Boolean = false, initialPodcasts: List<String> = emptyList(), ruleJson: String = "") = playlistDelegate.createSmartFolder(title, description, isAutoGenerated, initialPodcasts, ruleJson)
    fun createAutoSmartFolder(theme: String) = playlistDelegate.createAutoSmartFolder(theme)
    fun generateTopSmartFolders() = playlistDelegate.generateTopSmartFolders()
    fun updateSmartFolder(folder: SmartFolder) = playlistDelegate.updateSmartFolder(folder)
    fun deleteSmartFolder(folder: SmartFolder) = playlistDelegate.deleteSmartFolder(folder)
    fun addPodcastToSmartFolder(folderId: String, feedUrl: String) = playlistDelegate.addPodcastToSmartFolder(folderId, feedUrl)
    fun removePodcastFromSmartFolder(folderId: String, feedUrl: String) = playlistDelegate.removePodcastFromSmartFolder(folderId, feedUrl)
    fun autoGroupPodcastsByFolder() = playlistDelegate.autoGroupPodcastsByFolder()
    fun createFolder(name: String) = playlistDelegate.createFolder(name)
    fun deleteFolder(folderId: String) = playlistDelegate.deleteFolder(folderId)
    fun addFeedToFolder(folderId: String, feedUrl: String) = playlistDelegate.addFeedToFolder(folderId, feedUrl)
    fun removeFeedFromFolder(folderId: String, feedUrl: String) = playlistDelegate.removeFeedFromFolder(folderId, feedUrl)

    // Storage & Downloads
    val downloadingEpisodeIds: StateFlow<Set<String>> = storageDelegate.downloadingEpisodeIds
    val isManagingAutoDownloads: StateFlow<Boolean> = storageDelegate.isManagingAutoDownloads
    val autoDownloadSubscribed: StateFlow<Boolean> = storageDelegate.autoDownloadSubscribed
    val maxDownloadsPerChannel: StateFlow<Int> = storageDelegate.maxDownloadsPerChannel
    val autoDeleteCompletedDownloads: StateFlow<Boolean> = storageDelegate.autoDeleteCompletedDownloads
    val storageLimitMB: StateFlow<Int> = storageDelegate.storageLimitMB
    val offlineEpisodes = storageDelegate.offlineEpisodes
    val downloadedEpisodes = storageDelegate.downloadedEpisodes
    val downloadedEpisodeIds = storageDelegate.downloadedEpisodeIds
    val downloadStorageStats: StateFlow<DownloadManager.DownloadStorageStats> = storageDelegate.downloadStorageStats

    fun refreshDownloadStorageStats() = storageDelegate.refreshDownloadStorageStats()
    fun toggleSaveOffline(episodeId: String) = storageDelegate.toggleSaveOffline(episodeId)
    fun toggleSaveOfflineWithEpisode(episode: PodcastEpisode) = storageDelegate.toggleSaveOfflineWithEpisode(episode)
    fun updateAutoDownloadSubscribed(enabled: Boolean) = storageDelegate.updateAutoDownloadSubscribed(enabled)
    fun updateMaxDownloadsPerChannel(limit: Int) = storageDelegate.updateMaxDownloadsPerChannel(limit)
    fun updateAutoDeleteCompletedDownloads(enabled: Boolean) = storageDelegate.updateAutoDeleteCompletedDownloads(enabled)
    fun setStorageLimitMB(limit: Int) = storageDelegate.setStorageLimitMB(limit)
    fun deleteSingleDownload(episode: PodcastEpisode) = storageDelegate.deleteSingleDownload(episode)
    fun deleteChannelDownloads(channelKey: String) = storageDelegate.deleteChannelDownloads(channelKey)
    fun clearCompletedDownloads() = storageDelegate.clearCompletedDownloads()
    fun runSmartStorageCleanup(showToast: Boolean = true) = storageDelegate.runSmartStorageCleanup(showToast)
    fun runAutoDownloadForSubscribedChannels(showToast: Boolean = true) = storageDelegate.runAutoDownloadForSubscribedChannels(showToast)
    fun clearAllOfflineEpisodes() = storageDelegate.clearAllOfflineEpisodes()

    // Playback, Queue, Chapters, Bookmarks & Sharing
    val activeRssEpisode: StateFlow<PodcastEpisode?> = playbackDelegate.activeRssEpisode
    val activeEpisode: StateFlow<PodcastEpisode?> = playbackDelegate.activeEpisode
    val previewEpisode: StateFlow<PodcastEpisode?> = playbackDelegate.previewEpisode
    val isForYouPreview: StateFlow<Boolean> = playbackDelegate.isForYouPreview
    val playbackPositionMs: StateFlow<Long> = playbackDelegate.playbackPositionMs
    val playbackDurationMs: StateFlow<Long> = playbackDelegate.playbackDurationMs
    val isPlaying: StateFlow<Boolean> = playbackDelegate.isPlaying
    val isLoadingAudio: StateFlow<Boolean> = playbackDelegate.isLoadingAudio
    val isPlayingFullEpisode: StateFlow<Boolean> = playbackDelegate.isPlayingFullEpisode
    val isEpisodeCompleted: StateFlow<Boolean> = playbackDelegate.isEpisodeCompleted
    val playbackProgress: StateFlow<Float> = playbackDelegate.playbackProgress
    val playbackSpeed: StateFlow<Float> = playbackDelegate.playbackSpeed
    val volumeBoostGains: StateFlow<Int> = playbackDelegate.volumeBoostGains
    val isTrimSilenceEnabled: StateFlow<Boolean> = playbackDelegate.isTrimSilenceEnabled
    val silenceSavedSeconds: StateFlow<Int> = playbackDelegate.silenceSavedSeconds
    val sleepTimerTimeLeft: StateFlow<Int?> = playbackDelegate.sleepTimerTimeLeft
    val audioError: StateFlow<String?> = playbackDelegate.audioError
    val waitingList: StateFlow<List<PodcastEpisode>> = playbackDelegate.waitingList
    val waitingListIds: StateFlow<Set<String>> = playbackDelegate.waitingListIds
    val previousEpisodes: StateFlow<List<PodcastEpisode>> = playbackDelegate.previousEpisodes
    val interruptedEpisode: StateFlow<InterruptedEpisodeState?> = playbackDelegate.interruptedEpisode
    val pendingReturnEpisode: StateFlow<InterruptedEpisodeState?> = playbackDelegate.pendingReturnEpisode
    val listeningHistory: StateFlow<List<PodcastEpisode>> = playbackDelegate.listeningHistory
    val queueEvents: SharedFlow<String> = playbackDelegate.queueEvents
    val upNextEpisode: StateFlow<PodcastEpisode?> = playbackDelegate.upNextEpisode
    val remainingTime: StateFlow<String> = playbackDelegate.remainingTime
    val episodeChapters: StateFlow<Map<String, List<EpisodeChapter>>> = bookmarksChaptersDelegate.episodeChapters
    val isLoadingChapters: StateFlow<String?> = bookmarksChaptersDelegate.isLoadingChapters
    val bookmarks: StateFlow<List<Bookmark>> = bookmarksChaptersDelegate.bookmarks

    fun clearAudioError() = playbackDelegate.clearAudioError()
    fun stopPlayback() = playbackDelegate.stopPlayback()
    fun autoAdvanceNextEpisode(failedEp: PodcastEpisode? = null) = playbackDelegate.autoAdvanceNextEpisode(failedEp)
    fun selectEpisode(episode: PodcastEpisode) = playbackDelegate.selectEpisode(episode)
    fun playEpisode(episode: PodcastEpisode, forceFull: Boolean = true, initialPosition: Long? = null) = playbackDelegate.playEpisode(episode, forceFull, initialPosition)
    fun playEpisodeNow(episode: PodcastEpisode, forceFull: Boolean = true, initialPosition: Long? = null) = playbackDelegate.playEpisodeNow(episode, forceFull, initialPosition)
    fun playPlaylist(episodes: List<PodcastEpisode>) = playbackDelegate.playPlaylist(episodes)
    fun playForYouPreview(episode: PodcastEpisode) = playbackDelegate.playForYouPreview(episode)
    fun toggleForYouPreviewPlayPause(episode: PodcastEpisode) = playbackDelegate.toggleForYouPreviewPlayPause(episode)
    fun exitForYouPreview() = playbackDelegate.exitForYouPreview()
    fun promoteForYouEpisode(episode: PodcastEpisode, forceFull: Boolean = true) = playbackDelegate.promoteForYouEpisode(episode, forceFull)
    fun transferPlaybackFromFeed(episode: PodcastEpisode) = playbackDelegate.transferPlaybackFromFeed(episode)
    fun togglePlayPause() = playbackDelegate.togglePlayPause()
    fun seekTo(progress: Float) = playbackDelegate.seekTo(progress)
    fun seekToMs(targetMs: Int) = playbackDelegate.seekToMs(targetMs)
    fun skipForward10s() = playbackDelegate.skipForward10s()
    fun skipBackward10s() = playbackDelegate.skipBackward10s()
    fun setPlaybackSpeed(speed: Float) = playbackDelegate.setPlaybackSpeed(speed)
    fun updatePlaybackSpeed(speed: Float) = playbackDelegate.updatePlaybackSpeed(speed)
    fun setVolumeBoostEnabled(enabled: Boolean, gainmB: Int = 2000) = playbackDelegate.setVolumeBoostEnabled(enabled, gainmB)
    fun setTrimSilenceEnabled(enabled: Boolean) = playbackDelegate.setTrimSilenceEnabled(enabled)
    fun startSleepTimer(minutes: Int) = playbackDelegate.startSleepTimer(minutes)
    fun startEndOfEpisodeSleepTimer() = PlaybackManager.startEndOfEpisodeSleepTimer(getApplication())
    fun startEndOfChapterSleepTimer(chapterEndMs: Long) = PlaybackManager.startEndOfChapterSleepTimer(getApplication(), chapterEndMs)
    fun cancelSleepTimer() = playbackDelegate.cancelSleepTimer()
    fun savePodcastPlaybackProfile(feedUrl: String, speed: Float, skipIntroMs: Long, skipOutroMs: Long, routing: String? = null, autoArchive: Boolean? = null) { delegateScope.launch { PodcastPlaybackProfileRepository.getInstance(getApplication()).saveProfile(feedUrl, speed, skipIntroMs, skipOutroMs, routing, autoArchive); PlaybackManager.applyPodcastProfileUpdate(feedUrl, speed) } }
    fun deletePodcastPlaybackProfile(feedUrl: String) { delegateScope.launch { PodcastPlaybackProfileRepository.getInstance(getApplication()).deleteProfile(feedUrl); PlaybackManager.applyPodcastProfileUpdate(feedUrl, null) } }
    fun addToWaitingList(episode: PodcastEpisode): Boolean = playbackDelegate.addToWaitingList(episode)
    fun playNextInQueue(episode: PodcastEpisode): Boolean = playbackDelegate.playNextInQueue(episode)
    fun playFromQueue(episode: PodcastEpisode) = playbackDelegate.playFromQueue(episode)
    fun moveWaitingListItem(fromIndex: Int, toIndex: Int) = playbackDelegate.moveWaitingListItem(fromIndex, toIndex)
    fun moveWaitingListItemUp(index: Int) = playbackDelegate.moveWaitingListItemUp(index)
    fun moveWaitingListItemDown(index: Int) = playbackDelegate.moveWaitingListItemDown(index)
    fun removeFromWaitingList(episode: PodcastEpisode) = playbackDelegate.removeFromWaitingList(episode)
    fun movePreviousEpisodeItem(fromIndex: Int, toIndex: Int) = playbackDelegate.movePreviousEpisodeItem(fromIndex, toIndex)
    fun removeFromPreviousEpisodes(episode: PodcastEpisode) = playbackDelegate.removeFromPreviousEpisodes(episode)
    fun clearWaitingList() = playbackDelegate.clearWaitingList()
    fun shuffleWaitingList() = playbackDelegate.shuffleWaitingList()
    fun skipToNextInQueue(): PodcastEpisode? = playbackDelegate.skipToNextInQueue()
    fun playPreviousEpisode(episode: PodcastEpisode? = null): PodcastEpisode? = playbackDelegate.playPreviousEpisode(episode)
    fun returnToInterruptedEpisode(): Boolean = playbackDelegate.returnToInterruptedEpisode()
    fun clearListeningHistory() = playbackDelegate.clearListeningHistory()
    suspend fun resolveEpisodeById(episodeId: String): PodcastEpisode? = playbackDelegate.resolveEpisodeById(episodeId)
    fun loadChaptersForEpisode(episode: PodcastEpisode, forceRefresh: Boolean = false) = bookmarksChaptersDelegate.loadChaptersForEpisode(episode, forceRefresh)
    fun generateAiChaptersForEpisode(episode: PodcastEpisode, onComplete: ((Int) -> Unit)? = null) =
        bookmarksChaptersDelegate.generateAiChapters(episode, transcriptDelegate.generatedTranscripts.value[episode.id], onComplete)
    fun seekToChapter(episode: PodcastEpisode, chapter: EpisodeChapter) = bookmarksChaptersDelegate.seekToChapter(episode, chapter)
    fun skipToNextChapter(episode: PodcastEpisode): Boolean = bookmarksChaptersDelegate.skipToNextChapter(episode)
    fun skipToPreviousChapter(episode: PodcastEpisode): Boolean = bookmarksChaptersDelegate.skipToPreviousChapter(episode)
    fun addEpisodeBookmark(episode: PodcastEpisode, timestampMs: Long, note: String, onComplete: ((Bookmark) -> Unit)? = null) = bookmarksChaptersDelegate.addEpisodeBookmark(episode, timestampMs, note, onComplete)
    fun updateBookmarkNote(bookmark: Bookmark, newNote: String) = bookmarksChaptersDelegate.updateBookmarkNote(bookmark, newNote)
    fun deleteBookmark(bookmark: Bookmark) = bookmarksChaptersDelegate.deleteBookmark(bookmark)
    fun playBookmark(bookmark: Bookmark, fallbackEpisode: PodcastEpisode? = null) = bookmarksChaptersDelegate.playBookmark(bookmark, fallbackEpisode)
    fun shareBookmark(context: Context, bookmark: Bookmark, fallbackEpisode: PodcastEpisode? = null) = bookmarksChaptersDelegate.shareBookmark(context, bookmark, fallbackEpisode)
    fun shareRecommendation(context: Context, recommendation: PodcastRecommendation, currentPosMs: Long = 0, totalDurationMs: Long = 0) = bookmarksChaptersDelegate.shareRecommendation(context, recommendation, currentPosMs, totalDurationMs)
    fun shareEpisode(context: Context, episode: PodcastEpisode, currentPosMs: Long = 0) = bookmarksChaptersDelegate.shareEpisode(context, episode, currentPosMs)

    // Channels, Library Filtering & RSS Feeds
    val searchQuery: StateFlow<String> = channelDelegate.searchQuery
    val sortOrder: StateFlow<String> = channelDelegate.sortOrder
    val podcastsCustomOrder: StateFlow<List<String>> = channelDelegate.podcastsCustomOrder
    val selectedFolderId: StateFlow<String?> = channelDelegate.selectedFolderId
    val podcastsSelectedCategory: StateFlow<String> = channelDelegate.podcastsSelectedCategory
    val allSubscribedChannels: StateFlow<List<PodcastChannel>> = channelDelegate.allSubscribedChannels
    val subscribedChannels: StateFlow<List<PodcastChannel>> = channelDelegate.subscribedChannels
    val subscribedChannelsAsRss: StateFlow<List<RssChannel>> = channelDelegate.subscribedChannelsAsRss
    val savedRssFeeds: StateFlow<List<RssChannel>> = channelDelegate.savedRssFeeds
    val channelStats: StateFlow<Map<String, ChannelStats>> = channelDelegate.channelStats
    val filteredFeeds: StateFlow<List<RssChannel>> = channelDelegate.filteredFeeds
    val selectedRssFeedUrl: StateFlow<String?> = channelDelegate.selectedRssFeedUrl
    val selectedChannel: StateFlow<PodcastChannel?> = channelDelegate.selectedChannel
    val rssEpisodes: StateFlow<List<PodcastEpisode>> = channelDelegate.rssEpisodes
    val isLoadingRss: StateFlow<Boolean> = channelDelegate.isLoadingRss
    val isRefreshing: StateFlow<Boolean> = channelDelegate.isRefreshing
    val rssError: StateFlow<String?> = channelDelegate.rssError
    val channelCategoryOverrides = channelDelegate.channelCategoryOverrides

    fun setChannelCategoryOverride(channel: PodcastChannel, newCategory: String, originalCategory: String) = channelDelegate.setChannelCategoryOverride(channel, newCategory, originalCategory)
    fun clearChannelCategoryOverride(channel: PodcastChannel) = channelDelegate.clearChannelCategoryOverride(channel)
    fun updateSearchQuery(query: String) = channelDelegate.updateSearchQuery(query)
    fun updateSortOrder(order: String) = channelDelegate.updateSortOrder(order)
    fun reorderSubscribedChannels(fromFeedUrl: String, toFeedUrl: String) = channelDelegate.reorderSubscribedChannels(fromFeedUrl, toFeedUrl)
    fun updateSelectedFolderId(id: String?) = channelDelegate.updateSelectedFolderId(id)
    fun updatePodcastsSelectedCategory(category: String) = channelDelegate.updatePodcastsSelectedCategory(category)
    fun clearPodcastsFilters() = channelDelegate.clearPodcastsFilters()
    fun refreshLibrary() = channelDelegate.refreshLibrary()
    fun clearRssError() = channelDelegate.setRssError(null)
    fun saveRssChannel(channel: RssChannel, onSuccess: (() -> Unit)? = null, onError: ((String) -> Unit)? = null) = channelDelegate.saveRssChannel(channel, onSuccess, onError)
    fun removeSavedRssChannel(feedUrl: String, onSuccess: (() -> Unit)? = null, onError: ((String) -> Unit)? = null) = channelDelegate.removeSavedRssChannel(feedUrl, onSuccess, onError)
    fun selectRssFeed(feedUrl: String) = channelDelegate.selectRssFeed(feedUrl)
    fun addCustomRssFeed(url: String) = channelDelegate.addCustomRssFeed(url)
    fun fetchEpisodesFromRss(feedUrl: String, isBackground: Boolean = false) = channelDelegate.fetchEpisodesFromRss(feedUrl, isBackground)
    fun getEpisodesForPodcast(podcastId: String): Flow<List<EpisodeEntity>> = channelDelegate.getEpisodesForPodcast(podcastId)
    fun toggleSubscribeChannel(creatorName: String, creatorAvatar: String, feedUrl: String, channelId: String = "", category: String = "Inscrito", onSuccess: ((Boolean) -> Unit)? = null, onError: ((String) -> Unit)? = null) = channelDelegate.toggleSubscribeChannel(creatorName, creatorAvatar, feedUrl, channelId, category, onSuccess, onError)
    fun toggleLike(episodeId: String) = channelDelegate.toggleLike(episodeId)
    fun deleteEpisode(episode: PodcastEpisode) = channelDelegate.deleteEpisode(episode)

    // For You Feed, Discovery, Search & Personalization
    val recommendationsForYou = feedDelegate.recommendationsForYou
    val selectedCategory: StateFlow<String> = feedDelegate.selectedCategory
    val userFeedInput: StateFlow<FeedInput> = feedDelegate.userFeedInput
    val feedState: StateFlow<List<PodcastRecommendation>> = feedDelegate.feedState
    val recommendations: StateFlow<List<PodcastRecommendation>> = feedDelegate.recommendations
    val activeRecommendationIndex: StateFlow<Int> = feedDelegate.activeRecommendationIndex
    val forYouPagerResetNonce: StateFlow<Long> = feedDelegate.pagerResetNonce
    val curatedRssFeeds: StateFlow<List<RssChannel>> = feedSearchDelegate.curatedRssFeeds
    val searchResults: StateFlow<List<RssChannel>> = feedSearchDelegate.searchResults
    val isSearchingNetwork: StateFlow<Boolean> = feedSearchDelegate.isSearchingNetwork
    val selectedTopics: StateFlow<Set<String>> = feedDelegate.selectedTopics
    val selectedLanguages: StateFlow<Set<String>> = feedDelegate.selectedLanguages
    val removedEpisodeIds: StateFlow<Set<String>> = feedDelegate.removedEpisodeIds
    val feedEpisodes: StateFlow<List<PodcastEpisode>> = feedDelegate.feedEpisodes

    internal val forYouExternal: CastForYouExternalCoordinator = feedDelegate.externalCoordinator
    fun updateSelectedCategory(category: String) = feedDelegate.updateSelectedCategory(category)
    fun retryForYouExternalFallback() = feedDelegate.retryExternalFallback()
    fun refreshRecommendations() = feedDelegate.refreshRecommendations()
    fun loadMoreForYouSilently() = feedDelegate.loadMoreSilently()
    fun refreshLydraSheetData(forceRefresh: Boolean = true) = feedDelegate.refreshLydraSheetData(forceRefresh)
    fun setActiveRecommendationIndex(index: Int) = feedDelegate.setActiveRecommendationIndex(index)
    fun updateFeedInput(newInput: FeedInput) = feedDelegate.updateFeedInput(newInput)
    fun onEpisodeViewed(episodeId: String) = feedDelegate.onEpisodeViewed(episodeId)
    fun searchPodcastsOnNetwork(query: String) = feedSearchDelegate.searchPodcastsOnNetwork(query)
    fun toggleLikeRecommendation(rec: PodcastRecommendation) = feedDelegate.toggleLikeRecommendation(rec)
    fun toggleSaveRecommendation(rec: PodcastRecommendation) = feedDelegate.toggleSaveRecommendation(rec)
    fun toggleLikeShow(showId: String) = feedDelegate.toggleLikeShow(showId)
    fun dislikeShow(showId: String, category: String = "Geral") = feedDelegate.dislikeShow(showId, category)
    fun toggleTopicPreference(topic: String) = feedDelegate.toggleTopicPreference(topic)
    fun clearTopicPreferences() = feedDelegate.clearTopicPreferences()
    fun toggleLanguagePreference(lang: String) = feedDelegate.toggleLanguagePreference(lang)
    fun clearLanguagePreferences() = feedDelegate.clearLanguagePreferences()
    fun loadMoreEpisodes() = feedDelegate.loadMoreEpisodes()
    internal fun setTestRecommendations(items: List<PodcastRecommendation>) = feedDelegate.setFeedRecommendationsForTest(items)

    // Transcripts & AI Summaries
    val generatedTranscripts: StateFlow<Map<String, String>> = transcriptDelegate.generatedTranscripts
    val transcriptStates = transcriptDelegate.transcriptStates
    val transcriptDataSaverConfirmIds = transcriptDelegate.transcriptDataSaverConfirmIds
    val transcriptInsights: StateFlow<Map<String, String>> = transcriptDelegate.transcriptInsights
    val isTranscribing: StateFlow<String?> = transcriptDelegate.isTranscribing
    val isSummarizingTranscript: StateFlow<String?> = transcriptDelegate.isSummarizingTranscript
    val transcriptErrors: StateFlow<Map<String, String>> = transcriptDelegate.transcriptErrors
    val transcriptProgress: StateFlow<Map<String, com.example.data.rss.TranscriptProgress>> = transcriptDelegate.transcriptProgress
    val isSummarizing: StateFlow<String?> = transcriptDelegate.isSummarizing
    val relatedInsights: StateFlow<Map<String, RelatedEpisodeInsights>> = transcriptDelegate.relatedInsights
    val isLoadingRelated: StateFlow<String?> = transcriptDelegate.isLoadingRelated

    fun generateTranscript(episode: PodcastEpisode, forceRefresh: Boolean = false, bypassDataSaver: Boolean = false, creatorOnly: Boolean = false) =
        transcriptDelegate.generateTranscript(episode, forceRefresh, bypassDataSaver, creatorOnly)
    fun cancelTranscript(episodeId: String) = transcriptDelegate.cancelTranscript(episodeId)
    fun dismissTranscriptDataSaverPrompt(episodeId: String) = transcriptDelegate.dismissDataSaverConfirm(episodeId)
    fun summarizeTranscriptWithGemini(episode: PodcastEpisode) = transcriptDelegate.summarizeTranscriptWithGemini(episode)
    fun loadRelatedInsights(episode: PodcastEpisode, forceRefresh: Boolean = false) = transcriptDelegate.loadRelatedInsights(episode, forceRefresh)
    fun generateRecommendationSummary(recommendation: PodcastRecommendation) = transcriptDelegate.generateRecommendationSummary(recommendation)
    fun generateEpisodeSummary(episode: PodcastEpisode, forceRefresh: Boolean = false) = transcriptDelegate.generateEpisodeSummary(episode, forceRefresh)
    fun generateSummary(episode: PodcastEpisode, forceRefresh: Boolean = false) = transcriptDelegate.generateSummary(episode, forceRefresh)
    // Contextual Episode Q&A & Cached AI Artifacts
    val episodeQaHistories = episodeAiDelegate.qaHistories
    val episodeQaStreamingReplies = episodeAiDelegate.qaStreamingReplies
    val episodeQaLoadingId = episodeAiDelegate.qaLoadingEpisodeId
    val episodeQaErrors = episodeAiDelegate.qaErrors

    fun loadCachedTranscriptAndQa(episodeId: String) {
        transcriptDelegate.loadCachedTranscript(episodeId)
        episodeAiDelegate.loadQaHistory(episodeId)
    }

    fun askEpisodeQuestion(episode: PodcastEpisode, question: String) {
        episodeAiDelegate.askEpisodeQuestion(
            episode = episode,
            question = question,
            transcript = generatedTranscripts.value[episode.id],
            chapters = episodeChapters.value[episode.id].orEmpty()
        )
    }

    fun clearEpisodeQa(episodeId: String) = episodeAiDelegate.clearEpisodeQa(episodeId)

    // Daily Briefing & Smart Queue Builder
    val dailyBriefing = briefingDelegate.dailyBriefing
    val briefingEpisodes = briefingDelegate.briefingEpisodes
    val isLoadingBriefing = briefingDelegate.isLoadingBriefing
    val isSpeakingBriefing = briefingDelegate.isSpeakingBriefing
    val smartQueuePlan = briefingDelegate.smartQueuePlan
    val smartQueuePreviewEpisodes = briefingDelegate.smartQueuePreviewEpisodes
    val isBuildingSmartQueue = briefingDelegate.isBuildingSmartQueue

    fun refreshDailyBriefing(forceRefresh: Boolean = false) = briefingDelegate.refreshDailyBriefing(forceRefresh)
    fun toggleBriefingVoiceReadout() = briefingDelegate.toggleBriefingVoiceReadout()
    fun speakTtsText(text: String) = briefingDelegate.speakText(text)
    fun stopTts() = briefingDelegate.stopBriefingVoice()
    fun playDailyBriefingEpisodes() = briefingDelegate.playDailyBriefingEpisodes()
    fun generateSmartQueuePreview(prompt: String) = briefingDelegate.generateSmartQueuePreview(prompt)
    fun applySmartQueuePreview(replaceExisting: Boolean): Int = briefingDelegate.applySmartQueuePreview(replaceExisting)
    fun clearSmartQueuePreview() = briefingDelegate.clearSmartQueuePreview()

    // AI BYOK / Google OAuth & Magic Mix Assistant
    val aiCredentialStatus: StateFlow<AiCredentialStatus> = aiDelegate.aiCredentialStatus
    val isValidatingAiKey: StateFlow<Boolean> = aiDelegate.isValidatingKey
    val aiConfigFeedback: StateFlow<Pair<Boolean, String>?> = aiDelegate.aiConfigFeedback
    val aiAssistantState: StateFlow<MagicMixAssistantUiState> = aiDelegate.aiAssistantState
    val dynamicMagicMixCards = aiDelegate.dynamicSuggestionCards

    fun refreshMagicMixSuggestions(forceTrendingRefresh: Boolean = false) = aiDelegate.refreshDynamicSuggestions(forceTrendingRefresh)
    fun refreshAiCredentialStatus() = aiDelegate.refreshAiCredentialStatus()
    fun clearAiConfigFeedback() = aiDelegate.clearAiConfigFeedback()
    fun pasteAndSaveClipboardAiKey(clipboardText: String?, onKeyReady: () -> Unit = {}) = aiDelegate.pasteAndSaveClipboardKey(clipboardText, onKeyReady)
    fun saveAndValidateUserAiKey(rawKey: String, onKeyReady: (() -> Unit)? = null) = aiDelegate.saveAndValidateUserApiKey(rawKey, onKeyReady)
    fun testUserAiKey(draftKey: String = "") = aiDelegate.testUserApiKey(draftKey)
    fun clearUserAiKey() = aiDelegate.clearUserApiKey()
    fun askMagicMixAssistant(question: String, libraryContext: String = "") = aiDelegate.askMagicMixAssistant(question, libraryContext)
    fun resetMagicMixAssistantState() = aiDelegate.resetAssistantState()
    // Media Import (YouTube / RSS / OPML)
    val isImportingOpml: StateFlow<Boolean> = mediaImportDelegate.isImportingOpml
    val isExportingOpml: StateFlow<Boolean> = mediaImportDelegate.isExportingOpml

    fun addAndPlayYoutubeVideo(urlOrId: String, context: Context) = mediaImportDelegate.addAndPlayYoutubeVideo(urlOrId, context)
    fun addAndPlayRssFeed(url: String, context: Context) = mediaImportDelegate.addAndPlayRssFeed(url, context)
    fun importOpmlFromUri(context: Context, uri: Uri, onResult: (Result<OpmlImportSummary>) -> Unit) = mediaImportDelegate.importOpmlFromUri(context, uri, onResult)
    fun exportOpmlToUri(context: Context, uri: Uri, onResult: (Result<Int>) -> Unit) = mediaImportDelegate.exportOpmlToUri(context, uri, onResult)
    fun subscribeManualRssFeed(rawUrl: String, onResult: (Result<PodcastChannel>) -> Unit) = mediaImportDelegate.subscribeManualRssFeed(rawUrl, onResult)

    // Preferences, Stats & Cloud Sync
    val isMiniPlayerHiddenForFeed: StateFlow<Boolean> = liveSyncDelegate.isMiniPlayerHiddenForFeed
    val likedEpisodeIds = liveSyncDelegate.likedEpisodeIds
    val savedEpisodeIds = liveSyncDelegate.savedEpisodeIds
    val likedShowIds = liveSyncDelegate.likedShowIds
    val blacklistedShowIds = liveSyncDelegate.blacklistedShowIds
    val completedEpisodeIds = liveSyncDelegate.completedEpisodeIds
    val followedCreatorIds = liveSyncDelegate.followedCreatorIds
    val dislikedShowCounts = liveSyncDelegate.dislikedShowCounts
    val streakDays = liveSyncDelegate.streakDays
    val lastStreakDateMs = liveSyncDelegate.lastStreakDateMs
    val layoutMode = liveSyncDelegate.layoutMode
    val dataSaverEnabled = liveSyncDelegate.dataSaverEnabled
    val downloadWifiOnly = liveSyncDelegate.downloadWifiOnly
    val skipIntroMs = liveSyncDelegate.skipIntroMs
    val skipOutroMs = liveSyncDelegate.skipOutroMs
    val playerToolbarOrder: StateFlow<List<String>> = liveSyncDelegate.playerToolbarOrder
    val historyEpisodeIds = liveSyncDelegate.historyEpisodeIds
    val historyEpisodes = liveSyncDelegate.historyEpisodes
    val allEpisodes = liveSyncDelegate.allEpisodes
    val favoriteEpisodes = liveSyncDelegate.favoriteEpisodes
    val userStats = liveSyncDelegate.userStats
    val creatorMetrics = liveSyncDelegate.creatorMetrics
    val newEpisodesCount = liveSyncDelegate.newEpisodesCount
    val lastPausedEpisode: StateFlow<PodcastEpisode?> = liveSyncDelegate.lastPausedEpisode
    val weeklyStats = liveSyncDelegate.weeklyStats
    val userSessionState: StateFlow<UserSessionState> = liveSyncDelegate.userSessionState
    val crossDeviceHandoff: StateFlow<PlaybackHandoffCandidate?> = liveSyncDelegate.crossDeviceHandoff

    fun setMiniPlayerHiddenForFeed(isHidden: Boolean) = liveSyncDelegate.setMiniPlayerHiddenForFeed(isHidden)
    fun updateQueue(queue: List<String>) = liveSyncDelegate.updateQueue(queue)
    fun updateAutoPlayNext(autoPlay: Boolean) = liveSyncDelegate.updateAutoPlayNext(autoPlay)
    fun updateSkipIntroMs(ms: Long) = liveSyncDelegate.updateSkipIntroMs(ms)
    fun updateSkipOutroMs(ms: Long) = liveSyncDelegate.updateSkipOutroMs(ms)
    fun updateLayoutMode(mode: String) = liveSyncDelegate.updateLayoutMode(mode)
    fun updateDataSaverEnabled(enabled: Boolean) = liveSyncDelegate.updateDataSaverEnabled(enabled)
    fun updateDownloadWifiOnly(wifiOnly: Boolean) = liveSyncDelegate.updateDownloadWifiOnly(wifiOnly)
    fun updatePlayerToolbarOrder(order: List<String>) = liveSyncDelegate.updatePlayerToolbarOrder(order)
    fun selectTheme(theme: AppTheme) = liveSyncDelegate.selectTheme(theme)
    fun syncNow(onResult: (Boolean) -> Unit) = liveSyncDelegate.syncNow(onResult)
    fun markEpisodeAsCompleted(episodeId: String) = liveSyncDelegate.markEpisodeAsCompleted(episodeId)
    fun addListeningMinutes(minutes: Float) = liveSyncDelegate.addListeningMinutes(minutes)
    fun toggleFollowCreator(creatorId: String) = liveSyncDelegate.toggleFollowCreator(creatorId)
    fun resumeCrossDeviceHandoff(candidate: PlaybackHandoffCandidate, onEpisodeReady: (PodcastEpisode) -> Unit = {}) = liveSyncDelegate.resumeCrossDeviceHandoff(candidate, onEpisodeReady)
    fun dismissCrossDeviceHandoff(candidate: PlaybackHandoffCandidate) = liveSyncDelegate.dismissCrossDeviceHandoff(candidate)
    fun ratePodcast(podcastId: String, rating: Int) = liveSyncDelegate.ratePodcast(podcastId, rating)
    fun sendTipToCreator(creatorName: String, amount: Int, onSuccess: () -> Unit, onError: (String) -> Unit) = liveSyncDelegate.sendTipToCreator(creatorName, amount, onSuccess, onError)
    fun claimChallenge(challengeId: String, rewardPoints: Int) = liveSyncDelegate.claimChallenge(challengeId, rewardPoints)

    // Live, Radio & Recording
    val liveRoom: StateFlow<LiveRoom> = radioLiveDelegate.liveRoom
    val activeRooms: StateFlow<List<LiveRoom>> = radioLiveDelegate.activeRooms
    val activeLiveRoom: StateFlow<LiveRoom?> = radioLiveDelegate.activeLiveRoom
    val subscribedRadios: StateFlow<List<RadioStationEntity>> = radioLiveDelegate.subscribedRadios
    val allRadios: StateFlow<List<RadioStationEntity>> = radioLiveDelegate.allRadios
    val pendingRecordings: StateFlow<List<ScheduledRecordingEntity>> = radioLiveDelegate.pendingRecordings
    val activeLiveRoomForUser: StateFlow<LiveRoom?> = radioLiveDelegate.activeLiveRoomForUser
    val isLiveScreenVisible: StateFlow<Boolean> = radioLiveDelegate.isLiveScreenVisible
    val radioSearchQuery: StateFlow<String> = radioLiveDelegate.radioSearchQuery
    val selectedRadioRegion: StateFlow<String?> = radioLiveDelegate.selectedRadioRegion
    val selectedRadioCategory: StateFlow<String?> = radioLiveDelegate.selectedRadioCategory
    val isRecordingNow: StateFlow<String?> = radioLiveDelegate.isRecordingNow

    fun playRadio(name: String, streamUrl: String) = radioLiveDelegate.playRadio(name, streamUrl)
    fun setLiveScreenVisible(visible: Boolean) = radioLiveDelegate.setLiveScreenVisible(visible)
    fun updateRadioSearchQuery(query: String) = radioLiveDelegate.updateRadioSearchQuery(query)
    fun setRadioRegionFilter(region: String?) = radioLiveDelegate.setRadioRegionFilter(region)
    fun setRadioCategoryFilter(category: String?) = radioLiveDelegate.setRadioCategoryFilter(category)
    fun addCustomRadio(name: String, streamUrl: String) = radioLiveDelegate.addCustomRadio(name, streamUrl)
    fun toggleRadioSubscription(radioId: String, subscribed: Boolean) = radioLiveDelegate.toggleRadioSubscription(radioId, subscribed)
    fun removeRadio(radio: RadioStationEntity) = radioLiveDelegate.removeRadio(radio)
    fun startInstantRecording(radioName: String, streamUrl: String) = radioLiveDelegate.startInstantRecording(radioName, streamUrl)
    fun stopInstantRecording() = radioLiveDelegate.stopInstantRecording()
    fun scheduleRecording(radioName: String, streamUrl: String, programTitle: String, startTimeMs: Long, durationMs: Long) = radioLiveDelegate.scheduleRecording(radioName, streamUrl, programTitle, startTimeMs, durationMs)
    fun cancelRecording(recording: ScheduledRecordingEntity) = radioLiveDelegate.cancelRecording(recording)
    val liveRoomError: StateFlow<String?> = radioLiveDelegate.liveRoomError
    fun createLiveRoom(title: String, category: String = "Geral", contentType: String = "voice", onResult: (Result<String>) -> Unit = {}) = radioLiveDelegate.createLiveRoom(title, category, contentType, onResult)
    fun enterLiveRoom(roomId: String) = radioLiveDelegate.enterLiveRoom(roomId)
    fun leaveLiveRoom() = radioLiveDelegate.leaveLiveRoom()
    fun endActiveLiveRoom(onDone: (Boolean) -> Unit = {}) = radioLiveDelegate.endActiveLiveRoom(onDone)
    fun promoteParticipant(userId: String, makeSpeaker: Boolean) = radioLiveDelegate.promoteOrDemoteParticipant(userId, makeSpeaker)
    fun toggleLiveStream() = radioLiveDelegate.toggleLiveStream()
    fun sendLiveChatMessage(text: String) = radioLiveDelegate.sendLiveChatMessage(text)
    fun requestToSpeak() = radioLiveDelegate.requestToSpeak()

    override fun onCleared() {
        super.onCleared()
        liveSyncDelegate.onCleared()
        briefingDelegate.onCleared()
    }
}
