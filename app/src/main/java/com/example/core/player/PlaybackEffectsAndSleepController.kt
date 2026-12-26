package com.example.core.player

import android.content.Context
import android.media.audiofx.LoudnessEnhancer
import android.util.Log
import androidx.media3.common.C
import androidx.media3.common.Metadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.extractor.metadata.id3.ChapterFrame
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.extractor.metadata.id3.UrlLinkFrame
import com.example.data.database.EpisodeChapter
import com.example.data.rss.UrlSanitizer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

object PlaybackEffectsAndSleepController {

    enum class SleepTimerMode {
        OFF,
        COUNTDOWN,
        END_OF_EPISODE,
        END_OF_CHAPTER
    }

    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var isLoudnessEnhancerSupported: Boolean? = null
    private var sleepTimerJob: Job? = null

    fun releaseEnhancer() {
        try {
            loudnessEnhancer?.release()
        } catch (_: Exception) {
        }
        loudnessEnhancer = null
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    fun setVolumeBoostEnabled(
        scope: CoroutineScope,
        playerProvider: () -> ExoPlayer?,
        enabled: Boolean,
        gainmB: Int,
        volumeBoostGains: MutableStateFlow<Int>,
        tag: String
    ) {
        scope.launch {
            volumeBoostGains.value = if (enabled) gainmB else 0

            if (isLoudnessEnhancerSupported == false && enabled) {
                return@launch
            }

            try {
                val player = playerProvider() ?: return@launch

                if (enabled) {
                    if (loudnessEnhancer == null) {
                        val audioSessionId = player.audioSessionId
                        if (audioSessionId != C.AUDIO_SESSION_ID_UNSET && audioSessionId != 0) {
                            try {
                                loudnessEnhancer = LoudnessEnhancer(audioSessionId)
                                isLoudnessEnhancerSupported = true
                            } catch (e: Exception) {
                                Log.e(tag, "Failed to create LoudnessEnhancer (Hardware/System Error 6?): ${e.message}")
                                isLoudnessEnhancerSupported = false
                                return@launch
                            }
                        } else {
                            return@launch
                        }
                    }

                    loudnessEnhancer?.let {
                        try {
                            if (!it.enabled) it.enabled = true
                            it.setTargetGain(gainmB)
                        } catch (e: Exception) {
                            Log.e(tag, "Failed to apply gains to LoudnessEnhancer", e)
                        }
                    }
                } else {
                    try {
                        loudnessEnhancer?.enabled = false
                        loudnessEnhancer?.release()
                    } catch (_: Exception) {
                    }
                    loudnessEnhancer = null
                }
            } catch (e: Exception) {
                Log.e(tag, "General failure in volume boost logic", e)
                try {
                    loudnessEnhancer?.release()
                } catch (_: Exception) {
                }
                loudnessEnhancer = null
            }
        }
    }

    internal fun computeFadeVolume(remainingMs: Long, fadeWindowMs: Long = 8000L): Float {
        if (remainingMs <= 0L) return 0.05f
        if (remainingMs >= fadeWindowMs) return 1f
        return (remainingMs.toFloat() / fadeWindowMs.toFloat()).coerceIn(0.05f, 1f)
    }

    private fun restorePlayerVolume(playerProvider: () -> ExoPlayer?) {
        runCatching { playerProvider()?.volume = 1f }
    }

    fun startSleepTimer(
        scope: CoroutineScope,
        context: Context,
        minutes: Int,
        sleepTimerTimeLeft: MutableStateFlow<Int?>,
        sleepTimerMode: MutableStateFlow<SleepTimerMode>,
        playerProvider: () -> ExoPlayer?,
        onExpired: (Context) -> Unit
    ) {
        sleepTimerJob?.cancel()
        restorePlayerVolume(playerProvider)
        sleepTimerMode.value = SleepTimerMode.COUNTDOWN
        sleepTimerTimeLeft.value = minutes * 60
        sleepTimerJob = scope.launch {
            while (isActive) {
                val left = sleepTimerTimeLeft.value ?: break
                if (left <= 0) break
                delay(1000)
                val afterDelay = sleepTimerTimeLeft.value ?: break
                val next = (afterDelay - 1).coerceAtLeast(0)
                sleepTimerTimeLeft.value = next
                if (next in 1..8) {
                    runCatching { playerProvider()?.volume = computeFadeVolume(next * 1000L) }
                }
                if (next == 0) {
                    onExpired(context)
                    break
                }
            }
            sleepTimerTimeLeft.value = null
            sleepTimerMode.value = SleepTimerMode.OFF
            restorePlayerVolume(playerProvider)
        }
    }

    fun startEndOfEpisodeSleepTimer(
        scope: CoroutineScope,
        context: Context,
        targetEpisodeId: String?,
        activeEpisodeIdProvider: () -> String?,
        isCompletedProvider: () -> Boolean,
        currentPosProvider: () -> Long,
        durationProvider: () -> Long,
        sleepTimerTimeLeft: MutableStateFlow<Int?>,
        sleepTimerMode: MutableStateFlow<SleepTimerMode>,
        playerProvider: () -> ExoPlayer?,
        onExpired: (Context) -> Unit
    ) {
        sleepTimerJob?.cancel()
        restorePlayerVolume(playerProvider)
        sleepTimerMode.value = SleepTimerMode.END_OF_EPISODE
        sleepTimerTimeLeft.value = null
        sleepTimerJob = scope.launch {
            while (isActive && sleepTimerMode.value == SleepTimerMode.END_OF_EPISODE) {
                val curEpId = activeEpisodeIdProvider()
                val episodeChanged = !targetEpisodeId.isNullOrBlank() && curEpId != null && curEpId != targetEpisodeId
                if (episodeChanged || isCompletedProvider()) {
                    onExpired(context)
                    break
                }
                val dur = durationProvider()
                val pos = currentPosProvider()
                if (dur > 0L) {
                    val remaining = dur - pos
                    sleepTimerTimeLeft.value = (remaining / 1000L).toInt().coerceAtLeast(0)
                    if (remaining <= 6000L) {
                        runCatching { playerProvider()?.volume = computeFadeVolume(remaining, 6000L) }
                    }
                    if (remaining <= 900L) {
                        onExpired(context)
                        break
                    }
                }
                delay(500)
            }
            sleepTimerTimeLeft.value = null
            sleepTimerMode.value = SleepTimerMode.OFF
            restorePlayerVolume(playerProvider)
        }
    }

    fun startEndOfChapterSleepTimer(
        scope: CoroutineScope,
        context: Context,
        chapterEndMs: Long,
        targetEpisodeId: String?,
        activeEpisodeIdProvider: () -> String?,
        currentPosProvider: () -> Long,
        sleepTimerTimeLeft: MutableStateFlow<Int?>,
        sleepTimerMode: MutableStateFlow<SleepTimerMode>,
        playerProvider: () -> ExoPlayer?,
        onExpired: (Context) -> Unit
    ) {
        sleepTimerJob?.cancel()
        restorePlayerVolume(playerProvider)
        sleepTimerMode.value = SleepTimerMode.END_OF_CHAPTER
        sleepTimerTimeLeft.value = null
        sleepTimerJob = scope.launch {
            while (isActive && sleepTimerMode.value == SleepTimerMode.END_OF_CHAPTER) {
                val curEpId = activeEpisodeIdProvider()
                if (!targetEpisodeId.isNullOrBlank() && curEpId != null && curEpId != targetEpisodeId) {
                    onExpired(context)
                    break
                }
                val remaining = chapterEndMs - currentPosProvider()
                sleepTimerTimeLeft.value = (remaining / 1000L).toInt().coerceAtLeast(0)
                if (remaining <= 5000L) {
                    runCatching { playerProvider()?.volume = computeFadeVolume(remaining, 5000L) }
                }
                if (remaining <= 450L) {
                    onExpired(context)
                    break
                }
                delay(400)
            }
            sleepTimerTimeLeft.value = null
            sleepTimerMode.value = SleepTimerMode.OFF
            restorePlayerVolume(playerProvider)
        }
    }

    fun cancelSleepTimer(
        sleepTimerTimeLeft: MutableStateFlow<Int?>,
        sleepTimerMode: MutableStateFlow<SleepTimerMode>,
        playerProvider: (() -> ExoPlayer?)? = null
    ) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerTimeLeft.value = null
        sleepTimerMode.value = SleepTimerMode.OFF
        playerProvider?.let(::restorePlayerVolume)
    }

    fun cycleSleepTimer(
        scope: CoroutineScope,
        context: Context,
        sleepTimerTimeLeft: MutableStateFlow<Int?>,
        sleepTimerMode: MutableStateFlow<SleepTimerMode>,
        playerProvider: () -> ExoPlayer?,
        onExpired: (Context) -> Unit
    ) {
        val current = sleepTimerTimeLeft.value
        when {
            current == null && sleepTimerMode.value == SleepTimerMode.OFF ->
                startSleepTimer(scope, context, 15, sleepTimerTimeLeft, sleepTimerMode, playerProvider, onExpired)
            current != null && current <= 900 ->
                startSleepTimer(scope, context, 30, sleepTimerTimeLeft, sleepTimerMode, playerProvider, onExpired)
            else -> cancelSleepTimer(sleepTimerTimeLeft, sleepTimerMode, playerProvider)
        }
        PodcastPlaybackService.updateNotification(context)
        PlaybackArtworkAndWidgets.updateAllWidgets(context)
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    fun extractId3Chapters(metadata: Metadata): List<EpisodeChapter> {
        val discovered = mutableListOf<EpisodeChapter>()
        for (i in 0 until metadata.length()) {
            val entry = metadata.get(i)
            if (entry is ChapterFrame) {
                var title = ""
                var linkUrl = ""
                for (j in 0 until entry.subFrameCount) {
                    when (val sub = entry.getSubFrame(j)) {
                        is TextInformationFrame -> {
                            if (sub.id.equals("TIT2", ignoreCase = true) || title.isBlank()) {
                                title = sub.values.firstOrNull()?.trim().orEmpty()
                            }
                        }
                        is UrlLinkFrame -> {
                            if (linkUrl.isBlank()) {
                                linkUrl = UrlSanitizer.sanitizeUrl(sub.url)
                            }
                        }
                    }
                }
                discovered.add(
                    EpisodeChapter(
                        title = title.ifBlank { "Capítulo ${discovered.size + 1}" },
                        startTimeMs = entry.startTimeMs.toLong().coerceAtLeast(0L),
                        endTimeMs = entry.endTimeMs.toLong().coerceAtLeast(0L),
                        url = linkUrl
                    )
                )
            }
        }
        return discovered
    }
}
