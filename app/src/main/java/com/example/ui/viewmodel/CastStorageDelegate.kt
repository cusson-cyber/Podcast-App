package com.example.ui.viewmodel

import android.app.Application
import android.widget.Toast
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.data.repository.CloudSyncRepository
import com.example.data.repository.DownloadManager
import com.example.data.repository.StorageCleanupPlan
import com.example.data.repository.StorageRetentionPlanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Collections

internal class CastStorageDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val downloadManager: DownloadManager,
    private val userPrefs: UserPreferencesRepository,
    private val downloadWifiOnly: StateFlow<Boolean>,
    val completedEpisodeIds: StateFlow<Set<String>>
) {
    private val _downloadingEpisodeIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingEpisodeIds: StateFlow<Set<String>> = _downloadingEpisodeIds.asStateFlow()
    private val failedAutoDownloadIds = Collections.synchronizedSet(mutableSetOf<String>())

    private val smartDownloadMutex = Mutex()
    private val _isManagingAutoDownloads = MutableStateFlow(false)
    val isManagingAutoDownloads: StateFlow<Boolean> = _isManagingAutoDownloads.asStateFlow()

    val autoDownloadSubscribed: StateFlow<Boolean> = userPrefs.autoDownloadSubscribedFlow
        .stateIn(scope, SharingStarted.Eagerly, false)
    val maxDownloadsPerChannel: StateFlow<Int> = userPrefs.maxDownloadsPerChannelFlow
        .stateIn(scope, SharingStarted.Eagerly, 3)
    val autoDeleteCompletedDownloads: StateFlow<Boolean> = userPrefs.autoDeleteCompletedDownloadsFlow
        .stateIn(scope, SharingStarted.Eagerly, true)
    val storageLimitMB: StateFlow<Int> = userPrefs.storageLimitMbFlow
        .stateIn(scope, SharingStarted.Eagerly, 1000)

    val offlineEpisodes = repository.offlineEpisodes
    val downloadedEpisodes = repository.downloadedEpisodes
    val downloadedEpisodeIds = userPrefs.downloadedEpisodeIdsFlow
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    private val _downloadStorageRefreshTrigger = MutableStateFlow(0)
    val downloadStorageStats: StateFlow<DownloadManager.DownloadStorageStats> = combine(
        downloadedEpisodes,
        completedEpisodeIds,
        _downloadStorageRefreshTrigger
    ) { eps, completedIds, _ ->
        downloadManager.getStorageStats(eps, completedIds)
    }.flowOn(Dispatchers.IO)
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), DownloadManager.DownloadStorageStats())

    fun initDownloadSync() {
        scope.launch(Dispatchers.IO) {
            PlaybackManager.onDownloadsUpdated.collect {
                _downloadStorageRefreshTrigger.update { it + 1 }
            }
        }
        scope.launch(Dispatchers.IO) {
            downloadManager.reconcileLocalDownloads()

            val validRoomIds = repository.downloadedEpisodes.first()
                .filter { downloadManager.isDownloaded(it) }
                .map { it.id }
                .toSet()
            val prefsIds = userPrefs.downloadedEpisodeIdsFlow.first()
            if ((validRoomIds - prefsIds).isNotEmpty()) {
                userPrefs.updateDownloadedEpisodeIds(prefsIds + validRoomIds, updateTimestamp = true)
                CloudSyncRepository.getInstance(application).uploadBackup()
            }

            enforcePoliciesInternal(showToast = false)
            if (userPrefs.autoDownloadSubscribedFlow.first()) {
                runAutoDownloadInternal(showToast = false)
            }

            combine(
                userPrefs.downloadedEpisodeIdsFlow,
                repository.allEpisodes,
                userPrefs.downloadWifiOnlyFlow
            ) { syncedIds, allEpisodes, wifiOnly ->
                Triple(syncedIds, allEpisodes, wifiOnly)
            }.collect { (syncedIds, allEpisodes, wifiOnly) ->
                if (wifiOnly && !downloadManager.isWifiConnected()) return@collect
                val episodesById = allEpisodes.associateBy { it.id }
                syncedIds.forEach { episodeId ->
                    val ep = episodesById[episodeId] ?: return@forEach
                    if (!downloadManager.isDownloaded(ep) &&
                        episodeId !in _downloadingEpisodeIds.value &&
                        episodeId !in failedAutoDownloadIds
                    ) {
                        _downloadingEpisodeIds.update { it + episodeId }
                        try {
                            val ok = downloadManager.downloadEpisode(ep, wifiOnly = wifiOnly)
                            if (ok) {
                                refreshActiveEpisodeIfMatching(episodeId)
                                _downloadStorageRefreshTrigger.update { it + 1 }
                            } else {
                                failedAutoDownloadIds.add(episodeId)
                            }
                        } finally {
                            _downloadingEpisodeIds.update { it - episodeId }
                        }
                    }
                }
            }
        }
    }

    suspend fun refreshActiveEpisodeIfMatching(episodeId: String) {
        val current = PlaybackManager.activeEpisodeState.value
        if (current?.id == episodeId) {
            val updatedEpisode = repository.getEpisodeById(episodeId)
            if (updatedEpisode != null) {
                PlaybackManager.updateActiveEpisode(updatedEpisode)
            }
        }
    }

    fun triggerStorageRefresh() {
        _downloadStorageRefreshTrigger.update { it + 1 }
    }

    fun refreshDownloadStorageStats() {
        triggerStorageRefresh()
    }

    fun toggleSaveOffline(episodeId: String) {
        scope.launch(Dispatchers.IO) {
            val episode = repository.getEpisodeById(episodeId) ?: return@launch
            toggleSaveOfflineInternal(episode)
        }
    }

    fun toggleSaveOfflineWithEpisode(episode: PodcastEpisode) {
        scope.launch(Dispatchers.IO) {
            val dbEpisode = repository.getEpisodeById(episode.id)
            val episodeToProcess = if (dbEpisode == null) {
                repository.insertEpisode(episode)
                episode
            } else {
                dbEpisode
            }
            toggleSaveOfflineInternal(episodeToProcess)
        }
    }

    private suspend fun toggleSaveOfflineInternal(episodeToProcess: PodcastEpisode) {
        val episodeId = episodeToProcess.id
        if (episodeId in _downloadingEpisodeIds.value) {
            withContext(Dispatchers.Main) {
                Toast.makeText(application, "Download já em andamento...", Toast.LENGTH_SHORT).show()
            }
            return
        }

        failedAutoDownloadIds.remove(episodeId)
        val syncRepo = CloudSyncRepository.getInstance(application)

        if (downloadManager.isDownloaded(episodeToProcess)) {
            downloadManager.deleteDownload(episodeToProcess)
            syncRepo.syncDownloadedEpisode(episodeId, false)
            withContext(Dispatchers.Main) {
                Toast.makeText(application, "Download removido", Toast.LENGTH_SHORT).show()
            }
        } else {
            val wifiOnly = downloadWifiOnly.value
            if (wifiOnly && !downloadManager.isWifiConnected()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        application,
                        "Download bloqueado: Conecte ao Wi-Fi ou mude as definições.",
                        Toast.LENGTH_LONG
                    ).show()
                }
                return
            }

            _downloadingEpisodeIds.update { it + episodeId }
            withContext(Dispatchers.Main) {
                Toast.makeText(application, "A transferir episódio...", Toast.LENGTH_SHORT).show()
            }
            val success = try {
                downloadManager.downloadEpisode(episodeToProcess, wifiOnly)
            } finally {
                _downloadingEpisodeIds.update { it - episodeId }
            }

            if (success) {
                syncRepo.syncDownloadedEpisode(episodeId, true)
                enforcePoliciesInternal(showToast = false, protectedEpisodeId = episodeId)
                withContext(Dispatchers.Main) {
                    Toast.makeText(application, "Download concluído e sincronizado!", Toast.LENGTH_SHORT).show()
                }
            } else {
                withContext(Dispatchers.Main) {
                    Toast.makeText(application, "Erro ao baixar episódio", Toast.LENGTH_SHORT).show()
                }
            }
        }

        refreshActiveEpisodeIfMatching(episodeId)
        _downloadStorageRefreshTrigger.update { it + 1 }
    }

    fun updateAutoDownloadSubscribed(enabled: Boolean) {
        scope.launch(Dispatchers.IO) {
            userPrefs.updateAutoDownloadSubscribed(enabled)
            if (enabled) {
                runAutoDownloadInternal(showToast = true)
            }
        }
    }

    fun updateMaxDownloadsPerChannel(limit: Int) {
        scope.launch(Dispatchers.IO) {
            userPrefs.updateMaxDownloadsPerChannel(limit)
            enforcePoliciesInternal(showToast = false)
        }
    }

    fun updateAutoDeleteCompletedDownloads(enabled: Boolean) {
        scope.launch(Dispatchers.IO) {
            userPrefs.updateAutoDeleteCompletedDownloads(enabled)
            if (enabled) {
                enforcePoliciesInternal(showToast = false)
            }
        }
    }

    fun setStorageLimitMB(limit: Int) {
        scope.launch(Dispatchers.IO) {
            userPrefs.updateStorageLimitMb(limit)
            if (limit > 0) {
                enforcePoliciesInternal(showToast = false)
            }
        }
    }

    fun deleteSingleDownload(episode: PodcastEpisode) {
        scope.launch(Dispatchers.IO) {
            downloadManager.deleteDownload(episode)
            CloudSyncRepository.getInstance(application).syncDownloadedEpisode(episode.id, false)
            refreshActiveEpisodeIfMatching(episode.id)
            _downloadStorageRefreshTrigger.update { it + 1 }
            withContext(Dispatchers.Main) {
                Toast.makeText(application, "Download removido", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun deleteChannelDownloads(channelKey: String) {
        scope.launch(Dispatchers.IO) {
            val syncRepo = CloudSyncRepository.getInstance(application)
            val matching = repository.downloadedEpisodes.first()
                .filter { StorageRetentionPlanner.channelKeyFor(it) == channelKey }
            matching.forEach { ep ->
                downloadManager.deleteDownload(ep)
                syncRepo.syncDownloadedEpisode(ep.id, false)
                refreshActiveEpisodeIfMatching(ep.id)
            }
            _downloadStorageRefreshTrigger.update { it + 1 }
            if (matching.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        application,
                        "${matching.size} download(s) do canal removidos",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun clearCompletedDownloads() {
        scope.launch(Dispatchers.IO) {
            val syncRepo = CloudSyncRepository.getInstance(application)
            val completedIds = userPrefs.completedEpisodeIdsFlow.first()
            val activePlayingId = if (PlaybackManager.isPlaying.value) PlaybackManager.activeEpisodeState.value?.id else null
            val targets = repository.downloadedEpisodes.first().filter { ep ->
                (ep.isListened || ep.id in completedIds) && ep.id != activePlayingId
            }
            targets.forEach { ep ->
                downloadManager.deleteDownload(ep)
                syncRepo.syncDownloadedEpisode(ep.id, false)
                refreshActiveEpisodeIfMatching(ep.id)
            }
            _downloadStorageRefreshTrigger.update { it + 1 }
            withContext(Dispatchers.Main) {
                val msg = if (targets.isNotEmpty()) {
                    "${targets.size} episódio(s) concluído(s) limpo(s)"
                } else {
                    "Nenhum download concluído para limpar"
                }
                Toast.makeText(application, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun runSmartStorageCleanup(showToast: Boolean = true) {
        scope.launch(Dispatchers.IO) {
            enforcePoliciesInternal(showToast = showToast)
        }
    }

    fun runAutoDownloadForSubscribedChannels(showToast: Boolean = true) {
        scope.launch(Dispatchers.IO) {
            runAutoDownloadInternal(showToast = showToast)
        }
    }

    suspend fun enforcePoliciesInternal(
        showToast: Boolean = false,
        protectedEpisodeId: String? = null
    ): StorageCleanupPlan = smartDownloadMutex.withLock {
        val completedIds = userPrefs.completedEpisodeIdsFlow.first()
        val autoDeleteCompleted = userPrefs.autoDeleteCompletedDownloadsFlow.first()
        val maxPerChannel = userPrefs.maxDownloadsPerChannelFlow.first()
        val storageLimitMb = userPrefs.storageLimitMbFlow.first()
        val activeId = protectedEpisodeId ?: PlaybackManager.activeEpisodeState.value?.id

        val plan = downloadManager.enforceStorageAndRetentionPolicies(
            completedIds = completedIds,
            autoDeleteCompleted = autoDeleteCompleted,
            maxPerChannel = maxPerChannel,
            storageLimitMb = storageLimitMb,
            activeEpisodeId = activeId
        )

        if (plan.episodesToDelete.isNotEmpty()) {
            val syncRepo = CloudSyncRepository.getInstance(application)
            plan.episodesToDelete.forEach { ep ->
                syncRepo.syncDownloadedEpisode(ep.id, false)
                refreshActiveEpisodeIfMatching(ep.id)
            }
        }
        _downloadStorageRefreshTrigger.update { it + 1 }

        if (showToast) {
            withContext(Dispatchers.Main) {
                val msg = if (plan.episodesToDelete.isNotEmpty()) {
                    val freed = DownloadManager.formatStorageSize(plan.estimatedBytesFreed)
                    "Limpeza concluída: ${plan.episodesToDelete.size} episódio(s) ($freed libertados)"
                } else {
                    "Armazenamento já dentro dos limites definidos"
                }
                Toast.makeText(application, msg, Toast.LENGTH_SHORT).show()
            }
        }
        plan
    }

    suspend fun runAutoDownloadInternal(showToast: Boolean = false) = smartDownloadMutex.withLock {
        if (_isManagingAutoDownloads.value) return@withLock
        _isManagingAutoDownloads.value = true
        try {
            val wifiOnly = userPrefs.downloadWifiOnlyFlow.first()
            if (wifiOnly && !downloadManager.isWifiConnected()) {
                if (showToast) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(application, "Auto-download aguarda ligação Wi-Fi.", Toast.LENGTH_SHORT).show()
                    }
                }
                return@withLock
            }

            val subscribedFeeds = repository.allSubscribedChannels.first()
                .filter { it.isSubscribed }
                .map { it.feedUrl }
                .toSet()

            if (subscribedFeeds.isEmpty()) {
                if (showToast) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(application, "Subscreva canais para ativar o auto-download.", Toast.LENGTH_SHORT).show()
                    }
                }
                return@withLock
            }

            val allEps = repository.allEpisodes.first()
            val downloadedIds = repository.downloadedEpisodes.first()
                .filter { downloadManager.isDownloaded(it) }
                .map { it.id }
                .toSet()
            val completedIds = userPrefs.completedEpisodeIdsFlow.first()
            val maxPerChannel = userPrefs.maxDownloadsPerChannelFlow.first()
            val autoDeleteCompleted = userPrefs.autoDeleteCompletedDownloadsFlow.first()

            val candidates = StorageRetentionPlanner.selectEpisodesForAutoDownload(
                subscribedChannelFeeds = subscribedFeeds,
                allEpisodes = allEps,
                alreadyDownloadedIds = downloadedIds,
                completedIds = completedIds,
                failedIds = failedAutoDownloadIds.toSet(),
                maxPerChannel = maxPerChannel,
                autoDeleteCompleted = autoDeleteCompleted
            )

            var downloadedCount = 0
            val syncRepo = CloudSyncRepository.getInstance(application)
            for (ep in candidates) {
                if (wifiOnly && !downloadManager.isWifiConnected()) break
                if (ep.id in _downloadingEpisodeIds.value) continue

                _downloadingEpisodeIds.update { it + ep.id }
                val ok = try {
                    downloadManager.downloadEpisode(ep, wifiOnly = wifiOnly)
                } finally {
                    _downloadingEpisodeIds.update { it - ep.id }
                }

                if (ok) {
                    downloadedCount++
                    syncRepo.syncDownloadedEpisode(ep.id, true)
                    refreshActiveEpisodeIfMatching(ep.id)
                } else {
                    failedAutoDownloadIds.add(ep.id)
                }
            }

            val plan = downloadManager.enforceStorageAndRetentionPolicies(
                completedIds = completedIds,
                autoDeleteCompleted = autoDeleteCompleted,
                maxPerChannel = maxPerChannel,
                storageLimitMb = userPrefs.storageLimitMbFlow.first(),
                activeEpisodeId = PlaybackManager.activeEpisodeState.value?.id
            )
            plan.episodesToDelete.forEach { ep ->
                syncRepo.syncDownloadedEpisode(ep.id, false)
                refreshActiveEpisodeIfMatching(ep.id)
            }

            _downloadStorageRefreshTrigger.update { it + 1 }

            if (showToast) {
                withContext(Dispatchers.Main) {
                    val msg = if (downloadedCount > 0) {
                        "$downloadedCount novo(s) episódio(s) baixado(s)"
                    } else {
                        "Canais subscritos já estão atualizados"
                    }
                    Toast.makeText(application, msg, Toast.LENGTH_SHORT).show()
                }
            }
        } finally {
            _isManagingAutoDownloads.value = false
        }
    }

    fun clearAllOfflineEpisodes() {
        scope.launch(Dispatchers.IO) {
            downloadManager.deleteAllDownloads()
            CloudSyncRepository.getInstance(application).clearDownloadedEpisodesSync()
            val current = PlaybackManager.activeEpisodeState.value
            if (current != null) {
                PlaybackManager.updateActiveEpisode(
                    current.copy(isSavedForOffline = false, isDownloaded = false, localFilePath = null)
                )
            }
            _downloadStorageRefreshTrigger.update { it + 1 }
            withContext(Dispatchers.Main) {
                Toast.makeText(application, "Todos os downloads removidos", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
