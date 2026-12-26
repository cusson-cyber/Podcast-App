package com.example.data.repository

import android.content.Context
import com.example.data.api.AppleDirectorySearchDataSource
import com.example.data.api.AppleSearchOutcome
import com.example.data.database.AppDatabase
import com.example.data.database.Bookmark
import com.example.data.database.EpisodeAiCacheEntity
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.database.RadioStationEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class UnifiedSearchScope(val label: String) {
    ALL("Tudo"),
    TRANSCRIPTS("Transcrições"),
    EPISODES("Episódios"),
    CHANNELS("Canais"),
    BOOKMARKS("Marcadores"),
    RADIOS("Rádios")
}

data class TranscriptSearchHit(
    val episodeId: String,
    val episodeTitle: String,
    val channelTitle: String,
    val artworkUrl: String,
    val snippet: String,
    val jumpTimestampMs: Long,
    val episode: PodcastEpisode?
)

data class UnifiedSearchResults(
    val channels: List<PodcastChannel> = emptyList(),
    val episodes: List<PodcastEpisode> = emptyList(),
    val transcriptHits: List<TranscriptSearchHit> = emptyList(),
    val bookmarkHits: List<Bookmark> = emptyList(),
    val radios: List<RadioStationEntity> = emptyList(),
    val appleChannels: List<PodcastChannel> = emptyList(),
    val isAppleLoading: Boolean = false
) {
    val totalLocalCount: Int
        get() = channels.size + episodes.size + transcriptHits.size + bookmarkHits.size + radios.size
}

object UnifiedSearchEngine {

    private val timestampPattern = Regex("\\[?(\\d{1,2}:\\d{2}(?::\\d{2})?)\\]?")
    private val appleDirectory by lazy { AppleDirectorySearchDataSource() }

    suspend fun searchLocal(
        context: Context,
        query: String,
        channels: List<PodcastChannel>,
        episodes: List<PodcastEpisode>,
        bookmarks: List<Bookmark>,
        radios: List<RadioStationEntity>
    ): UnifiedSearchResults = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return@withContext UnifiedSearchResults()

        val matchedChannels = channels
            .filter {
                it.title.contains(trimmed, ignoreCase = true) ||
                    it.category.contains(trimmed, ignoreCase = true) ||
                    it.description.contains(trimmed, ignoreCase = true)
            }
            .distinctBy { it.feedUrl }
            .take(15)

        val matchedEpisodes = episodes
            .filter {
                it.title.contains(trimmed, ignoreCase = true) ||
                    it.creatorName.contains(trimmed, ignoreCase = true) ||
                    it.topic.contains(trimmed, ignoreCase = true) ||
                    it.description.contains(trimmed, ignoreCase = true)
            }
            .distinctBy { it.id }
            .take(20)

        val matchedBookmarks = bookmarks
            .filter {
                it.note.contains(trimmed, ignoreCase = true) ||
                    it.title.contains(trimmed, ignoreCase = true) ||
                    it.episodeTitle.contains(trimmed, ignoreCase = true) ||
                    it.creatorName.contains(trimmed, ignoreCase = true)
            }
            .take(15)

        val matchedRadios = radios
            .filter {
                it.name.contains(trimmed, ignoreCase = true) ||
                    it.category.contains(trimmed, ignoreCase = true) ||
                    it.region.contains(trimmed, ignoreCase = true)
            }
            .distinctBy { it.id }
            .take(12)

        val episodeById = episodes.associateBy { it.id }
        val dao = AppDatabase.getDatabase(context.applicationContext).episodeAiCacheDao()
        val cachedTranscripts = runCatching { dao.getAllWithTranscriptsSync() }.getOrDefault(emptyList())
        val matchedTranscripts = cachedTranscripts
            .mapNotNull { cache ->
                val ep = episodeById[cache.episodeId] ?: AppDatabase.getDatabase(context.applicationContext)
                    .episodeDao()
                    .getEpisodeById(cache.episodeId)
                extractTranscriptHit(cache, trimmed, ep)
            }
            .take(20)

        UnifiedSearchResults(
            channels = matchedChannels,
            episodes = matchedEpisodes,
            transcriptHits = matchedTranscripts,
            bookmarkHits = matchedBookmarks,
            radios = matchedRadios
        )
    }

    suspend fun searchAppleCatalog(query: String): List<PodcastChannel> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.length < AppleDirectorySearchDataSource.MIN_QUERY_LENGTH) return@withContext emptyList()
        when (val outcome = appleDirectory.search(trimmed)) {
            is AppleSearchOutcome.Success -> outcome.results.take(12).map { it.toPodcastChannel() }
            is AppleSearchOutcome.Error -> emptyList()
        }
    }

    internal fun extractTranscriptHit(
        cache: EpisodeAiCacheEntity,
        query: String,
        episode: PodcastEpisode?
    ): TranscriptSearchHit? {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return null

        val source = buildString {
            if (cache.transcriptText.isNotBlank()) append(cache.transcriptText)
            if (cache.transcriptInsight.isNotBlank()) {
                if (isNotEmpty()) append("\n")
                append(cache.transcriptInsight)
            }
        }
        if (source.isBlank()) return null

        val matchIndex = source.indexOf(cleanQuery, ignoreCase = true)
        if (matchIndex < 0) return null

        val beforeMatch = source.substring(0, matchIndex)
        val nearestTimestamp = timestampPattern.findAll(beforeMatch)
            .lastOrNull()
            ?.groupValues
            ?.getOrNull(1)
        val jumpMs = nearestTimestamp?.let { parseTimestampToMs(it) } ?: 0L

        val start = (matchIndex - 42).coerceAtLeast(0)
        val end = (matchIndex + cleanQuery.length + 72).coerceAtMost(source.length)
        val rawSlice = source.substring(start, end)
            .replace('\n', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
        val snippet = buildString {
            if (start > 0) append("…")
            append(rawSlice)
            if (end < source.length) append("…")
        }

        return TranscriptSearchHit(
            episodeId = cache.episodeId,
            episodeTitle = episode?.title?.ifBlank { "Episódio guardado" } ?: "Episódio (${cache.episodeId.take(12)})",
            channelTitle = episode?.creatorName?.ifBlank { "Transcrição IA" } ?: "Transcrição em cache",
            artworkUrl = episode?.creatorAvatar.orEmpty(),
            snippet = snippet,
            jumpTimestampMs = jumpMs,
            episode = episode
        )
    }

    internal fun parseTimestampToMs(token: String): Long {
        val parts = token.trim().trim('[', ']').split(':').mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }
    }

    fun formatTimestampMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0L) "%d:%02d:%02d".format(hours, mins, secs) else "%02d:%02d".format(mins, secs)
    }
}
