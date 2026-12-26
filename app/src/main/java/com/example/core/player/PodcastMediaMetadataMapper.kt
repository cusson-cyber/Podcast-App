package com.example.core.player

import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.data.database.PodcastEpisode
import java.io.ByteArrayOutputStream

internal object PodcastMediaMetadataMapper {
    fun bitmapToArtworkBytes(bitmap: Bitmap?): ByteArray? {
        if (bitmap == null || bitmap.isRecycled) return null
        return try {
            val stream = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, stream)
            stream.toByteArray()
        } catch (_: Exception) {
            null
        }
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    fun buildPlayableMediaItem(
        episode: PodcastEpisode,
        playableUri: String,
        podcastName: String?,
        artworkBitmap: Bitmap?,
        artworkBytes: ByteArray?,
        playbackSpeed: Float,
        currentPositionMs: Long,
        totalDurationMs: Long
    ): MediaItem {
        val resolvedPodcast = podcastName?.takeIf { it.isNotBlank() } ?: episode.creatorName
        val safeSubtitle = episode.creatorName
            .takeIf { it.isNotBlank() && !it.equals(resolvedPodcast, ignoreCase = true) }
            ?: episode.topic.takeIf { it.isNotBlank() }

        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(episode.title.ifBlank { "Episódio" })
            .setArtist(resolvedPodcast.ifBlank { episode.creatorName }.ifBlank { "Podcast" })
            .setAlbumTitle(resolvedPodcast.ifBlank { "Podcast" })
            .setDisplayTitle(episode.title.ifBlank { "Episódio" })

        if (!safeSubtitle.isNullOrBlank()) {
            metadataBuilder.setSubtitle(safeSubtitle)
        }
        if (episode.creatorAvatar.isNotBlank()) {
            runCatching { Uri.parse(episode.creatorAvatar.trim()) }.getOrNull()?.let { artUri ->
                metadataBuilder.setArtworkUri(artUri)
            }
        }
        val resolvedBytes = artworkBytes ?: bitmapToArtworkBytes(artworkBitmap)
        if (resolvedBytes != null && resolvedBytes.isNotEmpty()) {
            metadataBuilder.setArtworkData(resolvedBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        }

        val mediaUri = runCatching { Uri.parse(playableUri.trim()) }.getOrNull()
        val itemBuilder = MediaItem.Builder()
            .setMediaId(episode.id.ifBlank { "ep_${playableUri.hashCode()}" })
            .setMediaMetadata(metadataBuilder.build())
        if (mediaUri != null) {
            itemBuilder.setUri(mediaUri)
        } else {
            itemBuilder.setUri(playableUri.trim())
        }
        return itemBuilder.build()
    }
}
