package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.core.player.ActiveEpisodeSnapshotDto
import com.example.core.player.PlaybackHandoffCandidate
import com.example.core.player.PlaybackManager
import com.example.core.worker.PodcastSyncWorker
import com.example.core.worker.SyncWorker
import com.example.data.UserPreferencesRepository
import com.example.data.UserStatsAndLibraryPrefsHelper
import com.example.data.database.ListeningStats
import com.example.data.database.PodcastEpisode
import com.example.data.database.UserSessionState
import com.example.data.repository.AlgorithmConfigManager
import com.example.data.repository.CastRepository
import com.example.data.repository.CloudSyncRepository
import com.example.data.repository.DownloadManager
import com.example.data.repository.LydraSheetRepository
import com.example.ui.screens.PlayerToolAction
import com.example.ui.theme.AppTheme
import com.example.ui.theme.currentAppTheme
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.concurrent.TimeUnit

internal class CastLiveAndSyncDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val lydraSheetRepository: LydraSheetRepository,
    private val downloadManager: DownloadManager,
    private val userPrefs: UserPreferencesRepository,
    private val activeRssEpisode: StateFlow<PodcastEpisode?>,
    private val refreshActiveEpisodeIfMatching: suspend (String) -> Unit,
    private val triggerStorageRefresh: () -> Unit,
    private val resolveEpisodeById: suspend (String) -> PodcastEpisode?,
    private val playEpisode: (PodcastEpisode, Boolean, Long?) -> Unit
) {
    private val _isMiniPlayerHiddenForFeed = MutableStateFlow(false)
    val isMiniPlayerHiddenForFeed: StateFlow<Boolean> = _isMiniPlayerHiddenForFeed.asStateFlow()

    val likedEpisodeIds = userPrefs.likedEpisodeIdsFlow.stateIn(scope, SharingStarted.Eagerly, emptySet())
    val savedEpisodeIds = userPrefs.savedEpisodeIdsFlow.stateIn(scope, SharingStarted.Eagerly, emptySet())
    val likedShowIds = userPrefs.likedShowIdsFlow.stateIn(scope, SharingStarted.Eagerly, emptySet())
    val blacklistedShowIds = userPrefs.blacklistedShowIdsFlow.stateIn(scope, SharingStarted.Eagerly, emptySet())
    val completedEpisodeIds = userPrefs.completedEpisodeIdsFlow.stateIn(scope, SharingStarted.Eagerly, emptySet())
    val followedCreatorIds = userPrefs.followedCreatorIdsFlow.stateIn(scope, SharingStarted.Eagerly, emptySet())
    val dislikedShowCounts = userPrefs.dislikedShowCountsFlow.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val streakDays = userPrefs.streakDaysFlow.stateIn(scope, SharingStarted.Eagerly, 0)
    val lastStreakDateMs = userPrefs.lastStreakDateMsFlow.stateIn(scope, SharingStarted.Eagerly, 0L)
    val layoutMode = userPrefs.podcastsLayoutModeFlow.stateIn(scope, SharingStarted.Eagerly, "grid_small")
    val dataSaverEnabled = userPrefs.dataSaverEnabledFlow.stateIn(scope, SharingStarted.Eagerly, false)
    val downloadWifiOnly = userPrefs.downloadWifiOnlyFlow.stateIn(scope, SharingStarted.Eagerly, true)
    val skipIntroMs = userPrefs.skipIntroMsFlow.stateIn(scope, SharingStarted.Eagerly, 0L)
    val skipOutroMs = userPrefs.skipOutroMsFlow.stateIn(scope, SharingStarted.Eagerly, 0L)
    val playerToolbarOrder: StateFlow<List<String>> = UserStatsAndLibraryPrefsHelper
        .playerToolbarOrderFlow(application)
        .map { saved -> PlayerToolAction.normalizeOrder(saved).map { it.id } }
        .stateIn(scope, SharingStarted.Eagerly, PlayerToolAction.DEFAULT_IDS)

    val historyEpisodeIds = userPrefs.historyEpisodeIdsFlow.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val historyEpisodes = combine(
        historyEpisodeIds,
        repository.historyEpisodes,
        repository.allEpisodes,
        userPrefs.historySnapshotsFlow
    ) { ids, roomHistory, allEps, snapshots ->
        val byId = LinkedHashMap<String, PodcastEpisode>()
        allEps.forEach { byId[it.id] = it }
        roomHistory.forEach { byId[it.id] = it }
        val ordered = mutableListOf<PodcastEpisode>()
        val seen = HashSet<String>()
        for (id in ids) {
            val ep = byId[id] ?: snapshots[id]?.toPodcastEpisode(0L)
            if (ep != null && seen.add(ep.id)) {
                ordered.add(ep)
            }
        }
        for (ep in roomHistory) {
            if (ep.lastPlayedTimestamp > 0L && seen.add(ep.id)) {
                ordered.add(ep)
            }
        }
        ordered.take(com.example.core.player.UpNextQueueStateHelper.MAX_PREVIOUS_SIZE)
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allEpisodes = repository.allEpisodes
    val favoriteEpisodes = repository.favoriteEpisodes.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
    val userStats = repository.userStats
    val creatorMetrics = repository.allCreatorMetrics

    val newEpisodesCount = repository.allEpisodes.map { episodes ->
        val now = System.currentTimeMillis()
        episodes.count { (now - it.pubDateMs) < 86_400_000L }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), 0)

    val lastPausedEpisode: StateFlow<PodcastEpisode?> = userPrefs.lastPlaybackStateFlow.map { lastState ->
        val id = lastState?.first
        val pos = lastState?.second ?: 0L
        val snap = lastState?.third
        if (!id.isNullOrBlank()) {
            val ep = repository.getEpisodeById(id) ?: snap?.takeIf { it.id == id }?.toPodcastEpisode(pos)
            if (ep != null && !ep.isListened) {
                val progress = if (ep.fullDurationMs > 0) pos.toFloat() / ep.fullDurationMs.toFloat() else 0f
                if (progress < 0.98f) ep.copy(playbackPositionMs = maxOf(ep.playbackPositionMs, pos)) else null
            } else null
        } else null
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), null)

    val weeklyStats = combine(repository.allEpisodes, userPrefs.totalMinutesListenedFlow) { episodes, totalMinutes ->
        val calendar = Calendar.getInstance().apply {
            set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
        }
        val startOfWeek = calendar.timeInMillis
        val weekEpisodes = episodes.filter { ep -> ep.isListened && (ep.pubDateMs >= startOfWeek || ep.id in historyEpisodeIds.value) }
        Triple(totalMinutes.toInt(), weekEpisodes.size, 0)
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), Triple(0, 0, 0))

    val userSessionState: StateFlow<UserSessionState> = combine(
        combine(PlaybackManager.currentEpisodeId, userPrefs.queueFlow, userPrefs.selectedTopicFlow, userPrefs.playbackSpeedFlow, userPrefs.skipIntroMsFlow) { a, b, c, d, e -> listOf(a, b, c, d, e) },
        combine(userPrefs.skipOutroMsFlow, userPrefs.autoPlayNextFlow, userPrefs.completedEpisodeIdsFlow, userPrefs.downloadedEpisodeIdsFlow) { a, b, c, d -> listOf(a, b, c, d) },
        combine(userPrefs.followedCreatorIdsFlow, userPrefs.sharedEpisodeIdsFlow, userPrefs.totalMinutesListenedFlow) { a, b, c -> listOf(a, b, c) }
    ) { p1, p2, p3 ->
        val params = p1 + p2 + p3
        UserSessionState(
            activeEpisodeId = params.getOrNull(0) as? String,
            queue = (params.getOrNull(1) as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
            selectedTopic = params.getOrNull(2) as? String,
            playbackSpeed = (params.getOrNull(3) as? Float) ?: 1.0f,
            skipIntroMs = (params.getOrNull(4) as? Long) ?: 0L,
            skipOutroMs = (params.getOrNull(5) as? Long) ?: 0L,
            autoPlayNext = (params.getOrNull(6) as? Boolean) ?: true,
            completedEpisodeIds = (params.getOrNull(7) as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet(),
            downloadedEpisodeIds = (params.getOrNull(8) as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet(),
            followedCreatorIds = (params.getOrNull(9) as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet(),
            sharedEpisodeIds = (params.getOrNull(10) as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet(),
            listeningStats = ListeningStats(totalMinutesListened = (params.getOrNull(11) as? Float) ?: 0f)
        )
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), UserSessionState())

    val crossDeviceHandoff: StateFlow<PlaybackHandoffCandidate?> = combine(
        CloudSyncRepository.getInstance(application).handoffCandidate,
        activeRssEpisode,
        PlaybackManager.isPlaying,
        userPrefs.dismissedHandoffSignatureFlow,
        userPrefs.completedEpisodeIdsFlow
    ) { candidate, activeEp, isPlayingNow, dismissedSig, completedIds ->
        when {
            candidate == null -> null
            !dismissedSig.isNullOrBlank() && candidate.signature == dismissedSig -> null
            candidate.episodeId in completedIds -> null
            isPlayingNow && activeEp?.id == candidate.episodeId -> null
            else -> candidate
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), null)

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val syncRepo = CloudSyncRepository.getInstance(application)
        if (firebaseAuth.currentUser != null) syncRepo.startRealTimeSync() else syncRepo.stopRealTimeSync()
    }

    fun initSync() {
        AlgorithmConfigManager.initCache(application)
        CloudSyncRepository.getInstance(application).startRealTimeSync()
        runCatching {
            FirebaseAuth.getInstance().addAuthStateListener(authStateListener)
        }
        initStreak()

        runCatching {
            val workManager = WorkManager.getInstance(application)
            val constraints = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
            workManager.enqueueUniquePeriodicWork(
                "podcast_sync",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<PodcastSyncWorker>(2, TimeUnit.HOURS).setConstraints(constraints).build()
            )
            workManager.enqueueUniquePeriodicWork(
                "cloud_db_sync",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<SyncWorker>(4, TimeUnit.HOURS).setConstraints(constraints).build()
            )
        }

        scope.launch {
            lydraSheetRepository.fetchAndSyncSheet(forceRefresh = false)
            repository.checkAndSeedDatabase()
        }
    }

    private fun initStreak() {
        scope.launch {
            val currentStreak = userPrefs.streakDaysFlow.first()
            val lastDate = userPrefs.lastStreakDateMsFlow.first()
            val calendar = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val today = calendar.timeInMillis
            val yesterday = today - 86_400_000L
            when {
                lastDate == today -> Unit
                lastDate == yesterday -> {
                    userPrefs.updateStreak(currentStreak + 1, today)
                    syncStateToCloud()
                }
                else -> {
                    userPrefs.updateStreak(1, today)
                    syncStateToCloud()
                }
            }
        }
    }

    fun syncStateToCloud() {
        scope.launch(Dispatchers.IO) {
            CloudSyncRepository.getInstance(application).uploadBackup()
        }
    }

    fun onCleared() {
        runCatching { FirebaseAuth.getInstance().removeAuthStateListener(authStateListener) }
        CloudSyncRepository.getInstance(application).stopRealTimeSync()
    }

    fun setMiniPlayerHiddenForFeed(isHidden: Boolean) { _isMiniPlayerHiddenForFeed.value = isHidden }
    fun updateQueue(queue: List<String>) = scope.launch { userPrefs.updateQueue(queue); syncStateToCloud() }
    fun updateAutoPlayNext(autoPlay: Boolean) = scope.launch { userPrefs.updateAutoPlayNext(autoPlay); syncStateToCloud() }
    fun updateSkipIntroMs(ms: Long) = scope.launch { userPrefs.updateSkipIntroMs(ms); syncStateToCloud() }
    fun updateSkipOutroMs(ms: Long) = scope.launch { userPrefs.updateSkipOutroMs(ms); syncStateToCloud() }
    fun updateLayoutMode(mode: String) { scope.launch { userPrefs.updatePodcastsLayoutMode(mode) } }
    fun updateDataSaverEnabled(enabled: Boolean) { scope.launch { userPrefs.updateDataSaverEnabled(enabled) } }
    fun updateDownloadWifiOnly(wifiOnly: Boolean) { scope.launch { userPrefs.updateDownloadWifiOnly(wifiOnly) } }
    fun updatePlayerToolbarOrder(order: List<String>) {
        val normalized = PlayerToolAction.normalizeOrder(order).map { it.id }
        scope.launch { UserStatsAndLibraryPrefsHelper.savePlayerToolbarOrder(application, normalized) }
    }

    fun selectTheme(theme: AppTheme) {
        currentAppTheme = theme
        scope.launch {
            userPrefs.saveTheme(theme)
            CloudSyncRepository.getInstance(application).updateThemePreference(theme.name)
        }
    }

    fun syncNow(onResult: (Boolean) -> Unit) {
        scope.launch(Dispatchers.IO) {
            val ok = try {
                val repo = CloudSyncRepository.getInstance(application)
                repo.uploadBackup()
                repo.downloadBackup()
                true
            } catch (e: Exception) {
                Log.e("CastViewModel", "Manual cloud sync failed", e)
                false
            }
            withContext(Dispatchers.Main) { onResult(ok) }
        }
    }

    fun markEpisodeAsCompleted(episodeId: String) {
        scope.launch(Dispatchers.IO) {
            repository.markEpisodeListened(episodeId)
            userPrefs.markEpisodeCompleted(episodeId)
            if (userPrefs.autoDeleteCompletedDownloadsFlow.first()) {
                val ep = repository.getEpisodeById(episodeId)
                if (ep != null && (downloadManager.isDownloaded(ep) || ep.isDownloaded)) {
                    val activePlayingId = if (PlaybackManager.isPlaying.value) PlaybackManager.activeEpisodeState.value?.id else null
                    if (activePlayingId != episodeId) {
                        downloadManager.deleteDownload(ep)
                        CloudSyncRepository.getInstance(application).syncDownloadedEpisode(episodeId, false)
                        refreshActiveEpisodeIfMatching(episodeId)
                        triggerStorageRefresh()
                    }
                }
            }
            syncStateToCloud()
        }
    }

    fun addListeningMinutes(minutes: Float) { scope.launch { userPrefs.addMinutesListened(minutes); syncStateToCloud() } }

    fun toggleFollowCreator(creatorId: String) {
        scope.launch {
            val current = userSessionState.value.followedCreatorIds
            userPrefs.updateFollowedCreators(if (current.contains(creatorId)) current - creatorId else current + creatorId)
            syncStateToCloud()
        }
    }

    fun resumeCrossDeviceHandoff(candidate: PlaybackHandoffCandidate, onEpisodeReady: (PodcastEpisode) -> Unit = {}) {
        scope.launch {
            userPrefs.dismissHandoffSignature(candidate.signature)
            CloudSyncRepository.getInstance(application).dismissHandoffBanner()
            val resolved = resolveEpisodeById(candidate.episodeId)
                ?: candidate.episodeSnapshot?.also { snap ->
                    withContext(Dispatchers.IO) {
                        runCatching { repository.insertEpisode(snap.copy(playbackPositionMs = candidate.positionMs)) }
                    }
                }
            if (resolved != null) {
                val targetEp = if (resolved.playbackPositionMs < candidate.positionMs) {
                    resolved.copy(playbackPositionMs = candidate.positionMs)
                } else resolved
                withContext(Dispatchers.IO) {
                    userPrefs.savePlaybackState(
                        episodeId = targetEp.id,
                        positionMs = candidate.positionMs,
                        snapshot = ActiveEpisodeSnapshotDto.fromEpisode(targetEp)
                    )
                }
                playEpisode(targetEp, true, candidate.positionMs)
                syncStateToCloud()
                onEpisodeReady(targetEp)
            }
        }
    }

    fun dismissCrossDeviceHandoff(candidate: PlaybackHandoffCandidate) {
        scope.launch {
            userPrefs.dismissHandoffSignature(candidate.signature)
            CloudSyncRepository.getInstance(application).dismissHandoffBanner()
        }
    }

    fun ratePodcast(podcastId: String, rating: Int) { scope.launch { CloudSyncRepository.getInstance(application).ratePodcast(podcastId, rating) } }

    fun sendTipToCreator(creatorName: String, amount: Int, onSuccess: () -> Unit, onError: (String) -> Unit) {
        scope.launch(Dispatchers.IO) {
            val success = repository.tipCreator(creatorName, amount)
            withContext(Dispatchers.Main) {
                if (success) onSuccess() else onError("Saldo de moedas virtuais insuficiente! Complete mais desafios sazonais.")
            }
        }
    }

    fun claimChallenge(challengeId: String, rewardPoints: Int) { scope.launch(Dispatchers.IO) { repository.claimDailyChallenge(challengeId, rewardPoints) } }
}
