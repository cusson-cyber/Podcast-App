package com.example.ui.viewmodel

import android.app.Application
import com.example.data.SmartFolderCustomization
import com.example.data.SmartFolderPrefsHelper
import com.example.data.SmartFolderPrefsState
import com.example.data.database.PodcastEpisode
import com.example.data.database.SmartFolder
import com.example.data.database.SmartFolderRuleSpec
import com.example.data.repository.CastRepository
import com.example.data.repository.SmartFolderRepository
import com.example.data.repository.SmartFolderRuleEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SmartFolderTemplateSpec(
    val id: String,
    val title: String,
    val subtitle: String,
    val colorKey: String,
    val iconKey: String,
    val rule: SmartFolderRuleSpec
)

internal class SmartFolderCustomizationCoordinator(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val smartFolderRepository: SmartFolderRepository,
    private val onAddToWaitingList: (PodcastEpisode) -> Boolean,
    private val onDownloadEpisode: (PodcastEpisode) -> Unit,
    private val syncStateToCloud: () -> Unit
) {
    private val _prefsOverride = MutableStateFlow<SmartFolderPrefsState?>(null)
    private val stateMutex = Mutex()

    val prefsState: StateFlow<SmartFolderPrefsState> = combine(
        SmartFolderPrefsHelper.prefsFlow(application),
        _prefsOverride
    ) { persisted, override ->
        override ?: persisted
    }.stateIn(scope, SharingStarted.Eagerly, SmartFolderPrefsHelper.getPrefsSync(application))

    val templates: List<SmartFolderTemplateSpec> = listOf(
        SmartFolderTemplateSpec(
            id = "morning_brief",
            title = "Expresso ≤ 20m",
            subtitle = "Episódios rápidos por ouvir",
            colorKey = "amber",
            iconKey = "bolt",
            rule = SmartFolderRuleSpec(maxDurationMinutes = 20, unplayedOnly = true)
        ),
        SmartFolderTemplateSpec(
            id = "offline_travel",
            title = "Offline Viagem",
            subtitle = "Transferidos e não ouvidos",
            colorKey = "emerald",
            iconKey = "headphones",
            rule = SmartFolderRuleSpec(unplayedOnly = true, downloadedOnly = true)
        ),
        SmartFolderTemplateSpec(
            id = "weekly_fresh",
            title = "Esta Semana",
            subtitle = "Novidades dos últimos 7 dias",
            colorKey = "cobalt",
            iconKey = "sparkles",
            rule = SmartFolderRuleSpec(unplayedOnly = true, recentDays = 7)
        ),
        SmartFolderTemplateSpec(
            id = "deep_focus",
            title = "Imersão ≤ 60m",
            subtitle = "Sessões médias por ouvir",
            colorKey = "violet",
            iconKey = "night",
            rule = SmartFolderRuleSpec(maxDurationMinutes = 60, unplayedOnly = true)
        )
    )

    fun buildSmartFolderFeedUrlsFlow(
        smartFoldersWithPodcasts: kotlinx.coroutines.flow.Flow<List<com.example.data.database.SmartFolderWithPodcasts>>,
        completedEpisodeIds: kotlinx.coroutines.flow.Flow<Set<String>>
    ): StateFlow<Map<String, Set<String>>> = combine(
        smartFoldersWithPodcasts,
        repository.allEpisodes,
        completedEpisodeIds
    ) { folders, episodes, completedIds ->
        folders.associate { entry ->
            val manualFeeds = entry.podcasts.map { it.feedUrl }.toSet()
            val rule = SmartFolderRuleEngine.decodeRule(entry.folder.ruleJson)
            val feeds = if (rule.isDynamic) {
                SmartFolderRuleEngine.evaluateMatchingEpisodes(
                    rule = rule,
                    allEpisodes = episodes,
                    downloadedIds = emptySet(),
                    completedIds = completedIds,
                    manualChannelFeedUrls = manualFeeds
                ).map { it.feedUrl }.toSet()
            } else {
                manualFeeds
            }
            entry.folder.id to feeds
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun setFolderColor(folderId: String, colorKey: String, folder: SmartFolder? = null) {
        updateCustomization(folderId, folder) { it.copy(colorKey = colorKey) }
    }

    fun setFolderIcon(folderId: String, iconKey: String, folder: SmartFolder? = null) {
        updateCustomization(folderId, folder) { it.copy(iconKey = iconKey) }
    }

    fun togglePinFolder(folderId: String, folder: SmartFolder? = null) {
        updateCustomization(folderId, folder) { it.copy(isPinned = !it.isPinned) }
    }

    fun toggleUnplayedBadge(folderId: String, folder: SmartFolder? = null) {
        updateCustomization(folderId, folder) { it.copy(showUnplayedBadge = !it.showUnplayedBadge) }
    }

    fun setFolderSortMode(folderId: String, sortMode: String, folder: SmartFolder? = null) {
        updateCustomization(folderId, folder) { it.copy(sortMode = sortMode) }
    }

    fun createStyledManualFolder(
        title: String,
        description: String,
        colorKey: String,
        iconKey: String,
        initialPodcasts: List<String>
    ) {
        val cleanTitle = title.trim()
        if (cleanTitle.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val folderId = smartFolderRepository.createFolder(
                title = cleanTitle,
                description = description.trim(),
                isAutoGenerated = false
            )
            initialPodcasts.distinct().forEach { feedUrl ->
                smartFolderRepository.addPodcastToFolder(folderId, feedUrl)
            }
            mutateState { state ->
                val custom = SmartFolderCustomization(
                    folderId = folderId,
                    colorKey = colorKey,
                    iconKey = iconKey
                )
                state.copy(
                    customizations = state.customizations + (folderId to custom),
                    folderOrder = (listOf(folderId) + state.folderOrder).distinct()
                )
            }
            syncStateToCloud()
        }
    }

    fun createFromTemplate(templateId: String) {
        val spec = templates.firstOrNull { it.id == templateId } ?: return
        scope.launch(Dispatchers.IO) {
            val existing = smartFolderRepository.getAllFolders().first()
                .any { it.title.equals(spec.title, ignoreCase = true) }
            if (existing) return@launch

            val encoded = SmartFolderRuleEngine.encodeRule(spec.rule)
            val desc = SmartFolderRuleEngine.buildRuleSummaryBadges(spec.rule).joinToString(" · ")
            val folderId = smartFolderRepository.createFolder(
                title = spec.title,
                description = desc,
                isAutoGenerated = true,
                ruleJson = encoded
            )
            mutateState { state ->
                val custom = SmartFolderCustomization(
                    folderId = folderId,
                    colorKey = spec.colorKey,
                    iconKey = spec.iconKey
                )
                state.copy(
                    customizations = state.customizations + (folderId to custom),
                    folderOrder = (listOf(folderId) + state.folderOrder).distinct()
                )
            }
            syncStateToCloud()
        }
    }

    fun autoGroupTopCategories(maxFolders: Int = 4) {
        scope.launch(Dispatchers.IO) {
            val channels = repository.allSubscribedChannels.first()
            val existingTitles = smartFolderRepository.getAllFolders().first()
                .map { it.title.trim().lowercase() }
                .toSet()

            val groups = channels
                .filter { it.category.isNotBlank() }
                .groupBy { it.category.trim() }
                .toList()
                .sortedByDescending { it.second.size }
                .take(maxFolders)

            val colorCycle = listOf("coral", "cobalt", "emerald", "violet")
            groups.forEachIndexed { idx, (category, shows) ->
                if (category.lowercase() !in existingTitles) {
                    val folderId = smartFolderRepository.createFolder(
                        title = category,
                        description = "Agrupada automaticamente (${shows.size} podcasts)",
                        isAutoGenerated = true
                    )
                    shows.forEach { ch ->
                        smartFolderRepository.addPodcastToFolder(folderId, ch.feedUrl)
                    }
                    mutateState { state ->
                        state.copy(
                            customizations = state.customizations + (
                                folderId to SmartFolderCustomization(
                                    folderId = folderId,
                                    colorKey = colorCycle[idx % colorCycle.size],
                                    iconKey = "sparkles"
                                )
                                ),
                            folderOrder = (state.folderOrder + folderId).distinct()
                        )
                    }
                }
            }
            syncStateToCloud()
        }
    }

    fun moveFolderInOrder(folderId: String, orderedVisibleIds: List<String>, delta: Int) {
        val currentIdx = orderedVisibleIds.indexOf(folderId)
        if (currentIdx == -1) return
        val targetIdx = (currentIdx + delta).coerceIn(0, orderedVisibleIds.lastIndex)
        if (targetIdx == currentIdx) return

        val reordered = orderedVisibleIds.toMutableList()
        val moved = reordered.removeAt(currentIdx)
        reordered.add(targetIdx, moved)

        scope.launch(Dispatchers.IO) {
            mutateState { state ->
                val remaining = state.folderOrder.filterNot { it in reordered }
                state.copy(folderOrder = reordered + remaining)
            }
        }
    }

    fun replaceManualFolderPodcasts(folderId: String, currentFeedUrls: Set<String>, desiredFeedUrls: Set<String>) {
        scope.launch(Dispatchers.IO) {
            val toAdd = desiredFeedUrls - currentFeedUrls
            val toRemove = currentFeedUrls - desiredFeedUrls
            toAdd.forEach { smartFolderRepository.addPodcastToFolder(folderId, it) }
            toRemove.forEach { smartFolderRepository.removePodcastFromFolder(folderId, it) }
            if (toAdd.isNotEmpty() || toRemove.isNotEmpty()) {
                syncStateToCloud()
            }
        }
    }

    fun enqueueFolderUnplayed(episodes: List<PodcastEpisode>, completedIds: Set<String>): Int {
        val unplayed = episodes
            .filter { !it.isListened && it.id !in completedIds && it.audioUrl.isNotBlank() }
            .distinctBy { it.id }
            .take(15)
        var added = 0
        unplayed.forEach { ep ->
            if (onAddToWaitingList(ep)) added++
        }
        return added
    }

    fun downloadNextInFolder(episodes: List<PodcastEpisode>, completedIds: Set<String>, downloadedIds: Set<String>, limit: Int = 3): Int {
        val targets = episodes
            .filter { !it.isListened && it.id !in completedIds && !it.isDownloaded && it.id !in downloadedIds && it.audioUrl.isNotBlank() }
            .distinctBy { it.id }
            .take(limit)
        targets.forEach { ep -> onDownloadEpisode(ep) }
        return targets.size
    }

    private fun updateCustomization(
        folderId: String,
        folder: SmartFolder?,
        transform: (SmartFolderCustomization) -> SmartFolderCustomization
    ) {
        scope.launch(Dispatchers.IO) {
            mutateState { state ->
                val current = state.customizations[folderId]
                    ?: folder?.let { SmartFolderPrefsHelper.defaultCustomization(it) }
                    ?: SmartFolderCustomization(folderId = folderId)
                state.copy(customizations = state.customizations + (folderId to transform(current)))
            }
        }
    }

    private suspend fun mutateState(transform: (SmartFolderPrefsState) -> SmartFolderPrefsState) {
        stateMutex.withLock {
            val current = _prefsOverride.value ?: prefsState.value
            val updated = transform(current)
            _prefsOverride.value = updated
            SmartFolderPrefsHelper.saveState(application, updated)
        }
    }
}
