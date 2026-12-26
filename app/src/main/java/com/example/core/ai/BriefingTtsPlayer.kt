package com.example.core.ai

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

class BriefingTtsPlayer(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var isEngineReady = false
    private var pendingText: String? = null

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _isPreparing = MutableStateFlow(false)
    val isPreparing: StateFlow<Boolean> = _isPreparing.asStateFlow()

    fun speak(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        if (isEngineReady && tts != null) {
            speakInternal(clean)
            return
        }
        pendingText = clean
        _isPreparing.value = true
        if (tts == null) {
            tts = TextToSpeech(context.applicationContext) { status ->
                _isPreparing.value = false
                if (status == TextToSpeech.SUCCESS) {
                    isEngineReady = true
                    configureLocale()
                    attachListener()
                    pendingText?.let { queued ->
                        pendingText = null
                        speakInternal(queued)
                    }
                } else {
                    pendingText = null
                    _isSpeaking.value = false
                }
            }
        }
    }

    private fun configureLocale() {
        val engine = tts ?: return
        val candidates = listOf(Locale.forLanguageTag("pt-PT"), Locale.forLanguageTag("pt-BR"), Locale.getDefault())
        for (locale in candidates) {
            val res = engine.setLanguage(locale)
            if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                break
            }
        }
        engine.setSpeechRate(1.02f)
    }

    private fun attachListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                _isSpeaking.value = true
            }

            override fun onDone(utteranceId: String?) {
                _isSpeaking.value = false
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                _isSpeaking.value = false
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                _isSpeaking.value = false
            }
        })
    }

    private fun speakInternal(text: String) {
        val engine = tts ?: return
        val chunks = chunkText(text, 3500)
        if (chunks.isEmpty()) return
        _isSpeaking.value = true
        chunks.forEachIndexed { index, part ->
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val id = "${UUID.randomUUID()}_$index"
            engine.speak(part, mode, null, id)
        }
    }

    private fun chunkText(text: String, maxChars: Int): List<String> {
        if (text.length <= maxChars) return listOf(text)
        val result = mutableListOf<String>()
        var idx = 0
        while (idx < text.length) {
            val end = minOf(idx + maxChars, text.length)
            result += text.substring(idx, end)
            idx = end
        }
        return result
    }

    fun stop() {
        pendingText = null
        _isPreparing.value = false
        _isSpeaking.value = false
        runCatching { tts?.stop() }
    }

    fun shutdown() {
        stop()
        runCatching { tts?.shutdown() }
        tts = null
        isEngineReady = false
    }
}
