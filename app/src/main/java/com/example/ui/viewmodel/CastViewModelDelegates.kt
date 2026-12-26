package com.example.ui.viewmodel

import android.app.Application
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.data.repository.CastRepository
import com.example.data.repository.DownloadManager
import com.example.data.repository.LydraSheetRepository
import com.example.data.repository.PlaylistRepository
import com.example.data.repository.RemoteConfigRepository
import com.example.data.repository.SmartFolderRepository
import com.example.data.rss.RssParser
import kotlinx.coroutines.CoroutineScope

internal class CastViewModelDelegates(
    application: Application,
    scope: CoroutineScope
) {
    val lydraSheetRepository: LydraSheetRepository = LydraSheetRepository.getInstance(application)
    val remoteConfigRepository: RemoteConfigRepository = RemoteConfigRepository(application)
    val rssParser: RssParser = RssParser()
    val repository: CastRepository = CastRepository(application, remoteConfigRepository, rssParser)
    val downloadManager: DownloadManager = DownloadManager(application)
    val smartFolderRepository: SmartFolderRepository = SmartFolderRepository(application)
    val playlistRepository: PlaylistRepository = PlaylistRepository(application)
    val userPrefs: UserPreferencesRepository = UserPreferencesRepository(application)

    lateinit var storageDelegate: CastStorageDelegate
        private set
    lateinit var playbackDelegate: CastPlaybackDelegate
        private set
    lateinit var bookmarksChaptersDelegate: CastBookmarksAndChaptersDelegate
        private set
    lateinit var briefingDelegate: CastDailyBriefingDelegate
        private set
    lateinit var triageCoordinator: EpisodeTriageCoordinator
        private set

    val liveSyncDelegate: CastLiveAndSyncDelegate = CastLiveAndSyncDelegate(
        application = application,
        scope = scope,
        repository = repository,
        lydraSheetRepository = lydraSheetRepository,
        downloadManager = downloadManager,
        userPrefs = userPrefs,
        activeRssEpisode = PlaybackManager.mainActiveEpisode,
        refreshActiveEpisodeIfMatching = { id -> storageDelegate.refreshActiveEpisodeIfMatching(id) },
        triggerStorageRefresh = { storageDelegate.triggerStorageRefresh() },
        resolveEpisodeById = { id -> playbackDelegate.resolveEpisodeById(id) },
        playEpisode = { ep, forceFull, initialPos -> playbackDelegate.playEpisode(ep, forceFull, initialPos) }
    )

    val radioLiveDelegate: CastRadioAndLiveDelegate = CastRadioAndLiveDelegate(
        application = application,
        scope = scope,
        repository = repository
    )

    val playlistDelegate: CastPlaylistAndFolderDelegate = CastPlaylistAndFolderDelegate(
        application = application,
        scope = scope,
        repository = repository,
        playlistRepository = playlistRepository,
        smartFolderRepository = smartFolderRepository,
        userPrefs = userPrefs,
        getSavedRssFeeds = { channelDelegate.savedRssFeeds.value },
        getSelectedTopics = { feedDelegate.selectedTopics.value },
        getSelectedLanguages = { feedDelegate.selectedLanguages.value },
        completedEpisodeIds = liveSyncDelegate.completedEpisodeIds,
        onAddToWaitingList = { ep -> playbackDelegate.addToWaitingList(ep) },
        onDownloadEpisode = { ep -> storageDelegate.toggleSaveOfflineWithEpisode(ep) },
        syncStateToCloud = { liveSyncDelegate.syncStateToCloud() }
    )

    val channelDelegate: CastChannelAndFilterDelegate = CastChannelAndFilterDelegate(
        application = application,
        scope = scope,
        repository = repository,
        remoteConfigRepository = remoteConfigRepository,
        userPrefs = userPrefs,
        collectionFolders = playlistDelegate.collectionFolders,
        smartFolderFeedUrls = playlistDelegate.smartFolderFeedUrls,
        autoDownloadSubscribed = { storageDelegate.autoDownloadSubscribed.value },
        runAutoDownloadIfEnabled = { storageDelegate.runAutoDownloadInternal(showToast = false) },
        onAddCuratedChannel = { ch -> feedSearchDelegate.addCuratedChannel(ch) },
        onMarkEpisodeRemoved = { id -> feedDelegate.markEpisodeRemoved(id) },
        onRemoveFromWaitingList = { ep -> playbackDelegate.removeFromWaitingList(ep) },
        onStopPlaybackIfEpisodeId = { id ->
            if (PlaybackManager.mainActiveEpisode.value?.id == id) playbackDelegate.stopPlayback()
        },
        onAutoRoutedEpisodes = { playNext, playLast ->
            if (::triageCoordinator.isInitialized) {
                triageCoordinator.applyAutoRoutedEpisodes(playNext, playLast)
            }
        }
    )

    val feedSearchDelegate: CastFeedSearchDelegate = CastFeedSearchDelegate(
        application = application,
        scope = scope,
        repository = repository,
        remoteConfigRepository = remoteConfigRepository,
        setRssError = { msg -> channelDelegate.setRssError(msg) }
    )

    val feedDelegate: CastFeedAndDiscoveryDelegate = CastFeedAndDiscoveryDelegate(
        application = application,
        scope = scope,
        repository = repository,
        lydraSheetRepository = lydraSheetRepository,
        userPrefs = userPrefs,
        feedSearchDelegate = feedSearchDelegate,
        likedEpisodeIds = liveSyncDelegate.likedEpisodeIds,
        savedEpisodeIds = liveSyncDelegate.savedEpisodeIds,
        blacklistedShowIds = liveSyncDelegate.blacklistedShowIds,
        subscribedChannels = channelDelegate.subscribedChannels,
        channelCategoryOverrides = channelDelegate.channelCategoryOverrides,
        searchQuery = channelDelegate.searchQuery,
        syncStateToCloud = { liveSyncDelegate.syncStateToCloud() }
    )

    val transcriptDelegate: CastTranscriptAndSummaryDelegate = CastTranscriptAndSummaryDelegate(
        context = application,
        scope = scope,
        repository = repository,
        updateFeedSummary = { id, summary -> feedDelegate.updateSummaryInFeeds(id, summary) },
        formatTime = { ms -> playbackDelegate.formatTime(ms) },
        isDataSaverEnabled = { liveSyncDelegate.dataSaverEnabled.value }
    )

    val mediaImportDelegate: CastMediaImportDelegate = CastMediaImportDelegate(
        application = application,
        scope = scope,
        repository = repository,
        setLoadingAudio = { loading -> playbackDelegate.setLoadingAudio(loading) },
        playEpisode = { ep, forceFull -> playbackDelegate.playEpisode(ep, forceFull, null) },
        parseRssFeedNetwork = { url -> CastRssFeedParserDelegate.parseRssFeedNetwork(url) }
    )

    val aiDelegate: CastAiDelegate = CastAiDelegate(
        application = application,
        scope = scope,
        repository = repository,
        selectedTopicsFlow = feedDelegate.selectedTopics,
        selectedLanguagesFlow = feedDelegate.selectedLanguages,
        likedEpisodeIdsFlow = liveSyncDelegate.likedEpisodeIds,
        historyEpisodesFlow = liveSyncDelegate.historyEpisodes,
        subscribedChannelsFlow = channelDelegate.subscribedChannels,
        trendingPodcastsFlow = feedSearchDelegate.trendingPodcasts,
        onRefreshTrending = { feedSearchDelegate.fetchTrending() }
    )

    val episodeAiDelegate: CastEpisodeAiDelegate = CastEpisodeAiDelegate(
        application = application,
        scope = scope
    )

    init {
        storageDelegate = CastStorageDelegate(
            application = application,
            scope = scope,
            repository = repository,
            downloadManager = downloadManager,
            userPrefs = userPrefs,
            downloadWifiOnly = liveSyncDelegate.downloadWifiOnly,
            completedEpisodeIds = liveSyncDelegate.completedEpisodeIds
        )
        playbackDelegate = CastPlaybackDelegate(
            application = application,
            scope = scope,
            repository = repository,
            userPrefs = userPrefs,
            getFeedEpisodes = { feedDelegate.feedEpisodes.value },
            findRecommendationById = { id -> feedDelegate.findRecommendationById(id) },
            syncStateToCloud = { liveSyncDelegate.syncStateToCloud() }
        )
        bookmarksChaptersDelegate = CastBookmarksAndChaptersDelegate(
            application = application,
            scope = scope,
            repository = repository,
            userPrefs = userPrefs,
            isPlaying = playbackDelegate.isPlaying,
            togglePlayPause = { playbackDelegate.togglePlayPause() },
            seekToMs = { ms -> playbackDelegate.seekToMs(ms) },
            playEpisode = { ep, forceFull, pos -> playbackDelegate.playEpisode(ep, forceFull, pos) },
            resolveEpisodeById = { id -> playbackDelegate.resolveEpisodeById(id) },
            formatTime = { ms -> playbackDelegate.formatTime(ms) }
        )
        briefingDelegate = CastDailyBriefingDelegate(
            application = application,
            scope = scope,
            repository = repository,
            subscribedChannelsFlow = channelDelegate.subscribedChannels,
            selectedTopicsFlow = feedDelegate.selectedTopics,
            completedEpisodeIdsFlow = liveSyncDelegate.completedEpisodeIds,
            playPlaylist = { eps -> playbackDelegate.playPlaylist(eps) },
            addToWaitingList = { ep -> playbackDelegate.addToWaitingList(ep) },
            playNextInQueue = { ep -> playbackDelegate.playNextInQueue(ep) },
            clearWaitingList = { playbackDelegate.clearWaitingList() }
        )
        triageCoordinator = EpisodeTriageCoordinator(
            application = application,
            scope = scope,
            playNextInQueue = { ep -> playbackDelegate.playNextInQueue(ep) },
            addToQueue = { ep -> playbackDelegate.addToWaitingList(ep) },
            removeFromQueue = { ep -> playbackDelegate.removeFromWaitingList(ep) },
            isActiveEpisode = { id -> PlaybackManager.mainActiveEpisode.value?.id == id }
        )

        liveSyncDelegate.initSync()
        storageDelegate.initDownloadSync()
        playbackDelegate.initPlayback()
        bookmarksChaptersDelegate.initChaptersSync()
        channelDelegate.initChannelMigrationFixV3()
        feedDelegate.initFeedDiscovery()
        radioLiveDelegate.initLiveAndRadios()
    }
}
