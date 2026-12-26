package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.data.database.PodcastEpisode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class PlaybackState {
    object Unplayed : PlaybackState()
    data class InProgress(
        val progressPercent: Int,
        val minutesRemaining: Int
    ) : PlaybackState()
    object Completed : PlaybackState()
}

fun parseDurationToMinutes(duration: String): Float {
    return try {
        val parts = duration.split(":").map { it.trim().toFloatOrNull() ?: 0f }
        when (parts.size) {
            3 -> parts[0] * 60f + parts[1] + parts[2] / 60f
            2 -> parts[0] + parts[1] / 60f
            else -> 30f
        }
    } catch (_: Exception) {
        30f
    }
}

fun resolvePlaybackState(
    episode: PodcastEpisode,
    completedEpisodeIds: Set<String> = emptySet()
): PlaybackState {
    val effectiveDurationMs = when {
        episode.fullDurationMs > 0L -> episode.fullDurationMs
        episode.fullDuration.contains(":") -> {
            (parseDurationToMinutes(episode.fullDuration) * 60_000f).toLong().coerceAtLeast(0L)
        }
        else -> 0L
    }
    val rawProgress = if (effectiveDurationMs > 0L) {
        (episode.playbackPositionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    return when {
        episode.isListened || episode.id in completedEpisodeIds || rawProgress >= 0.98f -> {
            PlaybackState.Completed
        }
        rawProgress > 0f -> {
            val percent = (rawProgress * 100f).toInt().coerceIn(1, 99)
            val remainingMinutes = ((1f - rawProgress) * parseDurationToMinutes(episode.fullDuration))
                .toInt()
                .coerceAtLeast(1)
            PlaybackState.InProgress(
                progressPercent = percent,
                minutesRemaining = remainingMinutes
            )
        }
        else -> PlaybackState.Unplayed
    }
}

fun formatShortDate(pubDateMs: Long): String {
    return if (pubDateMs <= 0L) "" else {
        try {
            SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(pubDateMs))
        } catch (_: Exception) {
            ""
        }
    }
}

fun launchYoutubeForEpisode(context: Context, episode: PodcastEpisode) {
    val ytIntent = if (episode.youtubeUrl.isNotBlank()) {
        Intent(Intent.ACTION_VIEW, Uri.parse(episode.youtubeUrl))
    } else {
        val query = Uri.encode("${episode.title} ${episode.creatorName}")
        Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=$query")
        )
    }.apply {
        `package` = "com.google.android.youtube"
        if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(ytIntent)
    } catch (_: Exception) {
        ytIntent.`package` = null
        try {
            context.startActivity(ytIntent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Nenhuma aplicação disponível para abrir o YouTube",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
