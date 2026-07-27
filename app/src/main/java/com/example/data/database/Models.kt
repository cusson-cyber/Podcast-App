package com.example.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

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
    val cutDuration: String,
    val youtubeUrl: String,
    val likesCount: Int,
    val sharesCount: Int,
    val tipsCount: Int,
    val summaryText: String?,
    val language: String = "Português",
    val isDownloaded: Boolean = false,
    val isLiked: Boolean = false,
    val isSavedForOffline: Boolean = false,
    val playbackPositionMs: Long = 0L
)

@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val theme: String,
    val episodeIds: String // Comma-separated list of episode IDs (e.g. "ep_1,ep_2,ep_3")
)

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

@Entity(tableName = "podcast_channels")
data class PodcastChannel(
    @PrimaryKey val feedUrl: String,
    val title: String,
    val description: String,
    val imageUrl: String,
    val category: String
)

data class Podcast(
    val id: String,
    val title: String,
    val author: String,
    val imageUrl: String
)
