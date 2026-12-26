package com.example.ui.viewmodel

import android.app.Application
import com.example.core.ai.UserAiCredentialStore
import com.example.data.api.EpisodeQaAndChaptersAiHelper
import com.example.data.database.AppDatabase
import com.example.data.database.EpisodeAiCacheEntity
import com.example.data.database.EpisodeChapter
import com.example.data.database.EpisodeQaMessage
import com.example.data.database.PodcastEpisode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

internal class CastEpisodeAiDelegate(
    private val application: Application,
    private val scope: CoroutineScope
) {
    private val aiCacheDao by lazy { AppDatabase.getDatabase(application).episodeAiCacheDao() }
    private val jsonParser = Json { ignoreUnknownKeys = true; isLenient = true }

    private val _qaHistories = MutableStateFlow<Map<String, List<EpisodeQaMessage>>>(emptyMap())
    val qaHistories: StateFlow<Map<String, List<EpisodeQaMessage>>> = _qaHistories.asStateFlow()

    private val _qaStreamingReplies = MutableStateFlow<Map<String, String>>(emptyMap())
    val qaStreamingReplies: StateFlow<Map<String, String>> = _qaStreamingReplies.asStateFlow()

    private val _qaLoadingEpisodeId = MutableStateFlow<String?>(null)
    val qaLoadingEpisodeId: StateFlow<String?> = _qaLoadingEpisodeId.asStateFlow()

    private val _qaErrors = MutableStateFlow<Map<String, String>>(emptyMap())
    val qaErrors: StateFlow<Map<String, String>> = _qaErrors.asStateFlow()

    fun loadQaHistory(episodeId: String) {
        if (episodeId.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val cached = runCatching { aiCacheDao.getByEpisodeId(episodeId) }.getOrNull() ?: return@launch
            if (cached.qaHistoryJson.isNotBlank() && _qaHistories.value[episodeId].isNullOrEmpty()) {
                val decoded = runCatching {
                    jsonParser.decodeFromString<List<EpisodeQaMessage>>(cached.qaHistoryJson)
                }.getOrDefault(emptyList())
                if (decoded.isNotEmpty()) {
                    _qaHistories.update { it + (episodeId to decoded) }
                }
            }
        }
    }

    fun askEpisodeQuestion(
        episode: PodcastEpisode,
        question: String,
        transcript: String?,
        chapters: List<EpisodeChapter>
    ) {
        val cleanQuestion = question.trim()
        if (cleanQuestion.isBlank() || _qaLoadingEpisodeId.value == episode.id) return

        val existing = _qaHistories.value[episode.id].orEmpty()
        val userMsg = EpisodeQaMessage(
            id = UUID.randomUUID().toString(),
            role = "user",
            text = cleanQuestion
        )
        val updatedWithUser = existing + userMsg
        _qaHistories.update { it + (episode.id to updatedWithUser) }
        _qaErrors.update { it - episode.id }
        _qaStreamingReplies.update { it + (episode.id to "") }
        _qaLoadingEpisodeId.value = episode.id

        scope.launch(Dispatchers.IO) {
            try {
                val result = EpisodeQaAndChaptersAiHelper.streamEpisodeQaAnswer(
                    episode = episode,
                    transcript = transcript,
                    chapters = chapters,
                    history = existing,
                    question = cleanQuestion,
                    onPartial = { partial ->
                        _qaStreamingReplies.update { it + (episode.id to partial) }
                    }
                )
                result.fold(
                    onSuccess = { reply ->
                        val modelMsg = EpisodeQaMessage(
                            id = UUID.randomUUID().toString(),
                            role = "model",
                            text = reply
                        )
                        val finalHistory = updatedWithUser + modelMsg
                        _qaHistories.update { it + (episode.id to finalHistory) }
                        persistQaHistory(episode.id, finalHistory)
                    },
                    onFailure = { err ->
                        val safeMsg = UserAiCredentialStore.redactSecrets(err.message)
                            .ifBlank { "Não foi possível obter resposta da IA." }
                        _qaErrors.update { it + (episode.id to safeMsg) }
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val safeMsg = UserAiCredentialStore.redactSecrets(t.message)
                    .ifBlank { "Não foi possível obter resposta da IA." }
                _qaErrors.update { it + (episode.id to safeMsg) }
            } finally {
                _qaStreamingReplies.update { it - episode.id }
                if (_qaLoadingEpisodeId.value == episode.id) {
                    _qaLoadingEpisodeId.value = null
                }
            }
        }
    }

    fun clearEpisodeQa(episodeId: String) {
        _qaHistories.update { it - episodeId }
        _qaErrors.update { it - episodeId }
        _qaStreamingReplies.update { it - episodeId }
        scope.launch(Dispatchers.IO) {
            persistQaHistory(episodeId, emptyList())
        }
    }

    private suspend fun persistQaHistory(episodeId: String, messages: List<EpisodeQaMessage>) {
        runCatching {
            val prev = aiCacheDao.getByEpisodeId(episodeId)
            val encoded = if (messages.isEmpty()) "" else jsonParser.encodeToString(messages.takeLast(24))
            aiCacheDao.upsert(
                EpisodeAiCacheEntity(
                    episodeId = episodeId,
                    transcriptText = prev?.transcriptText.orEmpty(),
                    transcriptInsight = prev?.transcriptInsight.orEmpty(),
                    qaHistoryJson = encoded,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
    }
}
