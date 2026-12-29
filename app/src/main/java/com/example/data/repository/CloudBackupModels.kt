package com.example.data.repository

import androidx.annotation.Keep
import com.example.core.player.ActiveEpisodeSnapshotDto
import com.example.data.database.Bookmark
import com.example.data.database.CollectionFolder
import com.example.data.database.ListeningStats
import com.example.data.database.SmartFolder
import com.example.data.database.SmartFolderPodcastCrossRef
import com.example.feature.foryou.UserBehaviorProfile
import com.google.firebase.firestore.IgnoreExtraProperties
import kotlinx.serialization.Serializable

@Keep
@Serializable
data class SubscribedChannelSummary(
    val feedUrl: String = "",
    val title: String = "",
    val imageUrl: String = "",
    val description: String = "",
    val category: String = "Podcast",
    val language: String = "Português"
)

@Serializable
data class PodcastBackup(
    val subscribedPodcastIds: List<String> = emptyList(),
    val subscribedChannels: List<SubscribedChannelSummary> = emptyList(),
    val playlistIds: List<String> = emptyList(),
    val episodeProgress: Map<String, Long> = emptyMap(),
    val likedEpisodeIds: List<String> = emptyList(),
    val savedEpisodeIds: List<String> = emptyList(),
    val historyEpisodeIds: List<String> = emptyList(),
    val lastUpdated: Long = 0L,
    val themePreference: String? = null,
    val lastTabRoute: String? = null,
    val activeEpisodeId: String? = null,
    val lastPlaybackPositionMs: Long? = null,
    val queue: List<String> = emptyList(),
    val selectedTopic: String? = null,
    val playbackSpeed: Float = 1.0f,
    val skipIntroMs: Long = 0L,
    val skipOutroMs: Long = 0L,
    val autoPlayNext: Boolean = true,
    val completedEpisodeIds: List<String> = emptyList(),
    val downloadedEpisodeIds: List<String> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val listeningStats: ListeningStats = ListeningStats(),
    val likedShowIds: List<String> = emptyList(),
    val blacklistedShowIds: List<String> = emptyList(),
    val followedCreatorIds: List<String> = emptyList(),
    val sharedEpisodeIds: List<String> = emptyList(),
    val userBehaviorProfile: UserBehaviorProfile = UserBehaviorProfile(),
    val creationDate: Long = System.currentTimeMillis(),
    val smartFolders: List<SmartFolder> = emptyList(),
    val smartFolderCrossRefs: List<SmartFolderPodcastCrossRef> = emptyList(),
    val collectionFolders: List<CollectionFolder> = emptyList(),
    val streakDays: Int = 0,
    val lastStreakDateMs: Long = 0L,
    val lastDeviceId: String? = null,
    val lastDeviceName: String? = null,
    val activePlaybackUpdatedAt: Long? = null,
    val activeEpisodeSnapshot: ActiveEpisodeSnapshotDto? = null,
    val autoFollowTranscript: Boolean = true,
    val savedSmartSummaries: Map<String, String> = emptyMap(),
    val archivedEpisodeIds: List<String> = emptyList(),
    val channelRoutingRules: Map<String, String> = emptyMap(),
    val discoveryRegion: String? = null,
    val discoveryCategoryMode: String? = null,
    val discoveryCategoryKeys: List<String> = emptyList()
)

@Keep
@IgnoreExtraProperties
data class CollectionFolderFirestoreDto(
    val id: String = "",
    val name: String = "",
    val feedUrls: List<String> = emptyList()
) {
    fun toDomain() = CollectionFolder(id = id, name = name, feedUrls = feedUrls.toSet())
}

@Keep
@IgnoreExtraProperties
data class UserBehaviorProfileFirestoreDto(
    val completionRates: Map<String, Float> = emptyMap(),
    val categoryWeights: Map<String, Float> = emptyMap(),
    val authorWeights: Map<String, Float> = emptyMap(),
    val skippedEpisodeIds: List<String> = emptyList(),
    val likedEpisodeIds: List<String> = emptyList(),
    val completedEpisodeIds: List<String> = emptyList(),
    val playCount: Map<String, Int> = emptyMap(),
    val sessionCount: Int = 0,
    val lastActiveMs: Long = 0L
) {
    fun toDomain() = UserBehaviorProfile(
        completionRates = completionRates,
        categoryWeights = categoryWeights,
        authorWeights = authorWeights,
        skippedEpisodeIds = skippedEpisodeIds.toSet(),
        likedEpisodeIds = likedEpisodeIds.toSet(),
        completedEpisodeIds = completedEpisodeIds.toSet(),
        playCount = playCount,
        sessionCount = sessionCount,
        lastActiveMs = lastActiveMs
    )
}

@Keep
@IgnoreExtraProperties
data class PodcastBackupFirestoreDto(
    val subscribedPodcastIds: List<String> = emptyList(),
    val subscribedChannels: List<SubscribedChannelSummary> = emptyList(),
    val playlistIds: List<String> = emptyList(),
    val episodeProgress: Map<String, Long> = emptyMap(),
    val likedEpisodeIds: List<String> = emptyList(),
    val savedEpisodeIds: List<String> = emptyList(),
    val historyEpisodeIds: List<String> = emptyList(),
    val lastUpdated: Long = 0L,
    val themePreference: String? = null,
    val lastTabRoute: String? = null,
    val activeEpisodeId: String? = null,
    val lastPlaybackPositionMs: Long? = null,
    val queue: List<String> = emptyList(),
    val selectedTopic: String? = null,
    val playbackSpeed: Float = 1.0f,
    val skipIntroMs: Long = 0L,
    val skipOutroMs: Long = 0L,
    val autoPlayNext: Boolean = true,
    val completedEpisodeIds: List<String> = emptyList(),
    val downloadedEpisodeIds: List<String> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val listeningStats: ListeningStats = ListeningStats(),
    val likedShowIds: List<String> = emptyList(),
    val blacklistedShowIds: List<String> = emptyList(),
    val followedCreatorIds: List<String> = emptyList(),
    val sharedEpisodeIds: List<String> = emptyList(),
    val userBehaviorProfile: UserBehaviorProfileFirestoreDto = UserBehaviorProfileFirestoreDto(),
    val creationDate: Long = System.currentTimeMillis(),
    val smartFolders: List<SmartFolder> = emptyList(),
    val smartFolderCrossRefs: List<SmartFolderPodcastCrossRef> = emptyList(),
    val collectionFolders: List<CollectionFolderFirestoreDto> = emptyList(),
    val streakDays: Int = 0,
    val lastStreakDateMs: Long = 0L,
    val lastDeviceId: String? = null,
    val lastDeviceName: String? = null,
    val activePlaybackUpdatedAt: Long? = null,
    val activeEpisodeSnapshot: ActiveEpisodeSnapshotDto? = null,
    val autoFollowTranscript: Boolean = true,
    val savedSmartSummaries: Map<String, String> = emptyMap(),
    val archivedEpisodeIds: List<String> = emptyList(),
    val channelRoutingRules: Map<String, String> = emptyMap(),
    val discoveryRegion: String? = null,
    val discoveryCategoryMode: String? = null,
    val discoveryCategoryKeys: List<String> = emptyList()
) {
    fun toBackup() = PodcastBackup(
        subscribedPodcastIds = subscribedPodcastIds,
        subscribedChannels = subscribedChannels,
        playlistIds = playlistIds,
        episodeProgress = episodeProgress,
        likedEpisodeIds = likedEpisodeIds,
        savedEpisodeIds = savedEpisodeIds,
        historyEpisodeIds = historyEpisodeIds,
        lastUpdated = lastUpdated,
        themePreference = themePreference,
        lastTabRoute = lastTabRoute,
        activeEpisodeId = activeEpisodeId,
        lastPlaybackPositionMs = lastPlaybackPositionMs,
        queue = queue,
        selectedTopic = selectedTopic,
        playbackSpeed = playbackSpeed,
        skipIntroMs = skipIntroMs,
        skipOutroMs = skipOutroMs,
        autoPlayNext = autoPlayNext,
        completedEpisodeIds = completedEpisodeIds,
        downloadedEpisodeIds = downloadedEpisodeIds,
        bookmarks = bookmarks,
        listeningStats = listeningStats,
        likedShowIds = likedShowIds,
        blacklistedShowIds = blacklistedShowIds,
        followedCreatorIds = followedCreatorIds,
        sharedEpisodeIds = sharedEpisodeIds,
        userBehaviorProfile = userBehaviorProfile.toDomain(),
        creationDate = creationDate,
        smartFolders = smartFolders,
        smartFolderCrossRefs = smartFolderCrossRefs,
        collectionFolders = collectionFolders.map { it.toDomain() },
        streakDays = streakDays,
        lastStreakDateMs = lastStreakDateMs,
        lastDeviceId = lastDeviceId,
        lastDeviceName = lastDeviceName,
        activePlaybackUpdatedAt = activePlaybackUpdatedAt,
        activeEpisodeSnapshot = activeEpisodeSnapshot,
        autoFollowTranscript = autoFollowTranscript,
        savedSmartSummaries = savedSmartSummaries,
        archivedEpisodeIds = archivedEpisodeIds,
        channelRoutingRules = channelRoutingRules,
        discoveryRegion = discoveryRegion,
        discoveryCategoryMode = discoveryCategoryMode,
        discoveryCategoryKeys = discoveryCategoryKeys
    )
}

internal fun PodcastBackup.toFirestoreDto(): PodcastBackupFirestoreDto = PodcastBackupFirestoreDto(
    subscribedPodcastIds = subscribedPodcastIds,
    subscribedChannels = subscribedChannels,
    playlistIds = playlistIds,
    episodeProgress = episodeProgress,
    likedEpisodeIds = likedEpisodeIds,
    savedEpisodeIds = savedEpisodeIds,
    historyEpisodeIds = historyEpisodeIds,
    lastUpdated = lastUpdated,
    themePreference = themePreference,
    lastTabRoute = lastTabRoute,
    activeEpisodeId = activeEpisodeId,
    lastPlaybackPositionMs = lastPlaybackPositionMs,
    queue = queue,
    selectedTopic = selectedTopic,
    playbackSpeed = playbackSpeed,
    skipIntroMs = skipIntroMs,
    skipOutroMs = skipOutroMs,
    autoPlayNext = autoPlayNext,
    completedEpisodeIds = completedEpisodeIds,
    downloadedEpisodeIds = downloadedEpisodeIds,
    bookmarks = bookmarks,
    listeningStats = listeningStats,
    likedShowIds = likedShowIds,
    blacklistedShowIds = blacklistedShowIds,
    followedCreatorIds = followedCreatorIds,
    sharedEpisodeIds = sharedEpisodeIds,
    userBehaviorProfile = UserBehaviorProfileFirestoreDto(
        completionRates = userBehaviorProfile.completionRates,
        categoryWeights = userBehaviorProfile.categoryWeights,
        authorWeights = userBehaviorProfile.authorWeights,
        skippedEpisodeIds = userBehaviorProfile.skippedEpisodeIds.toList(),
        likedEpisodeIds = userBehaviorProfile.likedEpisodeIds.toList(),
        completedEpisodeIds = userBehaviorProfile.completedEpisodeIds.toList(),
        playCount = userBehaviorProfile.playCount,
        sessionCount = userBehaviorProfile.sessionCount,
        lastActiveMs = userBehaviorProfile.lastActiveMs
    ),
    creationDate = creationDate,
    smartFolders = smartFolders,
    smartFolderCrossRefs = smartFolderCrossRefs,
    collectionFolders = collectionFolders.map {
        CollectionFolderFirestoreDto(id = it.id, name = it.name, feedUrls = it.feedUrls.toList())
    },
    streakDays = streakDays,
    lastStreakDateMs = lastStreakDateMs,
    lastDeviceId = lastDeviceId,
    lastDeviceName = lastDeviceName,
    activePlaybackUpdatedAt = activePlaybackUpdatedAt,
    activeEpisodeSnapshot = activeEpisodeSnapshot,
    autoFollowTranscript = autoFollowTranscript,
    savedSmartSummaries = savedSmartSummaries,
    archivedEpisodeIds = archivedEpisodeIds,
    channelRoutingRules = channelRoutingRules,
    discoveryRegion = discoveryRegion,
    discoveryCategoryMode = discoveryCategoryMode,
    discoveryCategoryKeys = discoveryCategoryKeys
)
