package com.example.data.database

import java.util.Locale
import java.util.UUID

object BookmarkHelper {

    fun stableKey(bookmark: Bookmark): String {
        val explicitId = bookmark.id.trim()
        if (explicitId.isNotBlank()) return explicitId
        return "${bookmark.episodeId.trim()}_${bookmark.timestampMs.coerceAtLeast(0L)}"
    }

    fun effectiveNote(bookmark: Bookmark): String {
        return bookmark.note.trim().ifBlank { bookmark.title.trim() }
    }

    fun formatTimestamp(ms: Long): String {
        val safeSeconds = (ms.coerceAtLeast(0L)) / 1000L
        val hours = safeSeconds / 3600L
        val minutes = (safeSeconds % 3600L) / 60L
        val seconds = safeSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun createBookmark(
        episode: PodcastEpisode,
        timestampMs: Long,
        note: String,
        createdAtMs: Long = System.currentTimeMillis()
    ): Bookmark {
        val safeTimestamp = timestampMs.coerceAtLeast(0L)
        val trimmedNote = note.trim()
        val fallbackTitle = trimmedNote.ifBlank { "Momento ${formatTimestamp(safeTimestamp)}" }
        return Bookmark(
            episodeId = episode.id,
            timestampMs = safeTimestamp,
            title = fallbackTitle,
            id = UUID.randomUUID().toString(),
            episodeTitle = episode.title,
            creatorName = episode.creatorName,
            creatorAvatar = episode.creatorAvatar,
            note = trimmedNote,
            createdAtMs = createdAtMs
        )
    }

    fun upsertBookmark(current: List<Bookmark>, incoming: Bookmark): List<Bookmark> {
        val incomingKey = stableKey(incoming)
        val normalized = if (incoming.id.isBlank()) {
            incoming.copy(id = UUID.randomUUID().toString())
        } else {
            incoming
        }
        val filtered = current.filterNot { stableKey(it) == incomingKey || (it.episodeId == normalized.episodeId && it.timestampMs == normalized.timestampMs && normalized.id.isBlank()) }
        return (listOf(normalized) + filtered)
            .sortedWith(compareByDescending<Bookmark> { it.createdAtMs }.thenBy { it.timestampMs })
    }

    fun updateNote(current: List<Bookmark>, target: Bookmark, newNote: String): List<Bookmark> {
        val targetKey = stableKey(target)
        val trimmed = newNote.trim()
        return current.map { item ->
            if (stableKey(item) == targetKey) {
                item.copy(
                    note = trimmed,
                    title = trimmed.ifBlank { "Momento ${formatTimestamp(item.timestampMs)}" }
                )
            } else {
                item
            }
        }
    }

    fun removeBookmark(current: List<Bookmark>, target: Bookmark): List<Bookmark> {
        val targetKey = stableKey(target)
        return current.filterNot { stableKey(it) == targetKey }
    }

    fun mergeBookmarks(local: List<Bookmark>, remote: List<Bookmark>): List<Bookmark> {
        val merged = linkedMapOf<String, Bookmark>()
        (local + remote).forEach { item ->
            if (item.episodeId.isBlank()) return@forEach
            val key = stableKey(item)
            val existing = merged[key]
            if (existing == null) {
                merged[key] = item
            } else {
                val existingNote = effectiveNote(existing)
                val incomingNote = effectiveNote(item)
                merged[key] = existing.copy(
                    id = existing.id.ifBlank { item.id },
                    episodeTitle = existing.episodeTitle.ifBlank { item.episodeTitle },
                    creatorName = existing.creatorName.ifBlank { item.creatorName },
                    creatorAvatar = existing.creatorAvatar.ifBlank { item.creatorAvatar },
                    note = if (incomingNote.length > existingNote.length || item.createdAtMs > existing.createdAtMs) item.note.ifBlank { existing.note } else existing.note,
                    title = if (incomingNote.length > existingNote.length || item.createdAtMs > existing.createdAtMs) item.title.ifBlank { existing.title } else existing.title,
                    createdAtMs = maxOf(existing.createdAtMs, item.createdAtMs)
                )
            }
        }
        return merged.values.sortedWith(
            compareByDescending<Bookmark> { it.createdAtMs }.thenBy { it.timestampMs }
        )
    }

    fun buildBookmarkShareText(bookmark: Bookmark, fallbackEpisode: PodcastEpisode? = null): String {
        val episodeTitle = bookmark.episodeTitle.ifBlank { fallbackEpisode?.title.orEmpty() }.ifBlank { "Episódio no LydraCast" }
        val creatorName = bookmark.creatorName.ifBlank { fallbackEpisode?.creatorName.orEmpty() }.ifBlank { "LydraCast" }
        val timeLabel = formatTimestamp(bookmark.timestampMs)
        val noteText = effectiveNote(bookmark)
        val startSeconds = (bookmark.timestampMs / 1000L).coerceAtLeast(0L)
        val deepLink = if (bookmark.episodeId.isNotBlank()) {
            "https://lydracast.app/episode/${bookmark.episodeId}?t=$startSeconds"
        } else {
            ""
        }

        return buildString {
            appendLine("🔖 Marcador no LydraCast ($timeLabel)")
            appendLine("🎙️ $creatorName — $episodeTitle")
            if (noteText.isNotBlank()) {
                appendLine()
                appendLine("💬 \"$noteText\"")
            }
            if (deepLink.isNotBlank()) {
                appendLine()
                append("🔗 Ouvir a partir de $timeLabel: $deepLink")
            }
        }.trim()
    }
}
