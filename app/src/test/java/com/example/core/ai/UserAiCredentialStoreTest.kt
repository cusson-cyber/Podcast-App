package com.example.core.ai

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.api.GeminiByokHelper
import com.example.data.api.GeminiClient
import com.example.data.api.MissingAiCredentialException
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
class UserAiCredentialStoreTest {

    private lateinit var store: UserAiCredentialStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        FirebaseAiEngine.resetForTest()
        store = UserAiCredentialStore.getInstance(context)
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        store.installTestSecretKey(key)
        store.clearUserApiKey()
        GeminiClient.init(context)
    }

    @After
    fun tearDown() {
        store.clearUserApiKey()
        store.installTestSecretKey(null)
    }

    @Test
    fun `unconfigured store reports not configured and blocks GeminiClient calls`() = runBlocking {
        assertFalse(store.status.value.isConfigured)
        assertNull(store.getUserApiKeyOrNull())
        assertFalse(GeminiClient.hasActiveUserCredential())

        val result = GeminiByokHelper.askPodcastAssistant("Sugere podcasts de ciência")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is MissingAiCredentialException)
    }

    @Test
    fun `saving user BYOK key stores masked preview without exposing raw key`() {
        val fakeKey = "AIzaSyExampleUserSecretKey12345678"
        store.saveUserApiKey(fakeKey)

        val status = store.status.value
        assertTrue(status.isConfigured)
        assertTrue(status.hasUserApiKey)
        assertEquals("AIza••••5678", status.maskedApiKey)
        assertFalse(status.activeModeLabel.contains(fakeKey))
        assertEquals(fakeKey, store.getUserApiKeyOrNull())
        assertTrue(GeminiClient.hasActiveUserCredential())

        store.clearUserApiKey()
        assertFalse(store.status.value.isConfigured)
        assertNull(store.getUserApiKeyOrNull())
    }

    @Test
    fun `saving AQ prefixed key normalizes quotes and newlines and masks safely`() {
        val aqKey = "AQ.Ab8RN6KioAigFxe24Ti2h9shMhhTsGer-FCEJ8lxYOa1UYr00g"
        store.saveUserApiKey("\n  \"$aqKey\" \r\n ")

        val status = store.status.value
        assertTrue(status.isConfigured)
        assertEquals("AQ.A••••r00g", status.maskedApiKey)
        assertFalse(status.activeModeLabel.contains(aqKey))
        assertEquals(aqKey, store.getUserApiKeyOrNull())
        assertTrue(GeminiClient.hasActiveUserCredential())
    }

    @Test
    fun `normalizeApiKey trims whitespace newlines and surrounding quotes`() {
        val aqKey = "AQ.Ab8RN6KioAigFxe24Ti2h9shMhhTsGer-FCEJ8lxYOa1UYr00g"
        val nested = " \n\r \"'`$aqKey`'\" \r\n"
        assertEquals(aqKey, UserAiCredentialStore.normalizeApiKey(nested))
        assertEquals(aqKey, UserAiCredentialStore.normalizeApiKey("\n'$aqKey'\n"))
        assertEquals(aqKey, UserAiCredentialStore.normalizeApiKey(" `$aqKey` "))
    }

    @Test
    fun `api key format validation accepts AQ, AIza, and general keys while flagging invalid text`() {
        val aqAssessment = UserAiCredentialStore.assessApiKey(
            "  \"AQ.Ab8RN6KioAigFxe24Ti2h9shMhhTsGer-FCEJ8lxYOa1UYr00g\"\n"
        )
        assertEquals(UserAiCredentialStore.ApiKeyFormatClassification.VALID_STANDARD, aqAssessment.classification)
        assertTrue(aqAssessment.canTestAndSave)

        val aizaAssessment = UserAiCredentialStore.assessApiKey("  AIzaSyA1b2C3d4E5f6G7h8I9j0K1l2M3n4O5  ")
        assertEquals(UserAiCredentialStore.ApiKeyFormatClassification.VALID_STANDARD, aizaAssessment.classification)
        assertTrue(aizaAssessment.canTestAndSave)

        val generalKey = UserAiCredentialStore.assessApiKey("custom_key.token-1234567890")
        assertEquals(UserAiCredentialStore.ApiKeyFormatClassification.UNUSUAL_FORMAT, generalKey.classification)
        assertTrue(generalKey.canTestAndSave)

        val unusualNonStandard = UserAiCredentialStore.assessApiKey("sk+unusual:key/format#1234567890")
        assertEquals(UserAiCredentialStore.ApiKeyFormatClassification.UNUSUAL_FORMAT, unusualNonStandard.classification)
        assertTrue(unusualNonStandard.canTestAndSave)

        assertEquals(
            UserAiCredentialStore.ApiKeyFormatClassification.EMPTY,
            UserAiCredentialStore.assessApiKey("   \n  ").classification
        )
        assertEquals(
            UserAiCredentialStore.ApiKeyFormatClassification.INVALID_SHORT_OR_URL,
            UserAiCredentialStore.assessApiKey("https://aistudio.google.com/apikey").classification
        )
        assertEquals(
            UserAiCredentialStore.ApiKeyFormatClassification.INVALID_SHORT_OR_URL,
            UserAiCredentialStore.assessApiKey("hello world invalid key").classification
        )
        assertEquals(
            UserAiCredentialStore.ApiKeyFormatClassification.INVALID_SHORT_OR_URL,
            UserAiCredentialStore.assessApiKey("short_key").classification
        )
        assertFalse(UserAiCredentialStore.isValidApiKeyFormat(""))
        assertFalse(UserAiCredentialStore.isValidApiKeyFormat("https://aistudio.google.com/apikey"))
        assertFalse(UserAiCredentialStore.isValidApiKeyFormat("short_key"))
    }
}
