package com.example.core.ai

import com.google.firebase.ai.type.Schema
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Disabled under LydraCast's strict app-wide BYOK policy.
 * Shared cloud/developer AI quotas are never allowed; every AI request must use
 * the user's personal encrypted API key stored in [UserAiCredentialStore].
 */
object FirebaseAiEngine {
    const val PRIMARY_MODEL = "gemini-2.5-flash"
    const val FALLBACK_MODEL = "gemini-flash-latest"

    private val _isReady = MutableStateFlow(false)
    val isReadyFlow: StateFlow<Boolean> = _isReady.asStateFlow()

    fun isReady(): Boolean = false

    fun markConfigured() {
        _isReady.value = false
    }

    internal fun resetForTest() {
        _isReady.value = false
    }

    private fun throwByokRequired(): Nothing {
        throw IllegalStateException("Chave API pessoal obrigatória. Configure a sua chave em Definições.")
    }

    suspend fun streamText(
        prompt: String,
        systemInstruction: String? = null,
        temperature: Float? = null,
        maxOutputTokens: Int = 2048,
        onPartialText: (String) -> Unit = {}
    ): String = throwByokRequired()

    suspend fun generateText(
        prompt: String,
        systemInstruction: String? = null,
        temperature: Float? = null,
        maxOutputTokens: Int = 2048
    ): String = throwByokRequired()

    suspend fun streamStructuredJson(
        prompt: String,
        schema: Schema,
        systemInstruction: String? = null,
        temperature: Float? = null,
        maxOutputTokens: Int = 4096
    ): String = throwByokRequired()

    suspend fun streamChat(
        historyPairs: List<Pair<String, String>>,
        userMessage: String,
        systemInstruction: String? = null,
        maxOutputTokens: Int = 2048,
        onPartialText: (String) -> Unit = {}
    ): String = throwByokRequired()

    suspend fun transcribeAudioChunk(
        audioBytes: ByteArray,
        mimeType: String,
        title: String,
        creatorName: String,
        language: String,
        offsetSeconds: Long = 0L
    ): String? = null
}
