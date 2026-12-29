package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import com.example.core.ai.AsrProvider
import com.example.core.ai.UserAiCredentialStore
import com.example.data.api.GeminiClient
import com.example.data.api.WhisperTranscriptionClient
import com.example.data.database.AiLoadStatus
import com.example.data.database.EpisodeAiCacheContract
import com.example.data.database.EpisodeAiCacheDao
import com.example.data.database.EpisodeAiCacheEntity
import com.example.data.database.EpisodeAiUiState
import com.example.data.database.EpisodeSmartSummary
import com.example.data.database.EpisodeTranscript
import com.example.data.database.PodcastEpisode
import com.example.data.database.TranscriptSource
import com.example.data.network.DataSaverNetworkGuard
import com.example.data.repository.CastRepository
import com.example.data.rss.FullEpisodeTranscriber
import com.example.data.rss.TranscriptCueParser
import com.example.data.rss.TranscriptHelper
import com.example.data.rss.TranscriptProgress
import kotlinx.coroutines.CancellationException

internal sealed interface TranscriptRunOutcome {
    data class Success(val transcript: EpisodeTranscript, val insight: String) : TranscriptRunOutcome
    data class NoKey(val message: String) : TranscriptRunOutcome
    data object CreatorUnavailable : TranscriptRunOutcome
    data object NeedsDataSaverConfirmation : TranscriptRunOutcome
    data class Failed(val message: String) : TranscriptRunOutcome
}

internal class TranscriptPipelineOrchestrator(
    private val context: Context,
    private val repository: CastRepository,
    private val aiCacheDao: EpisodeAiCacheDao,
    private val isDataSaverEnabled: () -> Boolean
) {
    suspend fun loadCached(
        episodeId: String,
        onTranscriptLoaded: (EpisodeTranscript) -> Unit,
        onInsightLoaded: (String) -> Unit,
        onSummaryLoaded: (EpisodeSmartSummary) -> Unit,
        onRawFallbackLoaded: (String) -> Unit
    ) {
        val cached = runCatching { aiCacheDao.getByEpisodeId(episodeId) }.getOrNull() ?: return
        val status = EpisodeAiCacheContract.parseStatus(cached.status)
        val decodedTranscript = EpisodeAiCacheContract.decodeTranscript(cached.transcriptJson)
            ?: cached.transcriptText.takeIf { it.isNotBlank() }?.let { raw ->
                TranscriptCueParser.parseToTranscript(
                    episodeId = episodeId,
                    rawText = raw,
                    source = TranscriptSource.CACHED,
                    status = if (status == AiLoadStatus.PARTIAL) AiLoadStatus.PARTIAL else AiLoadStatus.READY,
                    fallbackLanguage = cached.transcriptLanguage.ifBlank { "pt" }
                )
            }
        if (decodedTranscript != null) {
            onTranscriptLoaded(decodedTranscript.copy(status = if (status == AiLoadStatus.PARTIAL) AiLoadStatus.PARTIAL else AiLoadStatus.READY))
        } else if (cached.transcriptText.isNotBlank()) {
            onRawFallbackLoaded(cached.transcriptText)
        }
        if (cached.transcriptInsight.isNotBlank()) {
            onInsightLoaded(cached.transcriptInsight)
        }
        val decodedSummary = EpisodeAiCacheContract.decodeSummary(cached.summaryJson)
        if (decodedSummary != null && decodedSummary.isMeaningful()) {
            onSummaryLoaded(decodedSummary)
        }
    }

    suspend fun resolveOrTranscribe(
        episode: PodcastEpisode,
        forceRefresh: Boolean,
        bypassDataSaver: Boolean,
        currentSummary: () -> EpisodeSmartSummary?,
        onProgress: (TranscriptProgress) -> Unit,
        onPartialTranscript: suspend (EpisodeTranscript) -> Unit,
        creatorOnly: Boolean = false
    ): TranscriptRunOutcome {
        val dbEpisode = repository.getEpisodeById(episode.id)
        val effectiveEp = dbEpisode ?: episode
        val audioFp = EpisodeAiCacheContract.computeAudioFingerprint(effectiveEp.audioUrl)
        val combinedTranscriptUrl = episode.transcriptUrl.ifBlank { dbEpisode?.transcriptUrl.orEmpty() }
        val feedHash = EpisodeAiCacheContract.computeFeedHash(
            feedUrl = effectiveEp.feedUrl,
            transcriptUrl = combinedTranscriptUrl,
            chaptersUrl = effectiveEp.chaptersUrl,
            description = effectiveEp.description
        )
        val existingCache = runCatching { aiCacheDao.getByEpisodeId(episode.id) }.getOrNull()

        if (!forceRefresh && existingCache != null &&
            EpisodeAiCacheContract.isCacheValid(existingCache, audioFp, feedHash)
        ) {
            val cachedStructured = EpisodeAiCacheContract.decodeTranscript(existingCache.transcriptJson)
                ?: existingCache.transcriptText.takeIf { it.isNotBlank() }?.let { raw ->
                    TranscriptCueParser.parseToTranscript(
                        episodeId = episode.id,
                        rawText = raw,
                        source = TranscriptSource.CACHED,
                        status = AiLoadStatus.READY,
                        fallbackLanguage = effectiveEp.language,
                        episodeDurationMs = effectiveEp.fullDurationMs
                    )
                }
            if (cachedStructured != null && cachedStructured.cues.isNotEmpty()) {
                return TranscriptRunOutcome.Success(
                    transcript = cachedStructured.copy(status = AiLoadStatus.READY),
                    insight = existingCache.transcriptInsight
                )
            }
        }

        // Step 1: Creator-first zero-cost lookup (<podcast:transcript> + show notes links)
        val creatorTranscript = TranscriptHelper.fetchCreatorTranscript(
            episodeId = episode.id,
            transcriptUrl = combinedTranscriptUrl,
            description = effectiveEp.description,
            fallbackLanguage = effectiveEp.language,
            episodeDurationMs = effectiveEp.fullDurationMs
        )
        if (creatorTranscript != null && creatorTranscript.cues.isNotEmpty()) {
            persistStructuredCache(
                episodeId = episode.id,
                transcript = creatorTranscript,
                insight = existingCache?.transcriptInsight.orEmpty(),
                summary = currentSummary(),
                audioFp = audioFp,
                feedHash = feedHash,
                status = AiLoadStatus.READY,
                errorMessage = ""
            )
            return TranscriptRunOutcome.Success(
                transcript = creatorTranscript,
                insight = existingCache?.transcriptInsight.orEmpty()
            )
        }

        if (creatorOnly) {
            return TranscriptRunOutcome.CreatorUnavailable
        }

        // Step 2: Strict BYOK enforcement before touching audio streams
        val store = UserAiCredentialStore.getInstance(context)
        val provider = store.resolveBestAsrProvider()
        if (provider == null || store.getProviderApiKeyOrNull(provider).isNullOrBlank()) {
            val noKeyMsg = "Este episódio não inclui transcrição do criador. Adicione a sua chave pessoal (Gemini, OpenAI ou Groq) em Definições para transcrever com IA."
            if (existingCache == null || existingCache.transcriptText.isBlank()) {
                persistStatusOnly(episode.id, audioFp, feedHash, AiLoadStatus.NO_KEY, noKeyMsg)
            }
            return TranscriptRunOutcome.NoKey(noKeyMsg)
        }

        // Step 3: Data Saver / metered cellular guardrail before streaming remote audio chunks
        if (!bypassDataSaver && DataSaverNetworkGuard.requiresRemoteAudioConfirmation(
                context = context,
                episode = effectiveEp,
                dataSaverEnabled = isDataSaverEnabled()
            )
        ) {
            return TranscriptRunOutcome.NeedsDataSaverConfirmation
        }

        // Step 4: Progressive chunked BYOK AI transcription
        val aiTranscript = try {
            FullEpisodeTranscriber.transcribeFullEpisode(
                episode = effectiveEp,
                hasUserCredential = { store.getProviderApiKeyOrNull(provider) != null },
                chunkTranscriber = { bytes, mime, title, creator, lang, offsetSec ->
                    when (provider) {
                        AsrProvider.GEMINI -> GeminiClient.transcribeAudio(bytes, mime, title, creator, lang, offsetSec)
                        AsrProvider.OPENAI, AsrProvider.GROQ -> WhisperTranscriptionClient.transcribeAudio(
                            context = context,
                            provider = provider,
                            audioBytes = bytes,
                            mimeType = mime,
                            language = lang,
                            offsetSeconds = offsetSec
                        )
                    }
                },
                onProgress = onProgress,
                onPartialTranscript = { partial ->
                    onPartialTranscript(partial)
                    persistStructuredCache(
                        episodeId = episode.id,
                        transcript = partial,
                        insight = existingCache?.transcriptInsight.orEmpty(),
                        summary = currentSummary(),
                        audioFp = audioFp,
                        feedHash = feedHash,
                        status = AiLoadStatus.PARTIAL,
                        errorMessage = ""
                    )
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            val safeErr = store.redactWithStoredSecret(t.localizedMessage)
            Log.e("TranscriptOrchestrator", "Falha na transcrição IA ${episode.id}: $safeErr")
            val msg = "Erro ao transcrever com IA: ${safeErr.ifBlank { "tente novamente" }}"
            if (existingCache == null || existingCache.transcriptText.isBlank()) {
                persistStatusOnly(episode.id, audioFp, feedHash, AiLoadStatus.FAILED, msg)
            }
            return TranscriptRunOutcome.Failed(msg)
        }

        return if (aiTranscript != null && aiTranscript.cues.isNotEmpty()) {
            val finalized = aiTranscript.copy(
                source = TranscriptSource.AI_GENERATED,
                status = AiLoadStatus.READY
            )
            persistStructuredCache(
                episodeId = episode.id,
                transcript = finalized,
                insight = existingCache?.transcriptInsight.orEmpty(),
                summary = currentSummary(),
                audioFp = audioFp,
                feedHash = feedHash,
                status = AiLoadStatus.READY,
                errorMessage = ""
            )
            TranscriptRunOutcome.Success(
                transcript = finalized,
                insight = existingCache?.transcriptInsight.orEmpty()
            )
        } else {
            val reason = if (combinedTranscriptUrl.isNotBlank()) {
                "Não foi possível transferir a transcrição do criador nem processar o áudio deste episódio."
            } else {
                "Não foi possível extrair áudio válido deste episódio para transcrição."
            }
            if (existingCache == null || existingCache.transcriptText.isBlank()) {
                persistStatusOnly(episode.id, audioFp, feedHash, AiLoadStatus.FAILED, reason)
            }
            TranscriptRunOutcome.Failed(reason)
        }
    }

    suspend fun persistStructuredCache(
        episodeId: String,
        transcript: EpisodeTranscript?,
        insight: String,
        summary: EpisodeSmartSummary?,
        audioFp: String,
        feedHash: String,
        status: AiLoadStatus,
        errorMessage: String
    ) {
        runCatching {
            val prev = aiCacheDao.getByEpisodeId(episodeId)
            val now = System.currentTimeMillis()
            val effectiveSource = transcript?.source
                ?: EpisodeAiCacheContract.parseTranscriptSource(prev?.transcriptSource)
            val ttl = EpisodeAiCacheContract.resolveTtlMs(effectiveSource)
            aiCacheDao.upsert(
                EpisodeAiCacheEntity(
                    episodeId = episodeId,
                    transcriptText = transcript?.toDisplayText() ?: prev?.transcriptText.orEmpty(),
                    transcriptInsight = insight.ifBlank { prev?.transcriptInsight.orEmpty() },
                    qaHistoryJson = prev?.qaHistoryJson.orEmpty(),
                    updatedAtMs = now,
                    audioUrlFingerprint = audioFp.ifBlank { prev?.audioUrlFingerprint.orEmpty() },
                    feedHash = feedHash.ifBlank { prev?.feedHash.orEmpty() },
                    transcriptJson = transcript?.let { EpisodeAiCacheContract.encodeTranscript(it) }
                        ?: prev?.transcriptJson.orEmpty(),
                    transcriptSource = effectiveSource.name,
                    transcriptLanguage = transcript?.language ?: prev?.transcriptLanguage.orEmpty(),
                    summaryJson = summary?.let { EpisodeAiCacheContract.encodeSummary(it) }
                        ?: prev?.summaryJson.orEmpty(),
                    status = status.name,
                    errorMessage = errorMessage,
                    expiresAtMs = now + ttl
                )
            )
        }
    }

    private suspend fun persistStatusOnly(
        episodeId: String,
        audioFp: String,
        feedHash: String,
        status: AiLoadStatus,
        error: String
    ) {
        runCatching {
            val prev = aiCacheDao.getByEpisodeId(episodeId)
            aiCacheDao.upsert(
                EpisodeAiCacheEntity(
                    episodeId = episodeId,
                    transcriptText = prev?.transcriptText.orEmpty(),
                    transcriptInsight = prev?.transcriptInsight.orEmpty(),
                    qaHistoryJson = prev?.qaHistoryJson.orEmpty(),
                    updatedAtMs = System.currentTimeMillis(),
                    audioUrlFingerprint = audioFp,
                    feedHash = feedHash,
                    transcriptJson = prev?.transcriptJson.orEmpty(),
                    transcriptSource = prev?.transcriptSource.orEmpty(),
                    transcriptLanguage = prev?.transcriptLanguage.orEmpty(),
                    summaryJson = prev?.summaryJson.orEmpty(),
                    status = status.name,
                    errorMessage = error,
                    expiresAtMs = 0L
                )
            )
        }
    }
}
