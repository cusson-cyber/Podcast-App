package com.example.ui.viewmodel

import android.app.Application
import com.example.core.ai.AiCredentialStatus
import com.example.core.ai.UserAiCredentialStore
import com.example.data.api.ApplePodcastResult
import com.example.data.api.DynamicSuggestionsInput
import com.example.data.api.GeminiAppleMagicMixCurator
import com.example.data.api.GeminiByokHelper
import com.example.data.api.GeminiClient
import com.example.data.api.MagicMixDynamicSuggestionsBuilder
import com.example.data.api.MissingAiCredentialException
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.repository.AppleCatalogMaterializer
import com.example.data.repository.CastRepository
import com.example.ui.components.MagicMixPromptCardData
import com.example.ui.components.defaultMagicMixPromptCards
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import retrofit2.HttpException

sealed interface MagicMixAssistantUiState {
    data object Idle : MagicMixAssistantUiState
    data object Loading : MagicMixAssistantUiState
    data class Success(
        val answer: String,
        val suggestedShows: List<PodcastChannel> = emptyList(),
        val suggestedEpisodes: List<PodcastEpisode> = emptyList(),
        val suggestedMixTitle: String = ""
    ) : MagicMixAssistantUiState
    data class Error(val message: String, val requiresSetup: Boolean = false) : MagicMixAssistantUiState
}

internal class CastAiDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository? = null,
    selectedTopicsFlow: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
    selectedLanguagesFlow: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
    likedEpisodeIdsFlow: StateFlow<Set<String>> = MutableStateFlow(emptySet()),
    historyEpisodesFlow: StateFlow<List<PodcastEpisode>> = MutableStateFlow(emptyList()),
    subscribedChannelsFlow: StateFlow<List<PodcastChannel>> = MutableStateFlow(emptyList()),
    private val trendingPodcastsFlow: StateFlow<List<ApplePodcastResult>> = MutableStateFlow(emptyList()),
    private val onRefreshTrending: () -> Unit = {}
) {
    private val credentialStore = UserAiCredentialStore.getInstance(application)

    init {
        GeminiClient.init(application)
    }

    val aiCredentialStatus: StateFlow<AiCredentialStatus> = credentialStore.status

    private val userTasteAndLibraryFlow = combine(
        selectedTopicsFlow,
        selectedLanguagesFlow,
        likedEpisodeIdsFlow,
        historyEpisodesFlow,
        subscribedChannelsFlow
    ) { topics, languages, likedIds, history, channels ->
        DynamicSuggestionsInput(
            selectedTopics = topics,
            selectedLanguages = languages,
            likedEpisodeIds = likedIds,
            historyEpisodes = history,
            subscribedChannels = channels
        )
    }

    val dynamicSuggestionCards: StateFlow<List<MagicMixPromptCardData>> = combine(
        userTasteAndLibraryFlow,
        repository?.allEpisodes ?: flowOf(emptyList()),
        trendingPodcastsFlow
    ) { base, allEps, trending ->
        MagicMixDynamicSuggestionsBuilder.buildSuggestions(
            base.copy(
                allEpisodes = allEps,
                trendingApplePodcasts = trending
            )
        )
    }.flowOn(Dispatchers.Default).stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = defaultMagicMixPromptCards
    )

    fun refreshDynamicSuggestions(forceTrendingRefresh: Boolean = false) {
        if (forceTrendingRefresh || trendingPodcastsFlow.value.isEmpty()) {
            onRefreshTrending()
        }
    }

    private val _isValidatingKey = MutableStateFlow(false)
    val isValidatingKey: StateFlow<Boolean> = _isValidatingKey.asStateFlow()

    private val _aiConfigFeedback = MutableStateFlow<Pair<Boolean, String>?>(null)
    val aiConfigFeedback: StateFlow<Pair<Boolean, String>?> = _aiConfigFeedback.asStateFlow()

    private val _aiAssistantState = MutableStateFlow<MagicMixAssistantUiState>(MagicMixAssistantUiState.Idle)
    val aiAssistantState: StateFlow<MagicMixAssistantUiState> = _aiAssistantState.asStateFlow()

    fun refreshAiCredentialStatus() {
        credentialStore.refreshStatus()
    }

    fun clearAiConfigFeedback() {
        _aiConfigFeedback.value = null
    }

    fun pasteAndSaveClipboardKey(clipboardRaw: String?, onKeyReady: () -> Unit = {}) {
        val assessment = UserAiCredentialStore.assessApiKey(clipboardRaw)
        when (assessment.classification) {
            UserAiCredentialStore.ApiKeyFormatClassification.EMPTY -> {
                _aiConfigFeedback.value = false to
                    "A área de transferência está vazia. Copia a chave no Google AI Studio e toca novamente em Colar chave copiada."
            }
            UserAiCredentialStore.ApiKeyFormatClassification.INVALID_SHORT_OR_URL -> {
                _aiConfigFeedback.value = false to
                    "O conteúdo copiado não é uma chave API válida (mínimo 20 caracteres, sem espaços ou links)."
            }
            UserAiCredentialStore.ApiKeyFormatClassification.VALID_STANDARD,
            UserAiCredentialStore.ApiKeyFormatClassification.UNUSUAL_FORMAT -> {
                saveAndValidateUserApiKey(assessment.normalizedKey, onKeyReady = onKeyReady)
            }
        }
    }

    fun saveAndValidateUserApiKey(rawKey: String, onKeyReady: (() -> Unit)? = null) {
        val assessment = UserAiCredentialStore.assessApiKey(rawKey)
        if (!assessment.canTestAndSave) {
            _aiConfigFeedback.value = false to when (assessment.classification) {
                UserAiCredentialStore.ApiKeyFormatClassification.EMPTY ->
                    "Cole ou digite a sua chave API Gemini antes de guardar."
                else ->
                    "Chave inválida: deve ter pelo menos 20 caracteres e não conter espaços ou links."
            }
            return
        }
        val cleaned = assessment.normalizedKey
        val isUnusual = assessment.classification == UserAiCredentialStore.ApiKeyFormatClassification.UNUSUAL_FORMAT
        scope.launch {
            _isValidatingKey.value = true
            _aiConfigFeedback.value = if (isUnusual) {
                true to "Formato incomum detetado — a testar diretamente no serviço Gemini..."
            } else {
                null
            }
            val result = GeminiByokHelper.validateUserApiKey(cleaned)
            _isValidatingKey.value = false
            result.fold(
                onSuccess = {
                    val saved = credentialStore.saveUserApiKey(cleaned)
                    if (saved) {
                        _aiConfigFeedback.value = true to "Chave validada e guardada no cofre cifrado local!"
                        onKeyReady?.invoke()
                    } else {
                        _aiConfigFeedback.value = false to
                            "Não foi possível cifrar a chave neste dispositivo. Nenhum dado foi guardado em texto simples."
                    }
                },
                onFailure = { err ->
                    if (err is HttpException && (err.code() == 400 || err.code() == 401 || err.code() == 403)) {
                        _aiConfigFeedback.value = false to
                            "A API Gemini rejeitou esta chave (HTTP ${err.code()}). Verifica a chave no Google AI Studio."
                    } else {
                        // Save encrypted only so unusual/offline keys are not blocked when service is unreachable
                        val saved = credentialStore.saveUserApiKey(cleaned)
                        if (saved) {
                            val note = if (isUnusual) {
                                "Chave com formato incomum guardada de forma cifrada neste dispositivo."
                            } else {
                                "Chave guardada de forma cifrada neste dispositivo!"
                            }
                            _aiConfigFeedback.value = true to note
                            onKeyReady?.invoke()
                        } else {
                            _aiConfigFeedback.value = false to
                                "Armazenamento cifrado indisponível neste dispositivo. Chave não guardada."
                        }
                    }
                }
            )
        }
    }

    fun testUserApiKey(draftKey: String = "") {
        scope.launch {
            _isValidatingKey.value = true
            _aiConfigFeedback.value = null
            val targetKey = UserAiCredentialStore.normalizeApiKey(draftKey)
                .ifBlank { credentialStore.getUserApiKeyOrNull().orEmpty() }
            val result = if (targetKey.isBlank()) {
                Result.failure(MissingAiCredentialException())
            } else {
                GeminiByokHelper.validateUserApiKey(targetKey)
            }
            _isValidatingKey.value = false
            _aiConfigFeedback.value = result.fold(
                onSuccess = { true to it },
                onFailure = { false to GeminiByokHelper.formatUserFriendlyError(it) }
            )
        }
    }

    fun clearUserApiKey() {
        credentialStore.clearUserApiKey()
        _aiAssistantState.value = MagicMixAssistantUiState.Idle
        _aiConfigFeedback.value = true to "Chave API pessoal removida do dispositivo."
    }

    fun askMagicMixAssistant(question: String, libraryContext: String = "") {
        if (!GeminiClient.hasActiveUserCredential(application)) {
            _aiAssistantState.value = MagicMixAssistantUiState.Error(
                message = "Configure a sua chave API Gemini pessoal em Definições para usar o assistente de IA.",
                requiresSetup = true
            )
            return
        }
        val cleanQuestion = question.trim()
        if (cleanQuestion.isBlank()) return

        scope.launch(Dispatchers.IO) {
            _aiAssistantState.value = MagicMixAssistantUiState.Loading
            try {
                val aiHint = GeminiAppleMagicMixCurator.planSearchQueriesWithGemini(cleanQuestion)
                val materialized = AppleCatalogMaterializer.discoverAndMaterialize(
                    context = application,
                    rawPrompt = cleanQuestion,
                    aiQueries = aiHint?.queries.orEmpty(),
                    aiCountries = aiHint?.countries.orEmpty()
                )
                val localEps = repository?.allEpisodes?.firstOrNull().orEmpty()
                val candidates = AppleCatalogMaterializer.mergeEpisodesWithLocal(
                    rawPrompt = cleanQuestion,
                    appleEpisodes = materialized.episodes,
                    localEpisodes = localEps,
                    limit = 20
                )
                val epById = candidates.associateBy { it.id }

                val res = GeminiAppleMagicMixCurator.answerAssistantWithAppleCatalog(
                    question = cleanQuestion,
                    libraryContext = libraryContext,
                    candidateEpisodes = candidates,
                    candidateShows = materialized.shows
                )
                _aiAssistantState.value = res.fold(
                    onSuccess = { curated ->
                        MagicMixAssistantUiState.Success(
                            answer = curated.answer,
                            suggestedShows = curated.selectedShowFeedUrls
                                .mapNotNull { materialized.showByFeedUrl[it] }
                                .ifEmpty { materialized.shows.take(4) },
                            suggestedEpisodes = curated.selectedEpisodeIds
                                .mapNotNull { epById[it] }
                                .ifEmpty { candidates.take(6) },
                            suggestedMixTitle = curated.suggestedMixTitle
                        )
                    },
                    onFailure = { err ->
                        val safeMsg = credentialStore.redactWithStoredSecret(err.message)
                            .ifBlank { "Erro ao consultar Gemini." }
                        MagicMixAssistantUiState.Error(
                            message = safeMsg,
                            requiresSetup = err is MissingAiCredentialException
                        )
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val safeMsg = credentialStore.redactWithStoredSecret(t.message)
                    .ifBlank { "Serviço de IA indisponível no momento." }
                _aiAssistantState.value = MagicMixAssistantUiState.Error(
                    message = safeMsg,
                    requiresSetup = t is MissingAiCredentialException
                )
            }
        }
    }

    fun resetAssistantState() {
        _aiAssistantState.value = MagicMixAssistantUiState.Idle
    }
}
