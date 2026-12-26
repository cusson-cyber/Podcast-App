package com.example

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.example.core.ai.FirebaseAiEngine
import com.example.core.ai.UserAiCredentialStore
import com.example.data.api.EpisodeQaAndChaptersAiHelper
import com.example.data.api.GeminiAppleMagicMixCurator
import com.example.data.api.GeminiByokHelper
import com.example.data.api.GeminiClient
import com.example.data.api.GeminiContent
import com.example.data.api.GeminiPart
import com.example.data.api.GeminiRequest
import com.example.data.api.MissingAiCredentialException
import com.example.data.database.PodcastEpisode
import com.example.feature.foryou.ForYouAiHookHelper
import com.example.feature.foryou.PodcastRecommendation
import com.example.feature.foryou.RecommendationSourceType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppWideByokEnforcementTest {

    private lateinit var context: Context
    private lateinit var store: UserAiCredentialStore

    private val sampleEpisode = PodcastEpisode(
        id = "ep_byok_1",
        title = "Ciência e Inovação",
        description = "Um episódio sobre energia limpa e tecnologia.",
        creatorName = "Ciência Viva",
        creatorAvatar = "",
        topic = "Ciência",
        audioUrl = "https://example.com/audio.mp3",
        cutStartMs = 0L,
        cutEndMs = 60_000L,
        fullDuration = "20:00",
        fullDurationMs = 1_200_000L,
        cutDuration = "01:00",
        youtubeUrl = "",
        likesCount = 10,
        sharesCount = 2,
        tipsCount = 0,
        summaryText = null,
        language = "PT",
        feedUrl = "https://example.com/feed.xml"
    )

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = UserAiCredentialStore.getInstance(context)
        store.installTestSecretKey(null)
        store.clearUserApiKey()
        GeminiClient.init(context)
        FirebaseAiEngine.resetForTest()
    }

    @After
    fun tearDown() {
        store.clearUserApiKey()
        store.installTestSecretKey(null)
    }

    @Test
    fun `FirebaseAiEngine remains permanently disabled even after markConfigured`() = runBlocking {
        FirebaseAiEngine.markConfigured()
        assertFalse(FirebaseAiEngine.isReady())
        assertFalse(FirebaseAiEngine.isReadyFlow.value)
        assertFalse(store.status.value.isAnyAiAvailable)
        assertFalse(GeminiClient.isAiReady(context))

        val result = runCatching { FirebaseAiEngine.generateText("Olá") }
        assertTrue(result.isFailure)
        assertNull(
            FirebaseAiEngine.transcribeAudioChunk(
                audioBytes = byteArrayOf(1, 2, 3),
                mimeType = "audio/mpeg",
                title = "T",
                creatorName = "C",
                language = "PT"
            )
        )
    }

    @Test
    fun `store fails closed without encryption key and refuses to persist plaintext`() {
        store.installTestSecretKey(null)
        val secret = "AIzaSyFailClosedSecretKey999999999"
        val saved = store.saveUserApiKey(secret)
        assertFalse(saved)
        assertNull(store.getUserApiKeyOrNull())

        val rawPrefs = context.getSharedPreferences(UserAiCredentialStore.PREFS_NAME, Context.MODE_PRIVATE)
        assertNull(rawPrefs.getString(UserAiCredentialStore.KEY_ENCRYPTED_API_KEY, null))
        assertFalse(store.status.value.isConfigured)
    }

    @Test
    fun `legacy fb1 plaintext Base64 entries are purged automatically on refresh`() {
        val rawPrefs = context.getSharedPreferences(UserAiCredentialStore.PREFS_NAME, Context.MODE_PRIVATE)
        val legacyEncoded = "fb1:" + Base64.encodeToString("AIzaSyLegacyPlaintext1234567890".toByteArray(), Base64.NO_WRAP)
        rawPrefs.edit()
            .putString(UserAiCredentialStore.KEY_ENCRYPTED_API_KEY, legacyEncoded)
            .putString(UserAiCredentialStore.KEY_API_KEY_HINT, "AIza••••7890")
            .apply()

        store.refreshStatus()
        assertNull(store.getUserApiKeyOrNull())
        assertNull(rawPrefs.getString(UserAiCredentialStore.KEY_ENCRYPTED_API_KEY, null))
        assertFalse(store.status.value.hasUserApiKey)
    }

    @Test
    fun `encrypted AES-GCM round-trip succeeds when Keystore or JVM key is present`() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        store.installTestSecretKey(key)
        val secret = "AIzaSyEncryptedSecretKey1234567890"
        assertTrue(store.saveUserApiKey(secret))
        assertEquals(secret, store.getUserApiKeyOrNull())

        val rawPrefs = context.getSharedPreferences(UserAiCredentialStore.PREFS_NAME, Context.MODE_PRIVATE)
        val storedCipher = rawPrefs.getString(UserAiCredentialStore.KEY_ENCRYPTED_API_KEY, "").orEmpty()
        assertTrue(storedCipher.startsWith("ks1:"))
        assertFalse(storedCipher.contains(secret))
        assertFalse(store.status.value.activeModeLabel.contains(secret))
    }

    @Test
    fun `all AI clients block cloud calls when no user BYOK key is configured`() = runBlocking {
        FirebaseAiEngine.markConfigured()

        val execRes = runCatching {
            GeminiClient.executeWithUserCredential(
                GeminiRequest(contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = "ping")))))
            )
        }
        assertTrue(execRes.exceptionOrNull() is MissingAiCredentialException)

        val assistantRes = GeminiByokHelper.askPodcastAssistant("Sugere podcasts")
        assertTrue(assistantRes.exceptionOrNull() is MissingAiCredentialException)

        val mixRes = GeminiByokHelper.generateMagicMixSelection("Ciência", listOf(sampleEpisode))
        assertTrue(mixRes.exceptionOrNull() is MissingAiCredentialException)

        val curateRes = GeminiAppleMagicMixCurator.curateMixFromCandidates("Ciência", listOf(sampleEpisode), emptyList())
        assertTrue(curateRes.exceptionOrNull() is MissingAiCredentialException)

        val qaRes = EpisodeQaAndChaptersAiHelper.streamEpisodeQaAnswer(
            episode = sampleEpisode,
            transcript = null,
            chapters = emptyList(),
            history = emptyList(),
            question = "Qual é o tema?",
            onPartial = {}
        )
        assertTrue(qaRes.exceptionOrNull() is MissingAiCredentialException)

        val chapters = EpisodeQaAndChaptersAiHelper.generateChaptersWithAi(sampleEpisode, "transcrição")
        assertTrue(chapters.isEmpty())

        val rec = PodcastRecommendation(
            id = "rec_1",
            title = sampleEpisode.title,
            description = sampleEpisode.description,
            author = sampleEpisode.creatorName,
            imageUrl = "",
            category = sampleEpisode.topic,
            theme = sampleEpisode.topic,
            lang = "PT",
            region = "PT",
            audio = sampleEpisode.audioUrl,
            fullDurationMs = sampleEpisode.fullDurationMs,
            sourceType = RecommendationSourceType.EXTERNAL_REPOSITORY
        )
        val hook = ForYouAiHookHelper.generateHook(rec)
        assertFalse(hook.fromCloudAi)
    }

    @Test
    fun `redactSecrets scrubs AIza, AQ, sk, Bearer, query keys, headers, and known secret`() {
        val raw = "GET https://example.com?key=secret123&token=tok999 " +
            "Bearer eyJhbGciOiJIUzI1NiJ9.abc x-goog-api-key: myHeaderKey " +
            "AIzaSyABC1234567890XYZ AQ.Ab8RN6KioAigFxe24Ti2h9 sk-proj-999999999999 custom_exact_secret_value"
        val redacted = UserAiCredentialStore.redactSecrets(raw, knownSecret = "custom_exact_secret_value")

        assertFalse(redacted.contains("secret123"))
        assertFalse(redacted.contains("tok999"))
        assertFalse(redacted.contains("eyJhbGciOiJIUzI1NiJ9.abc"))
        assertFalse(redacted.contains("myHeaderKey"))
        assertFalse(redacted.contains("AIzaSyABC1234567890XYZ"))
        assertFalse(redacted.contains("AQ.Ab8RN6KioAigFxe24Ti2h9"))
        assertFalse(redacted.contains("sk-proj-999999999999"))
        assertFalse(redacted.contains("custom_exact_secret_value"))
        assertTrue(redacted.contains("[REDACTED]"))
    }
}
