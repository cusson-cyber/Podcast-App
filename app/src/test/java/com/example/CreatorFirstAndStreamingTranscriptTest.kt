package com.example

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.robolectric.Shadows
import org.robolectric.shadows.ShadowNetworkCapabilities
import com.example.data.database.AiLoadStatus
import com.example.data.database.EpisodeAiCacheContract
import com.example.data.database.EpisodeAiCacheEntity
import com.example.data.database.EpisodeTranscript
import com.example.data.database.PodcastEpisode
import com.example.data.database.TranscriptCue
import com.example.data.database.TranscriptSource
import com.example.data.network.DataSaverNetworkGuard
import com.example.data.rss.CreatorTranscriptLinkExtractor
import com.example.data.rss.RssParser
import com.example.data.rss.TranscriptCueParser
import com.example.data.rss.TranscriptHelper
import com.example.data.rss.TranscriptProgress
import com.example.ui.components.SpotifyTranscriptContent
import com.example.ui.components.SyncedTranscriptCard
import com.example.ui.theme.AppTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.currentAppTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h915dp-xxhdpi")
class CreatorFirstAndStreamingTranscriptTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleEpisode(
        id: String = "ep_cf_1",
        localFilePath: String? = null
    ) = PodcastEpisode(
        id = id,
        title = "Ciência em Foco",
        description = "Notas",
        creatorName = "Lydra Lab",
        creatorAvatar = "",
        topic = "Ciência",
        audioUrl = "https://cdn.example.com/ep.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "30:00",
        fullDurationMs = 1_800_000L,
        cutDuration = "10:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null,
        localFilePath = localFilePath
    )

    @Test
    fun `rssParser extracts transcript link from content encoded show notes when podcast transcript tag is absent`() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:content="http://purl.org/rss/1.0/modules/content/">
              <channel>
                <title>Canal Show Notes</title>
                <item>
                  <title>Episódio Show Notes</title>
                  <enclosure url="https://cdn.example.com/audio.mp3" type="audio/mpeg" />
                  <content:encoded><![CDATA[
                    <p>Ouça o episódio completo e leia a <a href="https://cdn.example.com/notes/ep-transcript.srt">transcrição oficial</a>.</p>
                    <p>Download direto em <a href="https://cdn.example.com/audio.mp3">MP3</a>.</p>
                  ]]></content:encoded>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val episodes = RssParser().parse(xml, "https://cdn.example.com/feed.xml")
        assertEquals(1, episodes.size)
        assertEquals("https://cdn.example.com/notes/ep-transcript.srt", episodes.first().transcriptUrl)
    }

    @Test
    fun `creatorTranscriptFetcher prioritizes podcast transcript then show notes links and normalizes formats`() = runBlocking {
        val attemptedUrls = mutableListOf<String>()
        val notesHtml = """
            <p>Transcrição completa: <a href="https://cdn.example.com/shownotes.txt">Ver texto</a></p>
        """.trimIndent()

        val result = TranscriptHelper.fetchCreatorTranscript(
            episodeId = "ep_cf_2",
            transcriptUrl = "https://cdn.example.com/primary.vtt",
            description = notesHtml,
            fallbackLanguage = "pt",
            fetcher = { url ->
                attemptedUrls += url
                if (url.endsWith(".vtt")) null // simulate primary failure -> fallback to show notes link
                else TranscriptCueParser.parseToTranscript(
                    episodeId = "ep_cf_2",
                    rawText = "00:04 - (Maria): Abertura do episódio.\n00:25 - Ponto principal.",
                    sourceUrl = url,
                    source = TranscriptSource.AUTHOR_RSS,
                    status = AiLoadStatus.READY
                )
            }
        )

        assertEquals(
            listOf("https://cdn.example.com/primary.vtt", "https://cdn.example.com/shownotes.txt"),
            attemptedUrls
        )
        assertNotNull(result)
        assertEquals(TranscriptSource.AUTHOR_RSS, result!!.source)
        assertEquals(AiLoadStatus.READY, result.status)
        assertEquals(2, result.cues.size)
        assertEquals(4_000L, result.cues[0].startMs)
        assertEquals("Maria", result.cues[0].speaker)
    }

    @Test
    fun `cache contract rejects partial or no_key entries so unfinished transcripts do not block completion`() {
        val now = 1_700_000_000_000L
        val audioFp = EpisodeAiCacheContract.computeAudioFingerprint("https://cdn.example.com/ep.mp3")
        val feedHash = EpisodeAiCacheContract.computeFeedHash("https://f.xml", "", "", "Notas")
        val partialEntity = EpisodeAiCacheEntity(
            episodeId = "ep_partial",
            transcriptText = "[00:00] Parcial",
            updatedAtMs = now - 1_000L,
            audioUrlFingerprint = audioFp,
            feedHash = feedHash,
            transcriptSource = TranscriptSource.AI_STREAMING.name,
            status = AiLoadStatus.PARTIAL.name,
            expiresAtMs = now + 60_000L
        )
        assertFalse(EpisodeAiCacheContract.isCacheValid(partialEntity, audioFp, feedHash, now))
        assertFalse(EpisodeAiCacheContract.isCacheValid(partialEntity.copy(status = AiLoadStatus.NO_KEY.name), audioFp, feedHash, now))
    }

    @Test
    fun `dataSaverGuard blocks remote streaming when enabled or metered unless local audio file exists`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNet = cm.activeNetwork
        if (activeNet != null) {
            val caps = cm.getNetworkCapabilities(activeNet) ?: ShadowNetworkCapabilities.newInstance()
            val shadowCaps = Shadows.shadowOf(caps)
            shadowCaps.addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            shadowCaps.removeTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            Shadows.shadowOf(cm).setNetworkCapabilities(activeNet, caps)
        }
        val remoteEp = sampleEpisode(id = "ep_remote", localFilePath = null)
        assertTrue(DataSaverNetworkGuard.requiresRemoteAudioConfirmation(context, remoteEp, dataSaverEnabled = true))
        assertFalse(DataSaverNetworkGuard.requiresRemoteAudioConfirmation(context, remoteEp, dataSaverEnabled = false))

        if (activeNet != null) {
            val cellCaps = ShadowNetworkCapabilities.newInstance()
            val shadowCell = Shadows.shadowOf(cellCaps)
            shadowCell.addTransportType(NetworkCapabilities.TRANSPORT_CELLULAR)
            Shadows.shadowOf(cm).setNetworkCapabilities(activeNet, cellCaps)
            assertTrue(DataSaverNetworkGuard.requiresRemoteAudioConfirmation(context, remoteEp, dataSaverEnabled = false))
        }

        val tempAudio = File.createTempFile("lydra_test_audio", ".mp3", context.cacheDir).apply {
            writeBytes(ByteArray(16_384))
            deleteOnExit()
        }
        val localEp = sampleEpisode(id = "ep_local", localFilePath = tempAudio.absolutePath)
        assertFalse(DataSaverNetworkGuard.requiresRemoteAudioConfirmation(context, localEp, dataSaverEnabled = true))
    }

    @Test
    fun `spotifyTranscriptSheet shows partial streaming status, creator vs byok badge, seek, regenerate, and cancel in Light theme`() {
        var seekMs = -1L
        var regenerated = false
        var cancelled = false
        val partialTranscript = EpisodeTranscript(
            episodeId = "ep_stream_1",
            source = TranscriptSource.AI_STREAMING,
            status = AiLoadStatus.PARTIAL,
            language = "pt",
            hasExactTimestamps = true,
            segments = listOf(
                TranscriptCue(0, 0L, 12_000L, "Ana", "Primeiro minuto já disponível."),
                TranscriptCue(1, 12_000L, 28_000L, "Bruno", "Segundo trecho sincronizado.")
            )
        )

        currentAppTheme = AppTheme.LIGHT
        composeTestRule.setContent {
            MyApplicationTheme {
                SpotifyTranscriptContent(
                    episodeTitle = "Ciência em Foco",
                    creatorName = "Lydra Lab",
                    artworkUrl = null,
                    transcript = partialTranscript,
                    rawFallbackTranscript = null,
                    positionMs = 15_000L,
                    durationMs = 1_800_000L,
                    isPlaying = true,
                    isTranscribing = true,
                    transcriptStatus = AiLoadStatus.PARTIAL,
                    progress = TranscriptProgress(1, 6, 30L, 1800L),
                    onSeekToMs = { seekMs = it },
                    onTogglePlayPause = {},
                    onGenerateTranscript = {},
                    onRegenerateTranscript = { regenerated = true },
                    onCancelTranscript = { cancelled = true },
                    onDismiss = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("spotify_transcript_source_badge").assertIsDisplayed()
        composeTestRule.onNodeWithText("IA (sua chave) · Ao vivo · PT").assertIsDisplayed()
        composeTestRule.onNodeWithTag("spotify_transcript_progress_label").assertIsDisplayed()
        composeTestRule.onNodeWithText("A transcrever minutos seguintes...", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithTag("spotify_cue_1").performClick()
        assertEquals(12_000L, seekMs)
        composeTestRule.onNodeWithTag("spotify_transcript_cancel_btn").performClick()
        assertTrue(cancelled)
        assertFalse(regenerated)
    }

    @Test
    fun `syncedTranscriptCard displays creator badge, regenerate, dataSaver confirmation, and noKey guidance in Dark theme`() {
        var confirmedMetered = false
        var regenerated = false
        val creatorTranscript = EpisodeTranscript(
            episodeId = "ep_card_1",
            source = TranscriptSource.AUTHOR_RSS,
            status = AiLoadStatus.READY,
            language = "pt",
            hasExactTimestamps = true,
            segments = listOf(TranscriptCue(0, 0L, 10_000L, "Host", "Transcrição do criador pronta."))
        )

        currentAppTheme = AppTheme.DARK
        composeTestRule.setContent {
            MyApplicationTheme {
                SyncedTranscriptCard(
                    transcript = creatorTranscript,
                    rawFallbackTranscript = null,
                    positionMs = 0L,
                    hasAiKey = false,
                    hasRssTranscript = true,
                    transcriptError = null,
                    transcriptInsight = null,
                    isTranscribing = false,
                    isSummarizingTranscript = false,
                    transcriptStatus = AiLoadStatus.READY,
                    needsDataSaverConfirmation = true,
                    onSeekToMs = {},
                    onGenerateTranscript = {},
                    onRegenerateTranscript = { regenerated = true },
                    onConfirmMeteredTranscript = { confirmedMetered = true },
                    onDismissMeteredTranscript = {},
                    onSummarizeTranscript = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("episode_detail_transcript_badge").assertIsDisplayed()
        composeTestRule.onNodeWithText("Transcrição do criador · PT").assertIsDisplayed()
        composeTestRule.onNodeWithTag("transcript_datasaver_guard_banner").assertIsDisplayed()
        composeTestRule.onNodeWithTag("episode_detail_datasaver_confirm_btn").performClick()
        assertTrue(confirmedMetered)
        composeTestRule.onNodeWithTag("episode_detail_transcript_regenerate_btn").performClick()
        assertTrue(regenerated)
    }
}
