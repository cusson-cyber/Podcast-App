package com.example.data.repository

import android.content.Context
import com.example.data.database.AppDatabase
import com.example.data.database.PodcastPlaybackProfileEntity
import com.example.data.rss.UrlSanitizer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

class PodcastPlaybackProfileRepository(private val context: Context) {

    private val dao by lazy { AppDatabase.getDatabase(context.applicationContext).podcastPlaybackProfileDao() }

    private fun normalizeKey(feedUrl: String): String {
        val trimmed = feedUrl.trim()
        if (trimmed.isBlank()) return ""
        return UrlSanitizer.normalizeFeedUrlKey(trimmed).ifBlank { trimmed }
    }

    suspend fun getProfile(feedUrl: String): PodcastPlaybackProfileEntity? {
        val key = normalizeKey(feedUrl)
        if (key.isBlank()) return null
        return dao.getByFeedUrl(key) ?: dao.getByFeedUrl(feedUrl.trim())
    }

    fun observeAllProfiles(): Flow<List<PodcastPlaybackProfileEntity>> = dao.observeAll()

    suspend fun observeProfileForFeed(feedUrl: String): Flow<PodcastPlaybackProfileEntity?> {
        val key = normalizeKey(feedUrl)
        if (key.isBlank()) return flowOf(null)
        return kotlinx.coroutines.flow.flow {
            dao.observeAll().collect { list ->
                emit(list.firstOrNull { it.feedUrl == key || it.feedUrl == feedUrl.trim() })
            }
        }
    }

    suspend fun saveProfile(
        feedUrl: String,
        speed: Float,
        skipIntroMs: Long,
        skipOutroMs: Long,
        newEpisodeRouting: String? = null,
        autoArchiveOnComplete: Boolean? = null
    ) {
        val key = normalizeKey(feedUrl)
        if (key.isBlank()) return
        val existing = getProfile(feedUrl)
        dao.upsert(
            PodcastPlaybackProfileEntity(
                feedUrl = key,
                playbackSpeed = speed.coerceIn(0.5f, 3.0f),
                skipIntroMs = skipIntroMs.coerceIn(0L, 120_000L),
                skipOutroMs = skipOutroMs.coerceIn(0L, 120_000L),
                updatedAtMs = System.currentTimeMillis(),
                newEpisodeRouting = com.example.data.database.NewEpisodeRouting
                    .fromStorage(newEpisodeRouting ?: existing?.newEpisodeRouting)
                    .storageValue,
                autoArchiveOnComplete = autoArchiveOnComplete ?: existing?.autoArchiveOnComplete ?: false
            )
        )
    }

    suspend fun saveRoutingRule(
        feedUrl: String,
        routing: com.example.data.database.NewEpisodeRouting,
        autoArchiveOnComplete: Boolean
    ) {
        val key = normalizeKey(feedUrl)
        if (key.isBlank()) return
        val existing = getProfile(feedUrl)
        dao.upsert(
            PodcastPlaybackProfileEntity(
                feedUrl = key,
                playbackSpeed = existing?.playbackSpeed ?: 1.0f,
                skipIntroMs = existing?.skipIntroMs ?: 0L,
                skipOutroMs = existing?.skipOutroMs ?: 0L,
                updatedAtMs = System.currentTimeMillis(),
                newEpisodeRouting = routing.storageValue,
                autoArchiveOnComplete = autoArchiveOnComplete
            )
        )
    }

    suspend fun deleteProfile(feedUrl: String) {
        val key = normalizeKey(feedUrl)
        if (key.isBlank()) return
        dao.deleteByFeedUrl(key)
        val raw = feedUrl.trim()
        if (raw.isNotBlank() && raw != key) {
            dao.deleteByFeedUrl(raw)
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: PodcastPlaybackProfileRepository? = null

        fun getInstance(context: Context): PodcastPlaybackProfileRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: PodcastPlaybackProfileRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
