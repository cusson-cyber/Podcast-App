package com.example.data.database

import androidx.compose.runtime.Immutable
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Immutable
@Entity(tableName = "episode_ai_cache")
data class EpisodeAiCacheEntity(
    @PrimaryKey val episodeId: String,
    val transcriptText: String = "",
    val transcriptInsight: String = "",
    val qaHistoryJson: String = "",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val audioUrlFingerprint: String = "",
    val feedHash: String = "",
    val transcriptJson: String = "",
    val transcriptSource: String = "",
    val transcriptLanguage: String = "",
    val summaryJson: String = "",
    val status: String = "IDLE",
    val errorMessage: String = "",
    val expiresAtMs: Long = 0L
)

@Immutable
@Entity(tableName = "podcast_playback_profiles")
data class PodcastPlaybackProfileEntity(
    @PrimaryKey val feedUrl: String,
    val playbackSpeed: Float = 1.0f,
    val skipIntroMs: Long = 0L,
    val skipOutroMs: Long = 0L,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val newEpisodeRouting: String = NewEpisodeRouting.INBOX.storageValue,
    val autoArchiveOnComplete: Boolean = false
)

@Immutable
@Serializable
data class EpisodeQaMessage(
    val id: String,
    val role: String,
    val text: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Immutable
@Serializable
data class SmartFolderRuleSpec(
    val maxDurationMinutes: Int? = null,
    val unplayedOnly: Boolean = false,
    val downloadedOnly: Boolean = false,
    val recentDays: Int? = null,
    val topicFilter: String = "",
    val languageFilter: String = ""
) {
    val isDynamic: Boolean
        get() = maxDurationMinutes != null ||
            unplayedOnly ||
            downloadedOnly ||
            recentDays != null ||
            topicFilter.isNotBlank() ||
            languageFilter.isNotBlank()
}
