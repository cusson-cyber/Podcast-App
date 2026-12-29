package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import com.example.core.ai.UserAiCredentialStore
import com.example.core.player.PlaybackManager
import com.example.data.api.EpisodeSmartSummaryHelper
import com.example.data.api.GeminiEpisodeInsightsHelper
import com.example.data.api.RelatedEpisodeInsights
import com.example.data.database.AiLoadStatus
import com.example.data.database.AppDatabase
import com.example.data.database.EpisodeAiCacheContract
import com.example.data.database.EpisodeAiUiState
import com.example.data.database.EpisodeChapter
import com.example.data.database.EpisodeSmartSummary
import com.example.data.database.EpisodeTranscript
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.data.rss.TranscriptProgress
import com.example.feature.foryou.PodcastRecommendation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

internal class CastTranscriptAndSummaryDelegate(
    private val context: Context,
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val updateFeedSummary: (episodeId: String, summary: String) -> Unit,
    private val formatTime: (Long) -> String,
    private val isDataSaverEnabled: () -> Boolean = { false }
) {
    private val aiCacheDao by lazy { AppDatabase.getDatabase(context).episodeAiCacheDao() }
    private val orchestrator by lazy {
        TranscriptPipelineOrchestrator(
            context = context,
            repository = repository,
            aiCacheDao = aiCacheDao,
            isDataSaverEnabled = isDataSaverEnabled
        )
    }

    private val transcriptJobs: ConcurrentHashMap<String, Job> = ConcurrentHashMap()
    private val inFlightSummaryIds: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    private val _generatedTranscripts = MutableStateFlow<Map<String, String>>(emptyMap())
    val generatedTranscripts: StateFlow<Map<String, String>> = _generatedTranscripts.asStateFlow()

    private val _structuredTranscripts = MutableStateFlow<Map<String, EpisodeTranscript>>(emptyMap())
    val structuredTranscripts: StateFlow<Map<String, EpisodeTranscript>> = _structuredTranscripts.asStateFlow()

    private val _structuredSummaries = MutableStateFlow<Map<String, EpisodeSmartSummary>>(emptyMap())
    val structuredSummaries: StateFlow<Map<String, EpisodeSmartSummary>> = _structuredSummaries.asStateFlow()

    private val _transcriptStates = MutableStateFlow<Map<String, EpisodeAiUiState>>(emptyMap())
    val transcriptStates: StateFlow<Map<String, EpisodeAiUiState>> = _transcriptStates.asStateFlow()

    private val _summaryStates = MutableStateFlow<Map<String, EpisodeAiUiState>>(emptyMap())
    val summaryStates: StateFlow<Map<String, EpisodeAiUiState>> = _summaryStates.asStateFlow()

    private val _transcriptInsights = MutableStateFlow<Map<String, String>>(emptyMap())
    val transcriptInsights: StateFlow<Map<String, String>> = _transcriptInsights.asStateFlow()

    private val _isTranscribing = MutableStateFlow<String?>(null)
    val isTranscribing: StateFlow<String?> = _isTranscribing.asStateFlow()

    private val _isSummarizingTranscript = MutableStateFlow<String?>(null)
    val isSummarizingTranscript: StateFlow<String?> = _isSummarizingTranscript.asStateFlow()

    private val _transcriptErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val transcriptErrors: StateFlow<Map<String, String>> = _transcriptErrors.asStateFlow()

    private val _transcriptProgress = MutableStateFlow<Map<String, TranscriptProgress>>(emptyMap())
    val transcriptProgress: StateFlow<Map<String, TranscriptProgress>> = _transcriptProgress.asStateFlow()

    private val _transcriptDataSaverConfirmIds = MutableStateFlow<Set<String>>(emptySet())
    val transcriptDataSaverConfirmIds: StateFlow<Set<String>> = _transcriptDataSaverConfirmIds.asStateFlow()

    private val _isSummarizing = MutableStateFlow<String?>(null)
    val isSummarizing: StateFlow<String?> = _isSummarizing.asStateFlow()

    private val _relatedInsights = MutableStateFlow<Map<String, RelatedEpisodeInsights>>(emptyMap())
    val relatedInsights: StateFlow<Map<String, RelatedEpisodeInsights>> = _relatedInsights.asStateFlow()

    private val _isLoadingRelated = MutableStateFlow<String?>(null)
    val isLoadingRelated: StateFlow<String?> = _isLoadingRelated.asStateFlow()

    fun loadCachedTranscript(episodeId: String) {
        if (episodeId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            orchestrator.loadCached(
                episodeId = episodeId,
                onTranscriptLoaded = { decoded ->
                    if (!_structuredTranscripts.value.containsKey(episodeId)) {
                        publishTranscript(episodeId, decoded)
                        _transcriptStates.update { it + (episodeId to EpisodeAiUiState(decoded.status)) }
                    }
                },
                onInsightLoaded = { insight ->
                    if (_transcriptInsights.value[episodeId].isNullOrBlank()) {
                        _transcriptInsights.update { it + (episodeId to insight) }
                    }
                },
                onSummaryLoaded = { decodedSummary ->
                    if (!_structuredSummaries.value.containsKey(episodeId)) {
                        _structuredSummaries.update { it + (episodeId to decodedSummary) }
                        _summaryStates.update { it + (episodeId to EpisodeAiUiState(AiLoadStatus.READY)) }
                    }
                },
                onRawFallbackLoaded = { raw ->
                    if (_generatedTranscripts.value[episodeId].isNullOrBlank()) {
                        _generatedTranscripts.update { it + (episodeId to raw) }
                    }
                }
            )
        }
    }

    fun dismissDataSaverConfirm(episodeId: String) {
        _transcriptDataSaverConfirmIds.update { it - episodeId }
    }

    fun cancelTranscript(episodeId: String) {
        val activeJob = transcriptJobs.remove(episodeId)
        activeJob?.cancel()
        _transcriptProgress.update { it - episodeId }
        _transcriptDataSaverConfirmIds.update { it - episodeId }
        if (_isTranscribing.value == episodeId) _isTranscribing.value = null
        val current = _structuredTranscripts.value[episodeId]
        val nextStatus = if (current != null && current.cues.isNotEmpty()) current.status else AiLoadStatus.IDLE
        _transcriptStates.update { it + (episodeId to EpisodeAiUiState(nextStatus)) }
    }

    fun generateTranscript(
        episode: PodcastEpisode,
        forceRefresh: Boolean = false,
        bypassDataSaver: Boolean = false,
        creatorOnly: Boolean = false
    ) {
        val existingJob = transcriptJobs[episode.id]
        if (existingJob?.isActive == true) {
            if (!forceRefresh && !bypassDataSaver) return
            existingJob.cancel()
        }
        _transcriptDataSaverConfirmIds.update { it - episode.id }

        lateinit var launchedJob: Job
        launchedJob = scope.launch(Dispatchers.IO) {
            _isTranscribing.value = episode.id
            _transcriptErrors.update { it - episode.id }
            _transcriptStates.update { it + (episode.id to EpisodeAiUiState(AiLoadStatus.LOADING)) }
            try {
                when (val outcome = orchestrator.resolveOrTranscribe(
                    episode = episode,
                    forceRefresh = forceRefresh,
                    bypassDataSaver = bypassDataSaver,
                    currentSummary = { _structuredSummaries.value[episode.id] },
                    onProgress = { progress ->
                        _transcriptProgress.update { it + (episode.id to progress) }
                    },
                    onPartialTranscript = { partial ->
                        publishTranscript(episode.id, partial)
                        _transcriptStates.update { it + (episode.id to EpisodeAiUiState(AiLoadStatus.PARTIAL)) }
                    },
                    creatorOnly = creatorOnly
                )) {
                    is TranscriptRunOutcome.Success -> {
                        publishTranscript(episode.id, outcome.transcript)
                        if (outcome.insight.isNotBlank()) {
                            _transcriptInsights.update { it + (episode.id to outcome.insight) }
                        }
                        _transcriptStates.update { it + (episode.id to EpisodeAiUiState(AiLoadStatus.READY)) }
                    }
                    is TranscriptRunOutcome.NoKey -> {
                        _transcriptErrors.update { it + (episode.id to outcome.message) }
                        _transcriptStates.update { it + (episode.id to EpisodeAiUiState(AiLoadStatus.NO_KEY, outcome.message)) }
                    }
                    TranscriptRunOutcome.CreatorUnavailable -> {
                        _transcriptStates.update { it + (episode.id to EpisodeAiUiState(AiLoadStatus.IDLE)) }
                    }
                    TranscriptRunOutcome.NeedsDataSaverConfirmation -> {
                        _transcriptDataSaverConfirmIds.update { it + episode.id }
                        _transcriptStates.update { it + (episode.id to EpisodeAiUiState(AiLoadStatus.IDLE)) }
                    }
                    is TranscriptRunOutcome.Failed -> {
                        _transcriptErrors.update { it + (episode.id to outcome.message) }
                        _transcriptStates.update { it + (episode.id to EpisodeAiUiState(AiLoadStatus.FAILED, outcome.message)) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val safeErr = UserAiCredentialStore.getInstance(context).redactWithStoredSecret(t.localizedMessage)
                Log.e("CastViewModel", "Erro na transcrição do episódio ${episode.id}: $safeErr")
                val msg = "Erro ao processar a transcrição: ${safeErr.ifBlank { "tente novamente" }}"
                _transcriptErrors.update { it + (episode.id to msg) }
                _transcriptStates.update { it + (episode.id to EpisodeAiUiState(AiLoadStatus.FAILED, msg)) }
            } finally {
                if (transcriptJobs[episode.id] === launchedJob) {
                    transcriptJobs.remove(episode.id)
                }
                _transcriptProgress.update { it - episode.id }
                if (_isTranscribing.value == episode.id) _isTranscribing.value = null
            }
        }
        transcriptJobs[episode.id] = launchedJob
    }

    private fun publishTranscript(episodeId: String, transcript: EpisodeTranscript) {
        _structuredTranscripts.update { it + (episodeId to transcript) }
        _generatedTranscripts.update { it + (episodeId to transcript.toDisplayText()) }
    }

    fun summarizeTranscriptWithGemini(episode: PodcastEpisode) {
        val structured = _structuredTranscripts.value[episode.id]
        val transcript = structured?.toCompactTextForAi() ?: _generatedTranscripts.value[episode.id]
        if (transcript.isNullOrBlank()) {
            generateTranscript(episode)
            return
        }
        scope.launch(Dispatchers.IO) {
            _isSummarizingTranscript.value = episode.id
            try {
                val takeaways = GeminiEpisodeInsightsHelper.summarizeTranscriptTakeaways(episode, transcript)
                _transcriptInsights.update { it + (episode.id to takeaways) }
                orchestrator.persistStructuredCache(
                    episodeId = episode.id,
                    transcript = structured,
                    insight = takeaways,
                    summary = _structuredSummaries.value[episode.id],
                    audioFp = EpisodeAiCacheContract.computeAudioFingerprint(episode.audioUrl),
                    feedHash = EpisodeAiCacheContract.computeFeedHash(
                        episode.feedUrl, episode.transcriptUrl, episode.chaptersUrl, episode.description
                    ),
                    status = AiLoadStatus.READY,
                    errorMessage = ""
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val safeErr = UserAiCredentialStore.getInstance(context).redactWithStoredSecret(t.localizedMessage)
                Log.e("CastViewModel", "Erro ao resumir transcrição ${episode.id}: $safeErr")
            } finally {
                if (_isSummarizingTranscript.value == episode.id) _isSummarizingTranscript.value = null
            }
        }
    }

    fun loadRelatedInsights(episode: PodcastEpisode, forceRefresh: Boolean = false) {
        if (!forceRefresh && _relatedInsights.value.containsKey(episode.id)) return
        scope.launch(Dispatchers.IO) {
            _isLoadingRelated.value = episode.id
            try {
                val insights = GeminiEpisodeInsightsHelper.discoverRelatedShowsAndEpisodes(context, episode)
                _relatedInsights.update { it + (episode.id to insights) }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val safeErr = UserAiCredentialStore.getInstance(context).redactWithStoredSecret(t.localizedMessage)
                Log.e("CastViewModel", "Erro ao descobrir relacionados para ${episode.id}: $safeErr")
            } finally {
                if (_isLoadingRelated.value == episode.id) _isLoadingRelated.value = null
            }
        }
    }

    fun generateRecommendationSummary(recommendation: PodcastRecommendation) {
        val episode = PodcastEpisode(
            id = recommendation.id,
            title = recommendation.title,
            description = recommendation.description.ifBlank { recommendation.title },
            creatorName = recommendation.author,
            creatorAvatar = recommendation.imageUrl,
            topic = recommendation.category,
            audioUrl = recommendation.audio,
            cutStartMs = 0L,
            cutEndMs = 600000L,
            fullDuration = if (recommendation.fullDurationMs > 0L) formatTime(recommendation.fullDurationMs) else "15:00",
            fullDurationMs = recommendation.fullDurationMs.takeIf { it > 0L } ?: 900000L,
            cutDuration = "10:00",
            youtubeUrl = recommendation.youtubeUrl,
            likesCount = 0,
            sharesCount = 0,
            tipsCount = 0,
            summaryText = recommendation.summaryText,
            language = recommendation.lang,
            feedUrl = recommendation.feedUrl,
            transcriptUrl = recommendation.transcriptUrl,
            chaptersUrl = recommendation.chaptersUrl,
            chaptersJson = recommendation.chaptersJson
        )
        generateEpisodeSummary(episode, forceRefresh = true)
    }

    fun generateEpisodeSummary(
        episode: PodcastEpisode,
        forceRefresh: Boolean = false,
        chapters: List<EpisodeChapter> = emptyList()
    ) {
        if (!inFlightSummaryIds.add(episode.id)) return
        scope.launch(Dispatchers.IO) {
            _isSummarizing.value = episode.id
            _summaryStates.update { it + (episode.id to EpisodeAiUiState(AiLoadStatus.LOADING)) }
            try {
                val structuredTr = _structuredTranscripts.value[episode.id]
                val transcriptSnippet = structuredTr?.toCompactTextForAi(5000)
                    ?: _generatedTranscripts.value[episode.id]
                val structured = EpisodeSmartSummaryHelper.generateStructuredSummary(
                    episode = episode,
                    chapters = chapters,
                    transcript = structuredTr,
                    transcriptFallbackText = transcriptSnippet
                )
                val flatSummary = structured.toClipboardText().ifBlank {
                    repository.generateAndSaveAISummary(episode, forceRefresh, transcriptSnippet)
                }
                _structuredSummaries.update { it + (episode.id to structured) }
                _summaryStates.update { it + (episode.id to EpisodeAiUiState(AiLoadStatus.READY)) }
                orchestrator.persistStructuredCache(
                    episodeId = episode.id,
                    transcript = structuredTr,
                    insight = _transcriptInsights.value[episode.id].orEmpty(),
                    summary = structured,
                    audioFp = EpisodeAiCacheContract.computeAudioFingerprint(episode.audioUrl),
                    feedHash = EpisodeAiCacheContract.computeFeedHash(
                        episode.feedUrl, episode.transcriptUrl, episode.chaptersUrl, episode.description
                    ),
                    status = AiLoadStatus.READY,
                    errorMessage = ""
                )
                runCatching { repository.updateEpisodeSummaryText(episode.id, flatSummary) }
                syncSummaryAcrossStates(episode, flatSummary)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val safeErr = UserAiCredentialStore.getInstance(context).redactWithStoredSecret(t.localizedMessage)
                Log.e("CastViewModel", "Erro ao gerar resumo de episódio: $safeErr")
                _summaryStates.update {
                    it + (episode.id to EpisodeAiUiState(AiLoadStatus.FAILED, safeErr.ifBlank { "Falha ao gerar resumo" }))
                }
            } finally {
                inFlightSummaryIds.remove(episode.id)
                if (_isSummarizing.value == episode.id) _isSummarizing.value = null
            }
        }
    }

    fun generateSummary(episode: PodcastEpisode, forceRefresh: Boolean = false) {
        generateEpisodeSummary(episode, forceRefresh = forceRefresh)
    }

    private suspend fun syncSummaryAcrossStates(episode: PodcastEpisode, summary: String) {
        updateFeedSummary(episode.id, summary)
        val persisted = repository.getEpisodeById(episode.id)
        val activeEp = PlaybackManager.activeEpisodeState.value
        if (persisted != null) {
            PlaybackManager.updateActiveEpisode(persisted)
        } else if (activeEp?.id == episode.id) {
            PlaybackManager.updateActiveEpisode(activeEp.copy(summaryText = summary))
        }
    }
}
