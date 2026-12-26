package com.example.ui.viewmodel

import android.app.Application
import android.widget.Toast
import com.example.data.UserPreferencesRepository
import com.example.data.api.GeminiAppleMagicMixCurator
import com.example.data.api.GeminiClient
import com.example.data.api.MissingAiCredentialException
import com.example.data.database.CollectionFolder
import com.example.data.database.MagicMixPlaylist
import com.example.data.database.Playlist
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.database.SmartFolder
import com.example.data.database.SmartFolderWithPodcasts
import com.example.data.repository.AppleCatalogMaterializer
import com.example.data.repository.CastRepository
import com.example.data.repository.PlaylistRepository
import com.example.data.repository.SmartFolderRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MagicMixCreatedSummary(
    val mixId: String,
    val mixTitle: String,
    val episodes: List<PodcastEpisode>,
    val suggestedShows: List<PodcastChannel>,
    val usedAi: Boolean
)

internal class CastPlaylistAndFolderDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val playlistRepository: PlaylistRepository,
    private val smartFolderRepository: SmartFolderRepository,
    private val userPrefs: UserPreferencesRepository,
    private val getSavedRssFeeds: () -> List<com.example.data.database.RssChannel>,
    private val getSelectedTopics: () -> Set<String> = { emptySet() },
    private val getSelectedLanguages: () -> Set<String> = { emptySet() },
    private val completedEpisodeIds: Flow<Set<String>> = flowOf(emptySet()),
    private val onAddToWaitingList: (PodcastEpisode) -> Boolean = { false },
    private val onDownloadEpisode: (PodcastEpisode) -> Unit = {},
    private val syncStateToCloud: () -> Unit
) {
    val manualPlaylists = playlistRepository.manualPlaylists
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
    val magicMixes = playlistRepository.magicMixes
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
    val continueListening = playlistRepository.continueListening
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recentSubscribed = playlistRepository.getRecentSubscribedEpisodes()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
    val heardYesterday = playlistRepository.getHeardYesterdayFlow()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists = repository.allPlaylists

    val smartFolders = smartFolderRepository.getAllFolders()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
    val smartFoldersWithPodcasts = smartFolderRepository.getAllFoldersWithPodcasts()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val collectionFolders = userPrefs.collectionFoldersFlow
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val folderCustomization = SmartFolderCustomizationCoordinator(
        application = application,
        scope = scope,
        repository = repository,
        smartFolderRepository = smartFolderRepository,
        onAddToWaitingList = onAddToWaitingList,
        onDownloadEpisode = onDownloadEpisode,
        syncStateToCloud = syncStateToCloud
    )

    val smartFolderFeedUrls: StateFlow<Map<String, Set<String>>> =
        folderCustomization.buildSmartFolderFeedUrlsFlow(smartFoldersWithPodcasts, completedEpisodeIds)

    private val _isCreatingMagicMix = MutableStateFlow(false)
    val isCreatingMagicMix: StateFlow<Boolean> = _isCreatingMagicMix.asStateFlow()

    private val _lastCreatedMagicMixSummary = MutableStateFlow<MagicMixCreatedSummary?>(null)
    val lastCreatedMagicMixSummary: StateFlow<MagicMixCreatedSummary?> = _lastCreatedMagicMixSummary.asStateFlow()

    fun clearLastCreatedMagicMix() {
        _lastCreatedMagicMixSummary.value = null
    }

    fun createManualPlaylist(name: String) {
        scope.launch(Dispatchers.IO) {
            playlistRepository.createManualPlaylist(name)
            syncStateToCloud()
        }
    }

    fun addEpisodeToPlaylist(playlistId: String, episodeId: String) {
        scope.launch(Dispatchers.IO) {
            playlistRepository.addEpisodeToManualPlaylist(playlistId, episodeId)
            syncStateToCloud()
        }
    }

    fun removeEpisodeFromPlaylist(playlistId: String, episodeId: String) {
        scope.launch(Dispatchers.IO) {
            playlistRepository.removeEpisodeFromManualPlaylist(playlistId, episodeId)
            syncStateToCloud()
        }
    }

    fun removeEpisodeFromMagicMix(mixId: String, episodeId: String) {
        scope.launch(Dispatchers.IO) {
            playlistRepository.removeEpisodeFromMagicMix(mixId, episodeId)
            syncStateToCloud()
        }
    }

    fun saveCuratedEpisodesAsMagicMix(
        title: String,
        prompt: String,
        episodes: List<PodcastEpisode>,
        suggestedShows: List<PodcastChannel> = emptyList(),
        usedAi: Boolean = true,
        onCompleted: ((Boolean, String) -> Unit)? = null
    ) {
        if (episodes.isEmpty()) {
            onCompleted?.invoke(false, "Nenhum episódio disponível para guardar neste Mix.")
            return
        }
        scope.launch(Dispatchers.IO) {
            val distinctEps = episodes.distinctBy { it.id }.take(12)
            val mixTitle = title.ifBlank { GeminiAppleMagicMixCurator.defaultMixTitle(prompt) }
            val mix = MagicMixPlaylist(
                id = "mix_${System.currentTimeMillis()}",
                prompt = prompt.ifBlank { "Curadoria Apple Podcasts" },
                title = mixTitle,
                totalDurationMs = distinctEps.sumOf { it.fullDurationMs.coerceAtLeast(0L) }
            )
            playlistRepository.saveMagicMix(mix, distinctEps)
            _lastCreatedMagicMixSummary.value = MagicMixCreatedSummary(
                mixId = mix.id,
                mixTitle = mixTitle,
                episodes = distinctEps,
                suggestedShows = suggestedShows.take(5),
                usedAi = usedAi
            )
            syncStateToCloud()
            val msg = "Magic Mix \"$mixTitle\" guardado com ${distinctEps.size} episódios!"
            withContext(Dispatchers.Main) {
                Toast.makeText(application, msg, Toast.LENGTH_SHORT).show()
                onCompleted?.invoke(true, msg)
            }
        }
    }

    fun createMagicMix(
        prompt: String,
        onMissingCredential: (() -> Unit)? = null,
        onCompleted: ((Boolean, String) -> Unit)? = null
    ) {
        val cleanPrompt = prompt.trim()
        if (!GeminiClient.isAiReady(application)) {
            onMissingCredential?.invoke()
            onCompleted?.invoke(false, "Serviço IA indisponível. Podes continuar com o Magic Mix local.")
            return
        }

        scope.launch(Dispatchers.IO) {
            _isCreatingMagicMix.value = true
            try {
                val aiHint = if (cleanPrompt.length >= 3) {
                    GeminiAppleMagicMixCurator.planSearchQueriesWithGemini(cleanPrompt)
                } else {
                    null
                }
                val materialized = AppleCatalogMaterializer.discoverAndMaterialize(
                    context = application,
                    rawPrompt = cleanPrompt,
                    userTopics = getSelectedTopics(),
                    userLanguages = getSelectedLanguages(),
                    aiQueries = aiHint?.queries.orEmpty(),
                    aiCountries = aiHint?.countries.orEmpty()
                )
                val localEps = repository.allEpisodes.first()
                val candidates = AppleCatalogMaterializer.mergeEpisodesWithLocal(
                    rawPrompt = cleanPrompt,
                    appleEpisodes = materialized.episodes,
                    localEpisodes = localEps
                )
                val candidateById = candidates.associateBy { it.id }

                val aiResult = GeminiAppleMagicMixCurator.curateMixFromCandidates(
                    prompt = cleanPrompt,
                    candidateEpisodes = candidates,
                    candidateShows = materialized.shows
                )

                val curated = aiResult.getOrNull()
                val selectedEpisodes = curated?.selectedEpisodeIds
                    ?.mapNotNull { candidateById[it] }
                    .orEmpty()
                val selectedShows = curated?.selectedShowFeedUrls
                    ?.mapNotNull { materialized.showByFeedUrl[it] }
                    ?.ifEmpty { materialized.shows.take(4) }
                    ?: materialized.shows.take(4)

                if (selectedEpisodes.isNotEmpty()) {
                    val mixTitle = curated?.title ?: GeminiAppleMagicMixCurator.defaultMixTitle(cleanPrompt)
                    persistMixAndNotify(
                        prompt = cleanPrompt.ifBlank { "Destaques Apple & IA" },
                        mixTitle = mixTitle,
                        episodes = selectedEpisodes,
                        shows = selectedShows,
                        usedAi = true,
                        toastText = "Magic Mix criado com IA e Apple Podcasts!",
                        completionText = "Magic Mix \"$mixTitle\" criado com ${selectedEpisodes.size} episódios!",
                        onCompleted = onCompleted
                    )
                } else {
                    val error = aiResult.exceptionOrNull()
                    if (error is MissingAiCredentialException) {
                        withContext(Dispatchers.Main) {
                            onMissingCredential?.invoke()
                            onCompleted?.invoke(false, error.message ?: "Chave Gemini não configurada.")
                        }
                        return@launch
                    }
                    val fallbackEpisodes = candidates.take(10)
                    if (fallbackEpisodes.isNotEmpty()) {
                        val mixTitle = GeminiAppleMagicMixCurator.defaultMixTitle(cleanPrompt)
                        val msg = "IA indisponível (${error?.message ?: "erro"}). Mix criado com resultados reais da Apple Podcasts."
                        persistMixAndNotify(
                            prompt = cleanPrompt.ifBlank { "Destaques Apple Podcasts" },
                            mixTitle = mixTitle,
                            episodes = fallbackEpisodes,
                            shows = materialized.shows.take(4),
                            usedAi = false,
                            toastText = msg,
                            completionText = msg,
                            onCompleted = onCompleted
                        )
                    } else {
                        val msg = error?.message ?: "Nenhum episódio encontrado na Apple Podcasts ou na biblioteca."
                        withContext(Dispatchers.Main) {
                            Toast.makeText(application, msg, Toast.LENGTH_LONG).show()
                            onCompleted?.invoke(false, msg)
                        }
                    }
                }
            } finally {
                _isCreatingMagicMix.value = false
            }
        }
    }

    fun createLocalMagicMix(
        prompt: String,
        onCompleted: ((Boolean, String) -> Unit)? = null
    ) {
        val cleanPrompt = prompt.trim()
        scope.launch(Dispatchers.IO) {
            _isCreatingMagicMix.value = true
            try {
                val materialized = AppleCatalogMaterializer.discoverAndMaterialize(
                    context = application,
                    rawPrompt = cleanPrompt,
                    userTopics = getSelectedTopics(),
                    userLanguages = getSelectedLanguages()
                )
                val localEps = repository.allEpisodes.first()
                val matches = AppleCatalogMaterializer.mergeEpisodesWithLocal(
                    rawPrompt = cleanPrompt,
                    appleEpisodes = materialized.episodes,
                    localEpisodes = localEps,
                    limit = 10
                )
                if (matches.isNotEmpty()) {
                    val title = if (cleanPrompt.isBlank()) {
                        "Mix Apple · Destaques"
                    } else {
                        "Mix: ${cleanPrompt.take(26)}"
                    }
                    val msg = "Magic Mix \"$title\" criado com ${matches.size} episódios!"
                    persistMixAndNotify(
                        prompt = cleanPrompt.ifBlank { "Destaques Apple Podcasts" },
                        mixTitle = title,
                        episodes = matches,
                        shows = materialized.shows.take(4),
                        usedAi = false,
                        toastText = msg,
                        completionText = msg,
                        onCompleted = onCompleted
                    )
                } else {
                    val msg = "Não foi possível obter episódios na Apple Podcasts nem na biblioteca local."
                    withContext(Dispatchers.Main) {
                        Toast.makeText(application, msg, Toast.LENGTH_LONG).show()
                        onCompleted?.invoke(false, msg)
                    }
                }
            } finally {
                _isCreatingMagicMix.value = false
            }
        }
    }

    private suspend fun persistMixAndNotify(
        prompt: String,
        mixTitle: String,
        episodes: List<PodcastEpisode>,
        shows: List<PodcastChannel>,
        usedAi: Boolean,
        toastText: String,
        completionText: String,
        onCompleted: ((Boolean, String) -> Unit)?
    ) {
        val mix = MagicMixPlaylist(
            id = "mix_${System.currentTimeMillis()}",
            prompt = prompt,
            title = mixTitle,
            totalDurationMs = episodes.sumOf { it.fullDurationMs.coerceAtLeast(0L) }
        )
        playlistRepository.saveMagicMix(mix, episodes)
        _lastCreatedMagicMixSummary.value = MagicMixCreatedSummary(
            mixId = mix.id,
            mixTitle = mixTitle,
            episodes = episodes,
            suggestedShows = shows,
            usedAi = usedAi
        )
        syncStateToCloud()
        withContext(Dispatchers.Main) {
            Toast.makeText(application, toastText, Toast.LENGTH_SHORT).show()
            onCompleted?.invoke(true, completionText)
        }
    }

    fun deleteMagicMix(mixId: String) {
        scope.launch(Dispatchers.IO) {
            playlistRepository.deleteMagicMix(mixId)
        }
    }

    fun deleteManualPlaylist(playlistId: String) {
        scope.launch(Dispatchers.IO) {
            playlistRepository.deletePlaylist(playlistId)
        }
    }

    fun createPlaylist(name: String, theme: String, episodes: List<PodcastEpisode>) {
        scope.launch(Dispatchers.IO) {
            repository.createPlaylist(name, theme, episodes.map { it.id })
        }
    }

    fun deletePlaylist(playlist: Playlist) {
        scope.launch(Dispatchers.IO) {
            repository.deletePlaylist(playlist)
        }
    }

    fun getSmartFolderWithPodcasts(folderId: String): Flow<SmartFolderWithPodcasts?> =
        smartFolderRepository.getFolderWithPodcasts(folderId)

    fun createSmartFolder(
        title: String,
        description: String = "",
        isAutoGenerated: Boolean = false,
        initialPodcasts: List<String> = emptyList(),
        ruleJson: String = ""
    ) {
        scope.launch(Dispatchers.IO) {
            val folderId = smartFolderRepository.createFolder(title, description, isAutoGenerated, ruleJson)
            initialPodcasts.forEach { feedUrl ->
                smartFolderRepository.addPodcastToFolder(folderId, feedUrl)
            }
            syncStateToCloud()
        }
    }

    fun createAutoSmartFolder(theme: String) {
        scope.launch(Dispatchers.IO) {
            val channels = repository.allSubscribedChannels.first()
            val matchingFeeds = channels.filter {
                it.title.contains(theme, ignoreCase = true) ||
                    it.description.contains(theme, ignoreCase = true) ||
                    it.category.contains(theme, ignoreCase = true)
            }.map { it.feedUrl }

            if (matchingFeeds.isNotEmpty()) {
                createSmartFolder(
                    title = theme,
                    description = "Pasta inteligente para $theme",
                    isAutoGenerated = true,
                    initialPodcasts = matchingFeeds
                )
            }
        }
    }

    fun generateTopSmartFolders() {
        scope.launch(Dispatchers.IO) {
            val channels = repository.allSubscribedChannels.first()
            val topCategories = channels.map { it.category }
                .filter { it.isNotBlank() }
                .groupBy { it }
                .mapValues { it.value.size }
                .toList()
                .sortedByDescending { it.second }
                .take(3)
                .map { it.first }

            topCategories.forEach { category ->
                val existing = smartFolders.value.any { it.title.equals(category, ignoreCase = true) }
                if (!existing) {
                    createAutoSmartFolder(category)
                }
            }
        }
    }

    fun updateSmartFolder(folder: SmartFolder) {
        scope.launch(Dispatchers.IO) {
            smartFolderRepository.updateFolder(folder)
            syncStateToCloud()
        }
    }

    fun deleteSmartFolder(folder: SmartFolder) {
        scope.launch(Dispatchers.IO) {
            smartFolderRepository.deleteFolder(folder)
            syncStateToCloud()
        }
    }

    fun addPodcastToSmartFolder(folderId: String, feedUrl: String) {
        scope.launch(Dispatchers.IO) {
            smartFolderRepository.addPodcastToFolder(folderId, feedUrl)
            syncStateToCloud()
        }
    }

    fun removePodcastFromSmartFolder(folderId: String, feedUrl: String) {
        scope.launch(Dispatchers.IO) {
            smartFolderRepository.removePodcastFromFolder(folderId, feedUrl)
            syncStateToCloud()
        }
    }

    fun autoGroupPodcastsByFolder() {
        scope.launch {
            val currentFeeds = getSavedRssFeeds()
            if (currentFeeds.isEmpty()) return@launch
            val groupedByCategory = currentFeeds.groupBy { it.category.ifBlank { "Geral" } }
            val newFolders = groupedByCategory.map { (category, feeds) ->
                CollectionFolder(
                    id = "auto_${category.hashCode()}",
                    name = category,
                    feedUrls = feeds.map { it.feedUrl }.toSet()
                )
            }
            userPrefs.updateCollectionFolders(newFolders)
        }
    }

    fun createFolder(name: String) {
        scope.launch { userPrefs.createFolder(name) }
    }

    fun deleteFolder(folderId: String) {
        scope.launch { userPrefs.deleteFolder(folderId) }
    }

    fun addFeedToFolder(folderId: String, feedUrl: String) {
        scope.launch { userPrefs.addFeedToFolder(folderId, feedUrl) }
    }

    fun removeFeedFromFolder(folderId: String, feedUrl: String) {
        scope.launch { userPrefs.removeFeedFromFolder(folderId, feedUrl) }
    }
}
