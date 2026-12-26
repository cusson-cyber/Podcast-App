package com.example

import android.content.Context
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.core.ai.AiCredentialStatus
import com.example.core.ai.AsrProvider
import com.example.core.ai.UserAiCredentialStore
import com.example.data.UserPreferencesRepository
import com.example.data.api.WhisperTranscriptionClient
import com.example.feature.foryou.ForYouAiHookHelper
import com.example.feature.foryou.ForYouCountryFilter
import com.example.feature.foryou.ForYouDurationFilter
import com.example.feature.foryou.ForYouLanguageFilter
import com.example.feature.foryou.PodcastRecommendation
import com.example.ui.components.AsrProviderByokSection
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.CastForYouExternalCoordinator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import javax.crypto.KeyGenerator

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xxhdpi")
class WhisperAndForYouPrecisionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun whisperVerboseJsonAppliesOffsetAndSkipsBlankSegments() {
        val json = """
            {
              "segments": [
                {"start": 0.0, "end": 4.2, "text": "Olá bem-vindos"},
                {"start": 4.2, "end": 6.0, "text": "   "},
                {"start": 65.8, "end": 70.0, "text": "Segundo segmento"}
              ]
            }
        """.trimIndent()

        val result = WhisperTranscriptionClient.parseVerboseJsonToBracketTranscript(json, offsetSeconds = 600L)
        assertNotNull(result)
        val lines = result!!.lines()
        assertEquals(2, lines.size)
        assertEquals("[10:00] Olá bem-vindos", lines[0])
        assertEquals("[11:05] Segundo segmento", lines[1])
    }

    @Test
    fun whisperVerboseJsonFallsBackToPlainTextAndNormalizesLanguages() {
        val plainJson = """{"text": "Transcrição direta sem segmentos"}"""
        assertEquals(
            "[02:05] Transcrição direta sem segmentos",
            WhisperTranscriptionClient.parseVerboseJsonToBracketTranscript(plainJson, offsetSeconds = 125L)
        )
        assertEquals("pt", WhisperTranscriptionClient.normalizeWhisperIsoLang("pt-PT"))
        assertEquals("pt", WhisperTranscriptionClient.normalizeWhisperIsoLang("Português"))
        assertEquals("en", WhisperTranscriptionClient.normalizeWhisperIsoLang("en_US"))
        assertEquals("fr", WhisperTranscriptionClient.normalizeWhisperIsoLang("French"))
        assertNull(WhisperTranscriptionClient.normalizeWhisperIsoLang("unknown"))
    }

    @Test
    fun credentialStoreEncryptsOpenAiAndGroqKeysAndRedactsSecrets() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = UserAiCredentialStore.getInstance(context)
        val aesKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        store.installTestSecretKey(aesKey)
        store.clearUserApiKey()
        store.clearProviderApiKey(AsrProvider.OPENAI)
        store.clearProviderApiKey(AsrProvider.GROQ)

        try {
            assertFalse(store.status.value.hasAnyAsrCredential)
            assertNull(store.resolveBestAsrProvider())

            val fakeOpenAi = "sk-proj-1234567890abcdefghijklmnop"
            val fakeGroq = "gsk_1234567890abcdefghijklmnop"

            assertTrue(store.saveProviderApiKey(AsrProvider.OPENAI, fakeOpenAi))
            assertTrue(store.saveProviderApiKey(AsrProvider.GROQ, fakeGroq))
            store.setPreferredAsrProvider(AsrProvider.GROQ)

            val st = store.status.value
            assertFalse(st.hasUserApiKey)
            assertTrue(st.hasOpenAiKey)
            assertTrue(st.hasGroqKey)
            assertTrue(st.hasAnyAsrCredential)
            assertTrue(st.hasActiveAsrCredential)
            assertEquals(AsrProvider.GROQ, store.resolveBestAsrProvider())
            assertEquals(fakeOpenAi, store.getProviderApiKeyOrNull(AsrProvider.OPENAI))
            assertEquals(fakeGroq, store.getProviderApiKeyOrNull(AsrProvider.GROQ))

            val prefs = context.getSharedPreferences(UserAiCredentialStore.PREFS_NAME, Context.MODE_PRIVATE)
            val storedOpenAi = prefs.getString(UserAiCredentialStore.KEY_ENCRYPTED_OPENAI_KEY, "").orEmpty()
            val storedGroq = prefs.getString(UserAiCredentialStore.KEY_ENCRYPTED_GROQ_KEY, "").orEmpty()
            assertTrue(storedOpenAi.startsWith("ks1:"))
            assertTrue(storedGroq.startsWith("ks1:"))
            assertFalse(storedOpenAi.contains(fakeOpenAi))
            assertFalse(storedGroq.contains(fakeGroq))

            val leaked = "Error Authorization: Bearer $fakeGroq and $fakeOpenAi"
            val redacted = store.redactWithStoredSecret(leaked)
            assertFalse(redacted.contains(fakeGroq))
            assertFalse(redacted.contains(fakeOpenAi))
            assertTrue(redacted.contains("[REDACTED]"))
        } finally {
            store.clearUserApiKey()
            store.clearProviderApiKey(AsrProvider.OPENAI)
            store.clearProviderApiKey(AsrProvider.GROQ)
            store.setPreferredAsrProvider(AsrProvider.GEMINI)
            store.installTestSecretKey(null)
        }
    }

    @Test
    fun languageMatchingPreventsFrenchLeakingIntoEnglish() {
        assertFalse(ForYouAiHookHelper.matchLanguage("French", ForYouLanguageFilter.EN))
        assertFalse(ForYouAiHookHelper.matchLanguage("Français", ForYouLanguageFilter.EN))
        assertFalse(ForYouAiHookHelper.matchLanguage("fr-FR", ForYouLanguageFilter.EN))
        assertTrue(ForYouAiHookHelper.matchLanguage("English", ForYouLanguageFilter.EN))
        assertTrue(ForYouAiHookHelper.matchLanguage("en-US", ForYouLanguageFilter.EN))
        assertTrue(ForYouAiHookHelper.matchLanguage("Inglês", ForYouLanguageFilter.EN))

        assertFalse(ForYouAiHookHelper.matchLanguage("English", ForYouLanguageFilter.FR))
        assertTrue(ForYouAiHookHelper.matchLanguage("French", ForYouLanguageFilter.FR))
        assertTrue(ForYouAiHookHelper.matchLanguage("fr-CA", ForYouLanguageFilter.FR))
        assertTrue(ForYouAiHookHelper.matchLanguage("Français", ForYouLanguageFilter.FR))

        assertTrue(ForYouAiHookHelper.matchLanguage("Português", ForYouLanguageFilter.PT))
        assertTrue(ForYouAiHookHelper.matchLanguage("pt-PT", ForYouLanguageFilter.PT))
        assertFalse(ForYouAiHookHelper.matchLanguage("English", ForYouLanguageFilter.PT))
        assertFalse(ForYouAiHookHelper.matchLanguage("", ForYouLanguageFilter.PT))
        assertTrue(ForYouAiHookHelper.matchLanguage("", ForYouLanguageFilter.ALL))

        assertEquals("Português", ForYouAiHookHelper.inferLanguageLabelFromRegion("PT"))
        assertEquals("Inglês", ForYouAiHookHelper.inferLanguageLabelFromRegion("GB"))
        assertEquals("Francês", ForYouAiHookHelper.inferLanguageLabelFromRegion("FR"))
        assertEquals("", ForYouAiHookHelper.inferLanguageLabelFromRegion("DE"))
        assertEquals("", ForYouAiHookHelper.inferLanguageLabelFromRegion("CA"))
    }

    @Test
    fun filterRecommendationsDeduplicatesAndRanksExactCategoryFirst() {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val coordinator = CastForYouExternalCoordinator(
            application = context,
            scope = scope,
            userPrefs = UserPreferencesRepository(context)
        )

        val items = listOf(
            PodcastRecommendation(
                id = "fuzzy_1",
                title = "Conversa Geral",
                author = "Canal A",
                category = "Notícias",
                theme = "Geral",
                lang = "Português",
                region = "PT",
                audio = "https://cdn.example.com/a.mp3?utm_source=feed",
                imageUrl = "",
                description = "Mencionamos brevemente teatro numa crítica.",
                fullDurationMs = 900_000L
            ),
            PodcastRecommendation(
                id = "exact_1",
                title = "Palco Aberto",
                author = "Canal B",
                category = "Teatro",
                theme = "Teatro",
                lang = "Português",
                region = "PT",
                audio = "https://cdn.example.com/b.mp3?utm_medium=rss",
                imageUrl = "",
                description = "Crítica de artes cénicas.",
                fullDurationMs = 900_000L
            ),
            PodcastRecommendation(
                id = "exact_dup_url",
                title = "Palco Aberto Mirror",
                author = "Canal B2",
                category = "Teatro",
                theme = "Teatro",
                lang = "Português",
                region = "PT",
                audio = "https://cdn.example.com/b.mp3?utm_medium=apple",
                imageUrl = "",
                description = "Duplicado por URL de áudio.",
                fullDurationMs = 900_000L
            ),
            PodcastRecommendation(
                id = "exact_dup_title",
                title = "Palco Aberto",
                author = "Canal B",
                category = "Teatro",
                theme = "Teatro",
                lang = "Português",
                region = "PT",
                audio = "https://cdn.example.com/b2.mp3",
                imageUrl = "",
                description = "Duplicado por título e autor.",
                fullDurationMs = 900_000L
            ),
            PodcastRecommendation(
                id = "french_wrong_lang",
                title = "Théâtre du Soir",
                author = "Canal C",
                category = "Teatro",
                theme = "Teatro",
                lang = "French",
                region = "FR",
                audio = "https://cdn.example.com/c.mp3",
                imageUrl = "",
                description = "Pièces de théâtre.",
                fullDurationMs = 900_000L
            )
        )

        val result = coordinator.filterRecommendations(
            items = items,
            category = "Teatro",
            duration = ForYouDurationFilter.ALL,
            language = ForYouLanguageFilter.PT,
            country = ForYouCountryFilter.ALL
        )
        assertEquals(listOf("exact_1", "fuzzy_1"), result.map { it.id })
    }

    @Test
    fun asrProviderSectionFitsCompactPhoneWith48dpTargets() {
        composeRule.setContent {
            MyApplicationTheme {
                AsrProviderByokSection(
                    status = AiCredentialStatus(
                        hasUserApiKey = false,
                        hasOpenAiKey = true,
                        maskedOpenAiKey = "sk-1••••abcd",
                        hasGroqKey = false,
                        preferredAsrProvider = AsrProvider.GEMINI
                    ),
                    onCredentialsChanged = {}
                )
            }
        }

        composeRule.onNodeWithTag("asr_provider_chip_gemini").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("asr_provider_chip_openai").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("asr_provider_chip_groq").assertIsDisplayed().assertHeightIsAtLeast(48.dp)

        composeRule.onNodeWithTag("asr_provider_chip_groq").performClick()
        composeRule.onNodeWithTag("asr_provider_key_input").assertIsDisplayed()
        composeRule.onNodeWithTag("save_asr_provider_key_btn").assertIsDisplayed().assertHeightIsAtLeast(48.dp)
    }
}
