package com.example.core.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.annotation.VisibleForTesting
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class AsrProvider(val id: String, val label: String) {
    GEMINI("gemini", "Gemini"),
    OPENAI("openai", "OpenAI Whisper"),
    GROQ("groq", "Groq Whisper");

    companion object {
        fun fromId(raw: String?): AsrProvider =
            entries.firstOrNull { it.id.equals(raw, ignoreCase = true) } ?: GEMINI
    }
}

data class AiCredentialStatus(
    val hasUserApiKey: Boolean = false,
    val maskedApiKey: String = "",
    val hasOpenAiKey: Boolean = false,
    val maskedOpenAiKey: String = "",
    val hasGroqKey: Boolean = false,
    val maskedGroqKey: String = "",
    val preferredAsrProvider: AsrProvider = AsrProvider.GEMINI
) {
    val isConfigured: Boolean
        get() = hasUserApiKey

    val isAnyAiAvailable: Boolean
        get() = hasUserApiKey

    val hasActiveAsrCredential: Boolean
        get() = when (preferredAsrProvider) {
            AsrProvider.GEMINI -> hasUserApiKey
            AsrProvider.OPENAI -> hasOpenAiKey
            AsrProvider.GROQ -> hasGroqKey
        }

    val hasAnyAsrCredential: Boolean
        get() = hasUserApiKey || hasOpenAiKey || hasGroqKey

    val activeModeLabel: String
        get() = if (hasUserApiKey) {
            "Chave API pessoal · $maskedApiKey"
        } else {
            "Sem chave · Configure em Definições"
        }

    val effectiveModeLabel: String
        get() = activeModeLabel
}

class UserAiCredentialStore private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Volatile
    private var testSecretKey: SecretKey? = null

    private val _status: MutableStateFlow<AiCredentialStatus>

    init {
        purgeLegacyPlaintextEntries()
        _status = MutableStateFlow(buildStatus())
    }

    val status: StateFlow<AiCredentialStatus> = _status.asStateFlow()

    fun refreshStatus() {
        purgeLegacyPlaintextEntries()
        _status.value = buildStatus()
    }

    /**
     * Encrypts and stores the user's personal API key using Android Keystore AES-256-GCM.
     * Fails closed (returns false without persisting plaintext) if hardware/Keystore encryption
     * is unavailable.
     */
    fun saveUserApiKey(rawKey: String): Boolean {
        val cleaned = normalizeApiKey(rawKey)
        if (cleaned.isEmpty()) {
            clearUserApiKey()
            return true
        }
        val encrypted = encrypt(cleaned) ?: run {
            refreshStatus()
            return false
        }
        prefs.edit()
            .putString(KEY_ENCRYPTED_API_KEY, encrypted)
            .putString(KEY_API_KEY_HINT, maskKey(cleaned))
            .remove(KEY_LEGACY_PLAINTEXT_TOKEN)
            .apply()
        refreshStatus()
        return true
    }

    fun clearUserApiKey() {
        prefs.edit()
            .remove(KEY_ENCRYPTED_API_KEY)
            .remove(KEY_API_KEY_HINT)
            .remove(KEY_LEGACY_PLAINTEXT_TOKEN)
            .apply()
        _status.value = buildStatus()
    }

    fun getUserApiKeyOrNull(): String? {
        val encrypted = prefs.getString(KEY_ENCRYPTED_API_KEY, null) ?: return null
        if (!encrypted.startsWith(PREFIX_KEYSTORE)) {
            clearLegacyKeyOnly()
            return null
        }
        return decrypt(encrypted)?.let { normalizeApiKey(it) }?.takeIf { it.isNotBlank() }
    }

    fun getPreferredAsrProvider(): AsrProvider =
        AsrProvider.fromId(prefs.getString(KEY_PREFERRED_ASR_PROVIDER, AsrProvider.GEMINI.id))

    fun setPreferredAsrProvider(provider: AsrProvider) {
        prefs.edit().putString(KEY_PREFERRED_ASR_PROVIDER, provider.id).apply()
        _status.value = buildStatus()
    }

    fun saveProviderApiKey(provider: AsrProvider, rawKey: String): Boolean {
        if (provider == AsrProvider.GEMINI) return saveUserApiKey(rawKey)
        val cleaned = normalizeApiKey(rawKey)
        if (cleaned.isEmpty()) {
            clearProviderApiKey(provider)
            return true
        }
        val encrypted = encrypt(cleaned) ?: run {
            refreshStatus()
            return false
        }
        val (encKey, hintKey) = providerPrefKeys(provider)
        prefs.edit().putString(encKey, encrypted).putString(hintKey, maskKey(cleaned)).apply()
        refreshStatus()
        return true
    }

    fun clearProviderApiKey(provider: AsrProvider) {
        if (provider == AsrProvider.GEMINI) {
            clearUserApiKey()
            return
        }
        val (encKey, hintKey) = providerPrefKeys(provider)
        prefs.edit().remove(encKey).remove(hintKey).apply()
        _status.value = buildStatus()
    }

    fun getProviderApiKeyOrNull(provider: AsrProvider): String? {
        if (provider == AsrProvider.GEMINI) return getUserApiKeyOrNull()
        val (encKey, _) = providerPrefKeys(provider)
        val encrypted = prefs.getString(encKey, null) ?: return null
        if (!encrypted.startsWith(PREFIX_KEYSTORE)) {
            clearProviderApiKey(provider)
            return null
        }
        return decrypt(encrypted)?.let { normalizeApiKey(it) }?.takeIf { it.isNotBlank() }
    }

    fun resolveBestAsrProvider(): AsrProvider? {
        val preferred = getPreferredAsrProvider()
        if (!getProviderApiKeyOrNull(preferred).isNullOrBlank()) return preferred
        return AsrProvider.entries.firstOrNull { !getProviderApiKeyOrNull(it).isNullOrBlank() }
    }

    private fun providerPrefKeys(provider: AsrProvider): Pair<String, String> = when (provider) {
        AsrProvider.OPENAI -> KEY_ENCRYPTED_OPENAI_KEY to KEY_OPENAI_KEY_HINT
        AsrProvider.GROQ -> KEY_ENCRYPTED_GROQ_KEY to KEY_GROQ_KEY_HINT
        AsrProvider.GEMINI -> KEY_ENCRYPTED_API_KEY to KEY_API_KEY_HINT
    }

    fun redactWithStoredSecret(raw: String?): String {
        val afterGemini = redactSecrets(raw, knownSecret = getUserApiKeyOrNull())
        val afterOpenAi = redactSecrets(afterGemini, knownSecret = getProviderApiKeyOrNull(AsrProvider.OPENAI))
        return redactSecrets(afterOpenAi, knownSecret = getProviderApiKeyOrNull(AsrProvider.GROQ))
    }

    private fun purgeLegacyPlaintextEntries() {
        val existing = prefs.getString(KEY_ENCRYPTED_API_KEY, null)
        val hasLegacyFallback = existing != null &&
            (existing.startsWith(PREFIX_LEGACY_FALLBACK) || !existing.startsWith(PREFIX_KEYSTORE))
        val hasLegacyTokenField = prefs.contains(KEY_LEGACY_PLAINTEXT_TOKEN)
        if (hasLegacyFallback || hasLegacyTokenField) {
            prefs.edit()
                .apply {
                    if (hasLegacyFallback) {
                        remove(KEY_ENCRYPTED_API_KEY)
                        remove(KEY_API_KEY_HINT)
                    }
                    if (hasLegacyTokenField) {
                        remove(KEY_LEGACY_PLAINTEXT_TOKEN)
                    }
                }
                .commit()
        }
    }

    private fun clearLegacyKeyOnly() {
        prefs.edit()
            .remove(KEY_ENCRYPTED_API_KEY)
            .remove(KEY_API_KEY_HINT)
            .apply()
    }

    private fun buildStatus(): AiCredentialStatus {
        val hasApiKey = getUserApiKeyOrNull() != null
        val hint = if (hasApiKey) prefs.getString(KEY_API_KEY_HINT, "••••").orEmpty() else ""
        val hasOpenAi = getProviderApiKeyOrNull(AsrProvider.OPENAI) != null
        val openAiHint = if (hasOpenAi) prefs.getString(KEY_OPENAI_KEY_HINT, "••••").orEmpty() else ""
        val hasGroq = getProviderApiKeyOrNull(AsrProvider.GROQ) != null
        val groqHint = if (hasGroq) prefs.getString(KEY_GROQ_KEY_HINT, "••••").orEmpty() else ""
        return AiCredentialStatus(
            hasUserApiKey = hasApiKey,
            maskedApiKey = hint,
            hasOpenAiKey = hasOpenAi,
            maskedOpenAiKey = openAiHint,
            hasGroqKey = hasGroq,
            maskedGroqKey = groqHint,
            preferredAsrProvider = getPreferredAsrProvider()
        )
    }

    private fun maskKey(key: String): String {
        if (key.length <= 8) return "••••"
        return "${key.take(4)}••••${key.takeLast(4)}"
    }

    private fun getOrCreateAesKey(): SecretKey? {
        testSecretKey?.let { return it }
        return try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            (ks.getKey(KEY_ALIAS, null) as? SecretKey) ?: run {
                val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                keyGen.init(spec)
                keyGen.generateKey()
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun encrypt(plainText: String): String? {
        val secretKey = getOrCreateAesKey() ?: return null
        return try {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORM)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val encryptedBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(1 + iv.size + encryptedBytes.size)
            combined[0] = iv.size.toByte()
            System.arraycopy(iv, 0, combined, 1, iv.size)
            System.arraycopy(encryptedBytes, 0, combined, 1 + iv.size, encryptedBytes.size)
            PREFIX_KEYSTORE + Base64.encodeToString(combined, Base64.NO_WRAP)
        } catch (_: Throwable) {
            null
        }
    }

    private fun decrypt(encoded: String): String? {
        if (!encoded.startsWith(PREFIX_KEYSTORE)) return null
        return try {
            val secretKey = getOrCreateAesKey() ?: return null
            val raw = Base64.decode(encoded.removePrefix(PREFIX_KEYSTORE), Base64.NO_WRAP)
            if (raw.size < 2) return null
            val ivLen = raw[0].toInt() and 0xFF
            if (raw.size <= 1 + ivLen) return null
            val iv = raw.copyOfRange(1, 1 + ivLen)
            val cipherBytes = raw.copyOfRange(1 + ivLen, raw.size)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }

    @VisibleForTesting
    internal fun installTestSecretKey(key: SecretKey?) {
        testSecretKey = key
        refreshStatus()
    }

    enum class ApiKeyFormatClassification {
        EMPTY,
        INVALID_SHORT_OR_URL,
        VALID_STANDARD,
        UNUSUAL_FORMAT
    }

    data class ApiKeyAssessment(
        val normalizedKey: String,
        val classification: ApiKeyFormatClassification
    ) {
        val canTestAndSave: Boolean
            get() = classification == ApiKeyFormatClassification.VALID_STANDARD ||
                classification == ApiKeyFormatClassification.UNUSUAL_FORMAT
    }

    companion object {
        internal const val PREFS_NAME = "lydracast_user_ai_creds"
        internal const val KEY_ENCRYPTED_API_KEY = "enc_gemini_api_key"
        internal const val KEY_API_KEY_HINT = "gemini_api_key_hint"
        internal const val KEY_ENCRYPTED_OPENAI_KEY = "enc_openai_api_key"
        internal const val KEY_OPENAI_KEY_HINT = "openai_api_key_hint"
        internal const val KEY_ENCRYPTED_GROQ_KEY = "enc_groq_api_key"
        internal const val KEY_GROQ_KEY_HINT = "groq_api_key_hint"
        private const val KEY_PREFERRED_ASR_PROVIDER = "pref_asr_provider"
        private const val KEY_LEGACY_PLAINTEXT_TOKEN = "gemini_api_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "lydracast_user_ai_aes_key"
        private const val AES_GCM_TRANSFORM = "AES/GCM/NoPadding"
        private const val PREFIX_KEYSTORE = "ks1:"
        private const val PREFIX_LEGACY_FALLBACK = "fb1:"
        private const val REDACTED_PLACEHOLDER = "[REDACTED]"

        private val GENERAL_KEY_REGEX = Regex("^[A-Za-z0-9._-]{20,}$")
        private val SECRET_QUERY_REGEX = Regex("([?&](?:key|api_key|apikey|token|access_token)=)[^&\\s\"')]+", RegexOption.IGNORE_CASE)
        private val BEARER_TOKEN_REGEX = Regex("(Bearer\\s+)[A-Za-z0-9._~+/=-]+", RegexOption.IGNORE_CASE)
        private val HEADER_KEY_REGEX = Regex("(x-goog-api-key\\s*[:=]\\s*)[^\\s,;\"')]+", RegexOption.IGNORE_CASE)
        private val AIZA_KEY_REGEX = Regex("AIza[0-9A-Za-z_-]{12,}")
        private val AQ_KEY_REGEX = Regex("AQ\\.[0-9A-Za-z._-]{12,}")
        private val SK_KEY_REGEX = Regex("sk-[0-9A-Za-z._-]{12,}")
        private val GSK_KEY_REGEX = Regex("gsk_[0-9A-Za-z._-]{12,}")

        fun redactSecrets(raw: String?, knownSecret: String? = null): String {
            if (raw.isNullOrBlank()) return ""
            var sanitized = raw
            val secret = knownSecret?.trim()?.takeIf { it.length >= 6 }
            if (secret != null) {
                sanitized = sanitized.replace(secret, REDACTED_PLACEHOLDER)
            }
            sanitized = SECRET_QUERY_REGEX.replace(sanitized) { "${it.groupValues[1]}$REDACTED_PLACEHOLDER" }
            sanitized = BEARER_TOKEN_REGEX.replace(sanitized) { "${it.groupValues[1]}$REDACTED_PLACEHOLDER" }
            sanitized = HEADER_KEY_REGEX.replace(sanitized) { "${it.groupValues[1]}$REDACTED_PLACEHOLDER" }
            sanitized = AIZA_KEY_REGEX.replace(sanitized, REDACTED_PLACEHOLDER)
            sanitized = AQ_KEY_REGEX.replace(sanitized, REDACTED_PLACEHOLDER)
            sanitized = SK_KEY_REGEX.replace(sanitized, REDACTED_PLACEHOLDER)
            sanitized = GSK_KEY_REGEX.replace(sanitized, REDACTED_PLACEHOLDER)
            return sanitized
        }

        fun normalizeApiKey(raw: String?): String {
            var current = raw.orEmpty().trim()
            var changed = true
            while (changed && current.length >= 2) {
                changed = false
                val first = current.first()
                val last = current.last()
                if ((first == '"' && last == '"') ||
                    (first == '\'' && last == '\'') ||
                    (first == '`' && last == '`')
                ) {
                    current = current.substring(1, current.length - 1).trim()
                    changed = true
                }
            }
            return current
        }

        fun assessApiKey(raw: String?): ApiKeyAssessment {
            val cleaned = normalizeApiKey(raw)
            if (cleaned.isEmpty()) {
                return ApiKeyAssessment(cleaned, ApiKeyFormatClassification.EMPTY)
            }
            val hasWhitespace = cleaned.any { it.isWhitespace() }
            val looksLikeUrl = cleaned.startsWith("http://", ignoreCase = true) ||
                cleaned.startsWith("https://", ignoreCase = true)
            if (cleaned.length < 20 || hasWhitespace || looksLikeUrl) {
                return ApiKeyAssessment(cleaned, ApiKeyFormatClassification.INVALID_SHORT_OR_URL)
            }
            val matchesStandardChars = GENERAL_KEY_REGEX.matches(cleaned)
            val hasKnownPrefix = cleaned.startsWith("AIza") || cleaned.startsWith("AQ.")
            return if (matchesStandardChars && hasKnownPrefix) {
                ApiKeyAssessment(cleaned, ApiKeyFormatClassification.VALID_STANDARD)
            } else {
                ApiKeyAssessment(cleaned, ApiKeyFormatClassification.UNUSUAL_FORMAT)
            }
        }

        fun isValidApiKeyFormat(raw: String?): Boolean = assessApiKey(raw).canTestAndSave

        @Volatile
        private var INSTANCE: UserAiCredentialStore? = null

        fun getInstance(context: Context): UserAiCredentialStore {
            val appCtx = context.applicationContext
            val existing = INSTANCE
            if (existing != null && existing.appContext === appCtx) return existing
            return synchronized(this) {
                val rechecked = INSTANCE
                if (rechecked != null && rechecked.appContext === appCtx) {
                    rechecked
                } else {
                    UserAiCredentialStore(appCtx).also { INSTANCE = it }
                }
            }
        }
    }
}
