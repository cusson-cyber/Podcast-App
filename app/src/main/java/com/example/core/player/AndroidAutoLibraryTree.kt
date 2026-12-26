package com.example.core.player

import android.net.Uri
import android.util.Base64
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode

object AndroidAutoLibraryTree {
    const val NODE_ROOT = "lydra_root"
    const val NODE_DOWNLOADS = "lydra_node_downloads"
    const val NODE_QUEUE = "lydra_node_queue"
    const val NODE_FOR_YOU = "lydra_node_for_you"
    const val NODE_SUBSCRIPTIONS = "lydra_node_subscriptions"
    const val CHANNEL_PREFIX = "lydra_channel:"
    const val EPISODE_PREFIX = "ep:"

    fun encodeChannelMediaId(feedUrl: String): String {
        val encoded = Base64.encodeToString(
            feedUrl.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return "$CHANNEL_PREFIX$encoded"
    }

    fun decodeChannelFeedUrl(mediaId: String): String? {
        if (!mediaId.startsWith(CHANNEL_PREFIX)) return null
        val payload = mediaId.removePrefix(CHANNEL_PREFIX)
        return runCatching {
            String(Base64.decode(payload, Base64.URL_SAFE), Charsets.UTF_8)
        }.getOrNull()
    }

    fun encodeEpisodeMediaId(episodeId: String): String {
        return if (episodeId.startsWith(EPISODE_PREFIX)) episodeId else "$EPISODE_PREFIX$episodeId"
    }

    fun decodeEpisodeId(mediaId: String): String {
        return mediaId.removePrefix(EPISODE_PREFIX)
    }

    fun buildRootItem(): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle("LydraCast")
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
            .build()
        return MediaItem.Builder()
            .setMediaId(NODE_ROOT)
            .setMediaMetadata(metadata)
            .build()
    }

    fun buildCategoryFolder(
        mediaId: String,
        title: String,
        subtitle: String
    ): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_PODCASTS)
            .build()
        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(metadata)
            .build()
    }

    fun buildTopLevelFolders(
        downloadsCount: Int,
        queueCount: Int,
        forYouCount: Int,
        subscriptionsCount: Int
    ): List<MediaItem> {
        return listOf(
            buildCategoryFolder(
                mediaId = NODE_DOWNLOADS,
                title = "Transferências",
                subtitle = if (downloadsCount > 0) "$downloadsCount disponíveis offline" else "Episódios guardados offline"
            ),
            buildCategoryFolder(
                mediaId = NODE_QUEUE,
                title = "Fila",
                subtitle = if (queueCount > 0) "$queueCount na fila de espera" else "Lista de reprodução seguinte"
            ),
            buildCategoryFolder(
                mediaId = NODE_FOR_YOU,
                title = "Para Você",
                subtitle = if (forYouCount > 0) "$forYouCount recomendações" else "Descoberta personalizada"
            ),
            buildCategoryFolder(
                mediaId = NODE_SUBSCRIPTIONS,
                title = "Subscrições",
                subtitle = if (subscriptionsCount > 0) "$subscriptionsCount podcasts seguidos" else "Os seus canais"
            )
        )
    }

    fun channelToFolderItem(channel: PodcastChannel): MediaItem {
        val artUrl = channel.displayImageUrl
        val metaBuilder = MediaMetadata.Builder()
            .setTitle(channel.title.ifBlank { "Podcast" })
            .setSubtitle(channel.category.ifBlank { "Podcast" })
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST)
        if (artUrl.startsWith("http", ignoreCase = true)) {
            metaBuilder.setArtworkUri(Uri.parse(artUrl))
        }
        return MediaItem.Builder()
            .setMediaId(encodeChannelMediaId(channel.feedUrl))
            .setMediaMetadata(metaBuilder.build())
            .build()
    }

    fun episodeToMediaItem(
        episode: PodcastEpisode,
        resolvedPlayableUri: String? = null
    ): MediaItem {
        val metaBuilder = MediaMetadata.Builder()
            .setTitle(episode.title.ifBlank { "Episódio" })
            .setArtist(episode.creatorName.ifBlank { "LydraCast" })
            .setAlbumTitle(episode.topic.ifBlank { "Podcast" })
            .setSubtitle("${episode.creatorName} · ${episode.fullDuration}".trim(' ', '·'))
            .setDescription(episode.description)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)

        if (episode.creatorAvatar.startsWith("http", ignoreCase = true)) {
            metaBuilder.setArtworkUri(Uri.parse(episode.creatorAvatar))
        }

        val builder = MediaItem.Builder()
            .setMediaId(encodeEpisodeMediaId(episode.id))
            .setMediaMetadata(metaBuilder.build())

        val targetUri = resolvedPlayableUri?.takeIf { it.isNotBlank() }
            ?: episode.audioUrl.takeIf { it.isNotBlank() }
        if (!targetUri.isNullOrBlank()) {
            builder.setUri(targetUri)
        }
        return builder.build()
    }

    fun resolveForYouCandidates(
        allEpisodes: List<PodcastEpisode>,
        historyIds: List<String>,
        dislikedShowIds: Set<String>,
        completedIds: Set<String>,
        preferredTopics: List<String>
    ): List<PodcastEpisode> {
        val preferredLower = preferredTopics.map { it.lowercase().trim() }.filter { it.isNotBlank() }
        val filtered = allEpisodes.filter { ep ->
            ep.audioUrl.isNotBlank() &&
                ep.creatorName !in dislikedShowIds &&
                ep.feedUrl !in dislikedShowIds
        }

        return filtered.sortedWith(
            compareByDescending<PodcastEpisode> { ep ->
                var score = 0L
                val isInProgress = !ep.isListened && ep.id !in completedIds && ep.playbackPositionMs > 15_000L
                if (isInProgress) score += 10_000L
                if (ep.id !in completedIds && !ep.isListened) score += 2_000L
                if (preferredLower.any { pref -> ep.topic.contains(pref, ignoreCase = true) }) score += 1_500L
                if (ep.id in historyIds) score += 400L
                score
            }.thenByDescending { it.pubDateMs }
        ).distinctBy { it.id }
    }

    fun filterSearchMatches(episodes: List<PodcastEpisode>, query: String): List<PodcastEpisode> {
        val q = query.trim()
        if (q.isBlank()) return episodes.take(25)
        return episodes.filter { ep ->
            ep.title.contains(q, ignoreCase = true) ||
                ep.creatorName.contains(q, ignoreCase = true) ||
                ep.topic.contains(q, ignoreCase = true) ||
                ep.description.contains(q, ignoreCase = true)
        }
    }

    fun <T> paginate(items: List<T>, page: Int, pageSize: Int): List<T> {
        if (items.isEmpty()) return emptyList()
        if (page < 0 || pageSize <= 0) return items
        val fromIndex = page * pageSize
        if (fromIndex >= items.size) return emptyList()
        val toIndex = (fromIndex + pageSize).coerceAtMost(items.size)
        return items.subList(fromIndex, toIndex)
    }
}
