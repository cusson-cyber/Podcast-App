package com.example.core.player

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.example.data.database.PodcastEpisode
import com.example.data.rss.UrlSanitizer
import com.google.firebase.firestore.IgnoreExtraProperties
import kotlinx.serialization.Serializable

@Keep
@IgnoreExtraProperties
@Serializable
data class ActiveEpisodeSnapshotDto(
    val id: String = "",
    val title: String = "",
    val creatorName: String = "",
    val creatorAvatar: String = "",
    val audioUrl: String = "",
    val feedUrl: String = "",
    val topic: String = "Podcast",
    val fullDurationMs: Long = 0L,
    val description: String = "",
    val chaptersUrl: String = ""
) {
    fun toPodcastEpisode(positionMs: Long = 0L): PodcastEpisode = PodcastEpisode(
        id = id,
        title = title.ifBlank { "Episódio" },
        description = description,
        creatorName = creatorName.ifBlank { "Podcast" },
        creatorAvatar = UrlSanitizer.sanitizeUrl(creatorAvatar),
        topic = topic.ifBlank { "Podcast" },
        audioUrl = UrlSanitizer.sanitizeUrl(audioUrl),
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = PlaybackHandoffPlanner.formatPlaybackTime(fullDurationMs.coerceAtLeast(positionMs)),
        fullDurationMs = fullDurationMs,
        cutDuration = PlaybackHandoffPlanner.formatPlaybackTime(fullDurationMs.coerceAtLeast(positionMs)),
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        summaryText = null,
        feedUrl = UrlSanitizer.sanitizeUrl(feedUrl),
        chaptersUrl = UrlSanitizer.sanitizeUrl(chaptersUrl),
        playbackPositionMs = positionMs.coerceAtLeast(0L)
    )

    companion object {
        fun fromEpisode(episode: PodcastEpisode): ActiveEpisodeSnapshotDto = ActiveEpisodeSnapshotDto(
            id = episode.id.take(500),
            title = episode.title.take(300),
            creatorName = episode.creatorName.take(180),
            creatorAvatar = UrlSanitizer.sanitizeUrl(episode.creatorAvatar).take(600),
            audioUrl = UrlSanitizer.sanitizeUrl(episode.audioUrl).take(800),
            feedUrl = UrlSanitizer.sanitizeUrl(episode.feedUrl).take(600),
            topic = episode.topic.take(100),
            fullDurationMs = episode.fullDurationMs.coerceAtLeast(0L),
            description = episode.description.take(600),
            chaptersUrl = UrlSanitizer.sanitizeUrl(episode.chaptersUrl).take(600)
        )
    }
}

@Immutable
data class PlaybackHandoffCandidate(
    val episodeId: String,
    val episodeTitle: String,
    val authorName: String,
    val artworkUrl: String,
    val positionMs: Long,
    val fullDurationMs: Long,
    val sourceDeviceId: String,
    val sourceDeviceName: String,
    val updatedAtMs: Long,
    val episodeSnapshot: PodcastEpisode?
) {
    val signature: String
        get() = "$episodeId:$sourceDeviceId:$updatedAtMs"
}

object PlaybackHandoffPlanner {

    fun formatPlaybackTime(positionMs: Long): String {
        val totalSeconds = (positionMs.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    fun buildBannerMessage(
        episodeTitle: String,
        positionMs: Long
    ): String {
        val cleanTitle = episodeTitle.trim().ifBlank { "Episódio" }
        val formattedTime = formatPlaybackTime(positionMs)
        return "Continuar $cleanTitle aos $formattedTime ouvido no outro dispositivo"
    }

    fun evaluateCandidate(
        remoteEpisodeId: String?,
        remotePositionMs: Long?,
        remoteDeviceId: String?,
        remoteDeviceName: String?,
        remotePlaybackUpdatedAtMs: Long?,
        remoteBackupUpdatedAtMs: Long,
        remoteEpisodeSnapshot: PodcastEpisode?,
        resolvedEpisode: PodcastEpisode?,
        completedEpisodeIds: Set<String>,
        localDeviceId: String,
        localLastPlaybackEpisodeId: String?,
        localLastPlaybackPositionMs: Long?,
        localLastPlaybackUpdatedAtMs: Long?,
        currentlyPlayingEpisodeId: String?,
        isCurrentlyPlayingLocally: Boolean,
        dismissedSignature: String?
    ): PlaybackHandoffCandidate? {
        if (remoteEpisodeId.isNullOrBlank()) return null
        if (remotePositionMs == null || remotePositionMs <= 0L) return null
        if (remoteDeviceId.isNullOrBlank() || remoteDeviceId == localDeviceId) return null
        if (remoteEpisodeId in completedEpisodeIds) return null

        // Never interrupt if user is already playing the exact same episode locally
        if (isCurrentlyPlayingLocally && currentlyPlayingEpisodeId == remoteEpisodeId) {
            return null
        }

        val effectiveEpisode = resolvedEpisode ?: remoteEpisodeSnapshot ?: return null
        if (effectiveEpisode.audioUrl.isBlank() && effectiveEpisode.title.isBlank()) return null

        val durationMs = maxOf(effectiveEpisode.fullDurationMs, 0L)
        if (durationMs > 0L && remotePositionMs >= durationMs - 10_000L) {
            return null
        }

        val effectiveRemoteUpdatedAt = (remotePlaybackUpdatedAtMs ?: 0L)
            .takeIf { it > 0L } ?: remoteBackupUpdatedAtMs

        val localUpdatedAt = localLastPlaybackUpdatedAtMs ?: 0L
        if (localUpdatedAt > 0L && effectiveRemoteUpdatedAt > 0L) {
            if (localUpdatedAt > effectiveRemoteUpdatedAt) {
                return null
            }
            if (localUpdatedAt == effectiveRemoteUpdatedAt &&
                localLastPlaybackEpisodeId == remoteEpisodeId &&
                (localLastPlaybackPositionMs ?: 0L) >= remotePositionMs
            ) {
                return null
            }
        }

        val candidate = PlaybackHandoffCandidate(
            episodeId = remoteEpisodeId,
            episodeTitle = effectiveEpisode.title.ifBlank { "Episódio" },
            authorName = effectiveEpisode.creatorName.ifBlank { "Podcast" },
            artworkUrl = effectiveEpisode.creatorAvatar,
            positionMs = remotePositionMs,
            fullDurationMs = durationMs,
            sourceDeviceId = remoteDeviceId,
            sourceDeviceName = remoteDeviceName?.trim()?.takeIf { it.isNotBlank() } ?: "outro dispositivo",
            updatedAtMs = effectiveRemoteUpdatedAt,
            episodeSnapshot = effectiveEpisode
        )

        if (!dismissedSignature.isNullOrBlank() && dismissedSignature == candidate.signature) {
            return null
        }

        return candidate
    }
}
