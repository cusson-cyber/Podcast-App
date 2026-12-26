package com.example.data.api

import android.content.Context
import com.example.core.ai.AsrProvider
import com.example.core.ai.UserAiCredentialStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * BYOK client for OpenAI Whisper (`whisper-1`) and Groq Whisper (`whisper-large-v3-turbo`)
 * audio transcription endpoints. Uses strictly the user's local encrypted API key from
 * [UserAiCredentialStore] — never any shared, developer, or cloud-stored key.
 */
object WhisperTranscriptionClient {
    internal const val OPENAI_ENDPOINT = "https://api.openai.com/v1/audio/transcriptions"
    internal const val GROQ_ENDPOINT = "https://api.groq.com/openai/v1/audio/transcriptions"
    internal const val OPENAI_MODEL = "whisper-1"
    internal const val GROQ_MODEL = "whisper-large-v3-turbo"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(60, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    suspend fun transcribeAudio(
        context: Context,
        provider: AsrProvider,
        audioBytes: ByteArray,
        mimeType: String,
        language: String,
        offsetSeconds: Long = 0L
    ): String? = withContext(Dispatchers.IO) {
        if (provider == AsrProvider.GEMINI || audioBytes.isEmpty()) return@withContext null
        val store = UserAiCredentialStore.getInstance(context)
        val apiKey = store.getProviderApiKeyOrNull(provider) ?: return@withContext null

        val endpoint = when (provider) {
            AsrProvider.OPENAI -> OPENAI_ENDPOINT
            AsrProvider.GROQ -> GROQ_ENDPOINT
            AsrProvider.GEMINI -> return@withContext null
        }
        val model = when (provider) {
            AsrProvider.OPENAI -> OPENAI_MODEL
            AsrProvider.GROQ -> GROQ_MODEL
            AsrProvider.GEMINI -> return@withContext null
        }
        val extension = when {
            mimeType.contains("mp4") || mimeType.contains("m4a") -> "m4a"
            mimeType.contains("ogg") -> "ogg"
            mimeType.contains("wav") -> "wav"
            mimeType.contains("aac") -> "aac"
            else -> "mp3"
        }
        val isoLang = normalizeWhisperIsoLang(language)

        val bodyBuilder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart(
                "file",
                "chunk.$extension",
                audioBytes.toRequestBody(mimeType.toMediaTypeOrNull())
            )
            .addFormDataPart("model", model)
            .addFormDataPart("response_format", "verbose_json")
        if (isoLang != null) {
            bodyBuilder.addFormDataPart("language", isoLang)
        }

        val request = Request.Builder()
            .url(endpoint)
            .header("Authorization", "Bearer $apiKey")
            .post(bodyBuilder.build())
            .build()

        return@withContext try {
            okHttpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val safeMsg = UserAiCredentialStore.redactSecrets(rawBody.take(240), apiKey)
                    runCatching { android.util.Log.w("WhisperClient", "${provider.label} HTTP ${response.code}: $safeMsg") }
                    return@withContext null
                }
                parseVerboseJsonToBracketTranscript(rawBody, offsetSeconds)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            val safe = UserAiCredentialStore.redactSecrets(t.message, apiKey)
            runCatching { android.util.Log.w("WhisperClient", "${provider.label} falhou: $safe") }
            null
        }
    }

    internal fun parseVerboseJsonToBracketTranscript(rawJson: String, offsetSeconds: Long): String? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val root = JSONObject(rawJson)
            val segments = root.optJSONArray("segments")
            val safeOffset = offsetSeconds.coerceAtLeast(0L)
            if (segments != null && segments.length() > 0) {
                val sb = StringBuilder()
                for (i in 0 until segments.length()) {
                    val seg = segments.optJSONObject(i) ?: continue
                    val text = seg.optString("text", "").trim()
                    if (text.isEmpty()) continue
                    val startSec = seg.optDouble("start", 0.0).coerceAtLeast(0.0).toLong() + safeOffset
                    sb.append('[').append(formatTimestamp(startSec)).append("] ").append(text).append('\n')
                }
                sb.toString().trim().takeIf { it.isNotBlank() }
            } else {
                val plain = root.optString("text", "").trim()
                if (plain.isEmpty()) null else "[${formatTimestamp(safeOffset)}] $plain"
            }
        }.getOrNull()
    }

    internal fun normalizeWhisperIsoLang(raw: String): String? {
        val norm = raw.trim().lowercase()
        return when {
            norm.startsWith("pt") || norm.contains("portug") -> "pt"
            norm.startsWith("en") || norm.contains("ingl") || norm.contains("english") -> "en"
            norm.startsWith("fr") || norm.contains("franc") || norm.contains("french") -> "fr"
            norm.startsWith("es") || norm.contains("espan") || norm.contains("spanish") -> "es"
            else -> null
        }
    }

    private fun formatTimestamp(totalSec: Long): String {
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (h > 0L) String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }
}
