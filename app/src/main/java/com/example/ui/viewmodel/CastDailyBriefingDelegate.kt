package com.example.ui.viewmodel

import android.app.Application
import com.example.core.ai.BriefingTtsPlayer
import com.example.data.api.DailyBriefingAndQueueAiHelper
import com.example.data.api.DailyBriefingResult
import com.example.data.api.SmartQueuePlanResult
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

internal class CastDailyBriefingDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val subscribedChannelsFlow: StateFlow<List<PodcastChannel>>,
    private val selectedTopicsFlow: StateFlow<Set<String>>,
    private val completedEpisodeIdsFlow: StateFlow<Set<String>>,
    private val playPlaylist: (List<PodcastEpisode>) -> Unit,
    private val addToWaitingList: (PodcastEpisode) -> Boolean,
    private val playNextInQueue: (PodcastEpisode) -> Boolean,
    private val clearWaitingList: () -> Unit
) {
    private val ttsPlayer = BriefingTtsPlayer(application)

    private val _dailyBriefing = MutableStateFlow<DailyBriefingResult?>(null)
    val dailyBriefing: StateFlow<DailyBriefingResult?> = _dailyBriefing.asStateFlow()

    private val _briefingEpisodes = MutableStateFlow<List<PodcastEpisode>>(emptyList())
    val briefingEpisodes: StateFlow<List<PodcastEpisode>> = _briefingEpisodes.asStateFlow()

    private val _isLoadingBriefing = MutableStateFlow(false)
    val isLoadingBriefing: StateFlow<Boolean> = _isLoadingBriefing.asStateFlow()

    val isSpeakingBriefing: StateFlow<Boolean> = ttsPlayer.isSpeaking

    private val _smartQueuePlan = MutableStateFlow<SmartQueuePlanResult?>(null)
    val smartQueuePlan: StateFlow<SmartQueuePlanResult?> = _smartQueuePlan.asStateFlow()

    private val _smartQueuePreviewEpisodes = MutableStateFlow<List<PodcastEpisode>>(emptyList())
    val smartQueuePreviewEpisodes: StateFlow<List<PodcastEpisode>> = _smartQueuePreviewEpisodes.asStateFlow()

    private val _isBuildingSmartQueue = MutableStateFlow(false)
    val isBuildingSmartQueue: StateFlow<Boolean> = _isBuildingSmartQueue.asStateFlow()

    fun refreshDailyBriefing(forceRefresh: Boolean = false) {
        if (!forceRefresh && _dailyBriefing.value != null) return
        if (_isLoadingBriefing.value) return
        scope.launch(Dispatchers.IO) {
            _isLoadingBriefing.value = true
            try {
                val allEps = repository.allEpisodes.firstOrNull().orEmpty()
                val subFeeds = subscribedChannelsFlow.value.map { it.feedUrl }.toSet()
                val subEps = allEps.filter { it.feedUrl in subFeeds }
                val result = DailyBriefingAndQueueAiHelper.generateDailyBriefing(
                    subscribedEpisodes = subEps,
                    fallbackEpisodes = allEps,
                    likedTopics = selectedTopicsFlow.value
                )
                val byId = allEps.associateBy { it.id }
                _dailyBriefing.value = result
                _briefingEpisodes.value = result.episodeIds.mapNotNull { byId[it] }
            } finally {
                _isLoadingBriefing.value = false
            }
        }
    }

    fun toggleBriefingVoiceReadout() {
        if (ttsPlayer.isSpeaking.value) {
            ttsPlayer.stop()
            return
        }
        val text = _dailyBriefing.value?.let { "${it.headline}. ${it.summaryText}" }.orEmpty()
        if (text.isNotBlank()) {
            ttsPlayer.speak(text)
        }
    }

    fun speakText(text: String) = ttsPlayer.speak(text)

    fun stopBriefingVoice() = ttsPlayer.stop()

    fun playDailyBriefingEpisodes() {
        val list = _briefingEpisodes.value
        if (list.isNotEmpty()) {
            playPlaylist(list)
        }
    }

    fun generateSmartQueuePreview(prompt: String) {
        val clean = prompt.trim()
        if (clean.isBlank() || _isBuildingSmartQueue.value) return
        scope.launch(Dispatchers.IO) {
            _isBuildingSmartQueue.value = true
            try {
                val allEps = repository.allEpisodes.firstOrNull().orEmpty()
                val (plan, episodes) = DailyBriefingAndQueueAiHelper.buildSmartQueue(
                    context = application,
                    promptText = clean,
                    localEpisodes = allEps,
                    completedIds = completedEpisodeIdsFlow.value
                )
                _smartQueuePlan.value = plan
                _smartQueuePreviewEpisodes.value = episodes
            } finally {
                _isBuildingSmartQueue.value = false
            }
        }
    }

    fun applySmartQueuePreview(replaceExisting: Boolean): Int {
        val episodes = _smartQueuePreviewEpisodes.value
        if (episodes.isEmpty()) return 0
        if (replaceExisting) {
            clearWaitingList()
        }
        var added = 0
        if (replaceExisting) {
            episodes.forEach { if (addToWaitingList(it)) added++ }
        } else {
            episodes.asReversed().forEach { if (playNextInQueue(it)) added++ }
        }
        return added
    }

    fun clearSmartQueuePreview() {
        _smartQueuePlan.value = null
        _smartQueuePreviewEpisodes.value = emptyList()
    }

    fun onCleared() {
        ttsPlayer.shutdown()
    }
}
