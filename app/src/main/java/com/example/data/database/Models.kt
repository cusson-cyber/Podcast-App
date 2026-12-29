package com.example.data.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Relation
import androidx.room.Junction
import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Entity(tableName = "curated_feeds")
data class CuratedFeedEntity(
    @PrimaryKey val rssUrl: String,
    val categoryKey: String = "",
    val category: String,
    val zones: String, // Comma-separated
    val updatedAt: Long,
    val region: String = ""
)


@Immutable
@Entity(tableName = "podcast_entity")
data class PodcastEntity(
    @PrimaryKey val id: String,
    val titulo: String,
    val autor: String,
    val descricao: String,
    @ColumnInfo(name = "url_imagem") val urlImagem: String,
    @ColumnInfo(name = "url_feed") val urlFeed: String,
    @ColumnInfo(name = "timestamp_atualizacao") val timestampAtualizacao: Long
)

enum class DownloadStatus {
    NONE, DOWNLOADING, DOWNLOADED
}

@Immutable
@Entity(
    tableName = "episode_entity",
    foreignKeys = [
        ForeignKey(
            entity = PodcastEntity::class,
            parentColumns = ["id"],
            childColumns = ["podcast_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("podcast_id")]
)
data class EpisodeEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "podcast_id") val podcastId: String,
    val titulo: String,
    val descricao: String,
    @ColumnInfo(name = "url_audio") val urlAudio: String,
    val duracao: Long,
    @ColumnInfo(name = "progresso_reproducao") val progressoReproducao: Long,
    @ColumnInfo(name = "status_download") val statusDownload: DownloadStatus,
    @ColumnInfo(name = "data_publicacao") val dataPublicacao: Long,
    @ColumnInfo(name = "ultimo_ouvidotimestamp") val ultimoOuvidoTimestamp: Long = 0L
)

@Immutable
@Entity(
    tableName = "search_history_entity",
    indices = [Index("timestamp_busca")]
)
data class SearchHistoryEntity(
    @PrimaryKey val query: String,
    @ColumnInfo(name = "timestamp_busca") val timestampBusca: Long
)

// Keeping old models for compatibility
@Immutable
@Entity(tableName = "podcast_episodes")
data class PodcastEpisode(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val creatorName: String,
    val creatorAvatar: String,
    val topic: String,
    val audioUrl: String,
    val cutStartMs: Long,
    val cutEndMs: Long,
    val fullDuration: String,
    val fullDurationMs: Long = 0L,
    val cutDuration: String,
    val youtubeUrl: String,
    val likesCount: Int,
    val sharesCount: Int,
    val tipsCount: Int,
    val summaryText: String?,
    val language: String = "Português",
    val channelId: String = "",
    val feedUrl: String = "",
    val isDownloaded: Boolean = false,
    val localFilePath: String? = null,
    val isLiked: Boolean = false,
    val isSavedForOffline: Boolean = false,
    val playbackPositionMs: Long = 0L,
    val pubDateMs: Long = 0L,
    val lastPlayedTimestamp: Long = 0L,
    val isListened: Boolean = false,
    val transcriptUrl: String = "",
    val chaptersUrl: String = "",
    val chaptersJson: String = "",
    val triageState: String = EpisodeTriageState.NONE.storageValue,
    val triagedAtMs: Long = 0L
)

@Immutable
@Serializable
data class EpisodeChapter(
    val title: String,
    val startTimeMs: Long,
    val endTimeMs: Long = 0L,
    val imageUrl: String = "",
    val url: String = "",
    val id: String = "",
    val shortSummary: String = "",
    val source: String = "FEED"
)

@Immutable
@Serializable
@Entity(tableName = "manual_playlists")
data class ManualPlaylist(
    @PrimaryKey val id: String,
    val title: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class ManualPlaylistWithEpisodes(
    val playlist: ManualPlaylist,
    val episodes: List<PodcastEpisode>
)

@Immutable
@Serializable
@Entity(
    tableName = "playlist_episode_cross_ref",
    primaryKeys = ["playlistId", "episodeId"],
    indices = [Index("playlistId"), Index("episodeId")]
)
data class PlaylistEpisodeCrossRef(
    val playlistId: String,
    val episodeId: String,
    val orderIndex: Int = 0
)

@Immutable
@Serializable
@Entity(tableName = "magic_mix_playlists")
data class MagicMixPlaylist(
    @PrimaryKey val id: String,
    val title: String,
    val prompt: String,
    val createdAt: Long = System.currentTimeMillis(),
    val totalDurationMs: Long = 0L,
    val isMagicMix: Boolean = true
)

data class MagicMixWithEpisodes(
    val playlist: MagicMixPlaylist,
    val episodes: List<PodcastEpisode>
)

@Immutable
@Serializable
@Entity(
    tableName = "magic_mix_episode_cross_ref",
    primaryKeys = ["mixId", "episodeId"],
    indices = [Index("mixId"), Index("episodeId")]
)
data class MagicMixEpisodeCrossRef(
    val mixId: String,
    val episodeId: String,
    val orderIndex: Int = 0
)

@Immutable
@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val theme: String,
    val episodeIds: String // Comma-separated list of episode IDs (e.g. "ep_1,ep_2,ep_3")
)

@Immutable
@Entity(tableName = "user_stats")
data class UserStats(
    @PrimaryKey val userId: String = "current_user",
    val streakDays: Int = 3,
    val lastActiveDate: String = "2026-07-14",
    val totalPoints: Int = 450,
    val level: Int = 3,
    val todayMinutesListened: Float = 12f,
    val weeklyGoalMinutes: Float = 150f,
    val completedChallengeIds: String = "challenge_1", // Comma-separated list of challenge IDs
    val balanceTips: Int = 180 // Virtual coins wallet for tipping creators
)

@Immutable
@Entity(tableName = "creator_performance")
data class CreatorPerformance(
    @PrimaryKey val creatorId: String,
    val creatorName: String,
    val totalListens: Int,
    val completionRate: Float, // e.g. 0.74 (74%)
    val averageListeningTime: Int, // in seconds
    val totalEarnedTips: Int, // virtual currency
    val followerCount: Int
)

@Immutable
@Entity(tableName = "podcast_channels")
data class PodcastChannel(
    @PrimaryKey val feedUrl: String,
    val channelId: String = "",
    val title: String,
    val description: String,
    val imageUrl: String = "",
    val rssImageUrl: String = "",
    val category: String,
    val isSubscribed: Boolean = false,
    val region: String = "Internacional",
    val language: String = "Português",
    val duration: String = "Longa",
    val authorityScore: Int = 0,
    val lastUpdatedTimestamp: Long = 0L,
    val ratingAverage: Float = 0f,
    val ratingCount: Int = 0,
    val lastEpisodePubDateMs: Long = 0L
) {
    val displayImageUrl: String
        get() = imageUrl.trim().ifBlank { rssImageUrl.trim() }

    fun getCanonicalId(): String {
        return feedUrl.ifBlank { "urn:podcast:${channelId.ifBlank { title.hashCode().toString() }}" }
    }
}

@Immutable
data class Podcast(
    val id: String,
    val title: String,
    val author: String,
    val imageUrl: String
)

@Immutable
@Serializable
data class TopicCount(
    val topic: String = "",
    val count: Int = 0
)

@Immutable
@Serializable
data class Bookmark(
    val episodeId: String = "",
    val timestampMs: Long = 0L,
    val title: String = "",
    val id: String = "",
    val episodeTitle: String = "",
    val creatorName: String = "",
    val creatorAvatar: String = "",
    val note: String = "",
    val createdAtMs: Long = 0L
)

@Immutable
@Serializable
data class ListeningStats(
    val totalMinutesListened: Float = 0f,
    val topTopics: List<TopicCount> = emptyList(),
    val dailyListeningMinutes: Map<String, Float> = emptyMap()
)

@Immutable
@Serializable
data class RecommendationProfile(
    val preferredTopics: List<String> = emptyList(),
    val preferredLanguages: List<String> = emptyList(),
    val dislikedShowIds: List<String> = emptyList()
)

@Immutable
@Serializable
data class RssChannel(
    val title: String = "",
    val description: String = "",
    val feedUrl: String = "",
    val imageUrl: String = "",
    val category: String = ""
)

@Immutable
@Serializable
data class LiveMessage(
    val id: String = "",
    val senderId: String = "",
    val sender: String = "",
    val message: String = "",
    val isSystem: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Immutable
@Serializable
data class Participant(
    val id: String = "",
    val name: String = "",
    val avatarUrl: String = "",
    val isSpeaking: Boolean = false,
    val isHost: Boolean = false,
    val isMuted: Boolean = true,
    val handRaised: Boolean = false,
    val role: String = "LISTENER"
)

@Immutable
@Serializable
data class LiveRoom(
    val id: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val title: String = "",
    val category: String = "Geral",
    val viewerCount: Int = 0,
    val isStreaming: Boolean = false,
    val isUserSpeaking: Boolean = false,
    val userHandRaised: Boolean = false,
    val chatMessages: List<LiveMessage> = emptyList(),
    val speakers: List<Participant> = emptyList(),
    val listeners: List<Participant> = emptyList(),
    val currentContentUrl: String? = null,
    val contentType: String = "radio"
)

@Immutable
@Serializable
data class CollectionFolder(
    val id: String = "",
    val name: String = "",
    val feedUrls: Set<String> = emptySet()
)

@Immutable
@Serializable
@Entity(tableName = "smart_folders")
data class SmartFolder(
    @PrimaryKey val id: String = "",
    val title: String = "",
    val description: String = "",
    val isAutoGenerated: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val ruleJson: String = ""
)

@Immutable
@Serializable
@Entity(
    tableName = "smart_folder_podcast_cross_ref",
    primaryKeys = ["folderId", "podcastFeedUrl"],
    foreignKeys = [
        ForeignKey(
            entity = SmartFolder::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = PodcastChannel::class,
            parentColumns = ["feedUrl"],
            childColumns = ["podcastFeedUrl"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("folderId"), Index("podcastFeedUrl")]
)
data class SmartFolderPodcastCrossRef(
    val folderId: String = "",
    val podcastFeedUrl: String = ""
)

@Immutable
data class SmartFolderWithPodcasts(
    @Embedded val folder: SmartFolder,
    @Relation(
        parentColumn = "id",
        entityColumn = "feedUrl",
        associateBy = Junction(SmartFolderPodcastCrossRef::class, parentColumn = "folderId", entityColumn = "podcastFeedUrl")
    )
    val podcasts: List<PodcastChannel>
)

@Immutable
@Serializable
@Entity(tableName = "radio_stations")
data class RadioStationEntity(
    @PrimaryKey val id: String, // streamUrl or unique id
    val name: String,
    val imageUrl: String = "https://picsum.photos/id/100/400/400",
    val region: String = "Internacional",
    val category: String = "Geral",
    val streamUrl: String,
    val isSubscribed: Boolean = true,
    val isCurated: Boolean = false,
    val websiteUrl: String = "",
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Immutable
@Serializable
@Entity(tableName = "scheduled_recordings")
data class ScheduledRecordingEntity(
    @PrimaryKey val id: String = java.util.UUID.randomUUID().toString(),
    val radioName: String,
    val streamUrl: String,
    val programTitle: String,
    val startTimeMs: Long,
    val durationMs: Long,
    val isCompleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Immutable
@Serializable
data class UserSessionState(
    val activeEpisodeId: String? = null,
    val queue: List<String> = emptyList(),
    val selectedTopic: String? = null,
    val playbackSpeed: Float = 1.0f,
    val skipIntroMs: Long = 0L,
    val skipOutroMs: Long = 0L,
    val autoPlayNext: Boolean = true,
    val completedEpisodeIds: Set<String> = emptySet(),
    val downloadedEpisodeIds: Set<String> = emptySet(),
    val bookmarks: List<Bookmark> = emptyList(),
    val listeningStats: ListeningStats = ListeningStats(),
    val recommendationProfile: RecommendationProfile = RecommendationProfile(),
    val followedCreatorIds: Set<String> = emptySet(),
    val sharedEpisodeIds: Set<String> = emptySet()
)
