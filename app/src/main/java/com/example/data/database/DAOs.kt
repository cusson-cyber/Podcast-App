package com.example.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CuratedFeedDao {
    @Query("SELECT * FROM curated_feeds")
    fun getAllCuratedFeeds(): Flow<List<CuratedFeedEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCuratedFeeds(feeds: List<CuratedFeedEntity>)

    @Query("SELECT * FROM curated_feeds WHERE category = :category")
    fun getFeedsByCategory(category: String): Flow<List<CuratedFeedEntity>>

    @Query("SELECT * FROM curated_feeds WHERE zones LIKE '%' || :zone || '%'")
    fun getFeedsByZone(zone: String): Flow<List<CuratedFeedEntity>>
    
    @Query("DELETE FROM curated_feeds")
    suspend fun clearAll()

    @Transaction
    @Query("""
        SELECT pc.* FROM podcast_channels pc
        INNER JOIN curated_feeds cf ON pc.feedUrl = cf.rssUrl
        WHERE :category = '' OR :category = 'Todos' OR cf.category = :category OR cf.categoryKey = :category OR pc.category = :category
    """)
    fun getChannelsByCategory(category: String): Flow<List<PodcastChannel>>

    @Transaction
    @Query("""
        SELECT pc.* FROM podcast_channels pc
        INNER JOIN curated_feeds cf ON pc.feedUrl = cf.rssUrl
        WHERE :zone = '' OR cf.zones = :zone OR (',' || cf.zones || ',') LIKE ('%,' || :zone || ',%')
    """)
    fun getChannelsByZone(zone: String): Flow<List<PodcastChannel>>

    @Query("SELECT rssUrl FROM curated_feeds")
    suspend fun getAllUrls(): List<String>

    @Query("DELETE FROM curated_feeds WHERE rssUrl NOT IN (:validUrls)")
    suspend fun deleteFeedsNotIn(validUrls: List<String>)
}

@Dao
interface PodcastDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPodcast(podcast: PodcastEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPodcasts(podcasts: List<PodcastEntity>)

    @Query("SELECT * FROM podcast_entity WHERE titulo LIKE '%' || :query || '%' OR autor LIKE '%' || :query || '%'")
    fun searchPodcasts(query: String): Flow<List<PodcastEntity>>
}

@Dao
interface SearchHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSearch(search: SearchHistoryEntity)

    @Query("SELECT * FROM search_history_entity ORDER BY timestamp_busca DESC LIMIT 10")
    fun getRecentSearches(): Flow<List<SearchHistoryEntity>>
}

@Dao
interface EpisodeDao {
    @Query("SELECT * FROM podcast_episodes ORDER BY pubDateMs DESC LIMIT 200")
    fun getAllEpisodes(): Flow<List<PodcastEpisode>>

    @Query("SELECT * FROM podcast_episodes WHERE id = :id")
    suspend fun getEpisodeById(id: String): PodcastEpisode?

    @Query("SELECT * FROM podcast_episodes WHERE id IN (:ids)")
    suspend fun getEpisodesByIds(ids: List<String>): List<PodcastEpisode>

    @Query("SELECT * FROM podcast_episodes WHERE title LIKE '%' || :query || '%' OR creatorName LIKE '%' || :query || '%' ORDER BY pubDateMs DESC LIMIT 100")
    fun searchEpisodes(query: String): Flow<List<PodcastEpisode>>

    @Query("SELECT * FROM podcast_episodes WHERE topic = :topic ORDER BY pubDateMs DESC LIMIT 100")
    fun getEpisodesByTopic(topic: String): Flow<List<PodcastEpisode>>

    @Query("SELECT * FROM podcast_episodes WHERE feedUrl = :feedUrl ORDER BY pubDateMs DESC LIMIT 100")
    fun getEpisodesByFeedUrl(feedUrl: String): Flow<List<PodcastEpisode>>

    @Query("SELECT * FROM podcast_episodes WHERE isSavedForOffline = 1 OR isDownloaded = 1 ORDER BY pubDateMs DESC LIMIT 100")
    fun getOfflineEpisodes(): Flow<List<PodcastEpisode>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpisodes(episodes: List<PodcastEpisode>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpisode(episode: PodcastEpisode)

    @Update
    suspend fun updateEpisode(episode: PodcastEpisode)

    @Query("UPDATE podcast_episodes SET isLiked = :isLiked WHERE id = :id")
    suspend fun updateLikedState(id: String, isLiked: Boolean)

    @Query("UPDATE podcast_episodes SET isSavedForOffline = :isSaved WHERE id = :id")
    suspend fun updateSavedState(id: String, isSaved: Boolean)

    @Query("UPDATE podcast_episodes SET summaryText = :summary WHERE id = :id")
    suspend fun updateSummary(id: String, summary: String)

    @Query("UPDATE podcast_episodes SET chaptersJson = :chaptersJson WHERE id = :id")
    suspend fun updateChaptersJson(id: String, chaptersJson: String)

    @Query("SELECT * FROM podcast_episodes WHERE lastPlayedTimestamp > 0 ORDER BY lastPlayedTimestamp DESC LIMIT 200")
    fun getHistoryEpisodes(): Flow<List<PodcastEpisode>>

    @Query("UPDATE podcast_episodes SET playbackPositionMs = :position, lastPlayedTimestamp = :timestamp WHERE id = :id")
    suspend fun updatePlaybackProgress(id: String, position: Long, timestamp: Long)

    @Query("UPDATE podcast_episodes SET playbackPositionMs = :position WHERE id = :id")
    suspend fun updatePlaybackPosition(id: String, position: Long)

    @Query("SELECT playbackPositionMs FROM podcast_episodes WHERE id = :id")
    suspend fun getPlaybackPosition(id: String): Long?

    @Query("UPDATE podcast_episodes SET isDownloaded = :isDownloaded, localFilePath = :localPath WHERE id = :id")
    suspend fun updateDownloadState(id: String, isDownloaded: Boolean, localPath: String?)

    @Query("UPDATE podcast_episodes SET isSavedForOffline = 0, isDownloaded = 0, localFilePath = NULL")
    suspend fun clearAllOfflineEpisodes()

    @Query("SELECT SUM(playbackPositionMs) FROM podcast_episodes")
    suspend fun getTotalPlaybackTime(): Long?

    @Query("SELECT COUNT(*) FROM podcast_episodes WHERE isLiked = 1")
    fun getFavoriteCount(): Flow<Int>

    @Query("SELECT * FROM podcast_episodes WHERE isLiked = 1 ORDER BY pubDateMs DESC LIMIT 100")
    fun getLikedEpisodes(): Flow<List<PodcastEpisode>>

    @Query("SELECT topic, COUNT(*) as count FROM podcast_episodes GROUP BY topic ORDER BY count DESC LIMIT 5")
    fun getTopTopics(): Flow<List<TopicCount>>

    @Query("SELECT * FROM podcast_episodes WHERE isDownloaded = 1 ORDER BY pubDateMs DESC LIMIT 100")
    fun getDownloadedEpisodes(): Flow<List<PodcastEpisode>>

    @Query("SELECT COUNT(*) FROM podcast_episodes WHERE isListened = 1")
    fun getCompletedEpisodesCount(): Flow<Int>

    @Query("UPDATE podcast_episodes SET isListened = 1 WHERE id = :id")
    suspend fun markEpisodeListened(id: String)

    @Query("SELECT * FROM podcast_episodes WHERE triageState = 'INBOX' AND isListened = 0 ORDER BY pubDateMs DESC LIMIT 200")
    fun observeInboxEpisodes(): Flow<List<PodcastEpisode>>

    @Query("SELECT COUNT(*) FROM podcast_episodes WHERE triageState = 'INBOX' AND isListened = 0")
    fun observeInboxCount(): Flow<Int>

    @Query("SELECT * FROM podcast_episodes WHERE triageState = 'ARCHIVED' ORDER BY triagedAtMs DESC, pubDateMs DESC LIMIT 200")
    fun observeArchivedEpisodes(): Flow<List<PodcastEpisode>>

    @Query("SELECT id FROM podcast_episodes WHERE triageState = 'ARCHIVED'")
    fun observeArchivedEpisodeIds(): Flow<List<String>>

    @Query("SELECT * FROM podcast_episodes WHERE triageState = 'INBOX' AND isListened = 0 AND feedUrl = :feedUrl ORDER BY pubDateMs DESC")
    suspend fun getPendingInboxByFeedUrl(feedUrl: String): List<PodcastEpisode>

    @Query("UPDATE podcast_episodes SET triageState = :state, triagedAtMs = :timestampMs WHERE id = :id")
    suspend fun updateTriageState(id: String, state: String, timestampMs: Long)

    @Query("UPDATE podcast_episodes SET triageState = :state, triagedAtMs = :timestampMs WHERE id IN (:ids)")
    suspend fun updateTriageStatesBulk(ids: List<String>, state: String, timestampMs: Long)

    // SMART PLAYLISTS QUERIES
    @Query("SELECT * FROM podcast_episodes WHERE playbackPositionMs > 0 AND (fullDurationMs <= 0 OR playbackPositionMs < (fullDurationMs * 0.95)) AND isListened = 0 ORDER BY lastPlayedTimestamp DESC LIMIT 100")
    fun getContinueListeningEpisodes(): Flow<List<PodcastEpisode>>

    @Query("SELECT * FROM podcast_episodes WHERE lastPlayedTimestamp >= :startTime AND lastPlayedTimestamp <= :endTime AND ((fullDurationMs > 0 AND playbackPositionMs > (fullDurationMs * 0.15)) OR (fullDurationMs = 0 AND playbackPositionMs > 30000)) ORDER BY lastPlayedTimestamp DESC LIMIT 100")
    fun getEpisodesPlayedInRange(startTime: Long, endTime: Long): Flow<List<PodcastEpisode>>

    @Query("""
        SELECT e.* FROM podcast_episodes e 
        INNER JOIN podcast_channels c ON e.feedUrl = c.feedUrl 
        WHERE c.isSubscribed = 1 AND e.pubDateMs >= :sinceTimestamp 
        ORDER BY e.pubDateMs DESC
        LIMIT 100
    """)
    fun getRecentSubscribedEpisodes(sinceTimestamp: Long): Flow<List<PodcastEpisode>>

    @Query("UPDATE podcast_episodes SET fullDurationMs = :durationMs WHERE id = :id")
    suspend fun updateFullDuration(id: String, durationMs: Long)

    @Delete
    suspend fun deleteEpisode(episode: PodcastEpisode)

    @Query("""
        DELETE FROM podcast_episodes
        WHERE feedUrl NOT IN (:validUrls)
          AND isSavedForOffline = 0
          AND isDownloaded = 0
          AND lastPlayedTimestamp = 0
          AND playbackPositionMs = 0
          AND isListened = 0
          AND isLiked = 0
          AND feedUrl NOT IN (SELECT feedUrl FROM podcast_channels WHERE isSubscribed = 1)
          AND id NOT IN (SELECT episodeId FROM magic_mix_episode_cross_ref)
          AND id NOT IN (SELECT episodeId FROM playlist_episode_cross_ref)
    """)
    suspend fun deleteEpisodesNotIn(validUrls: List<String>)
}

@Dao
interface ManualPlaylistDao {
    @Query("SELECT * FROM manual_playlists ORDER BY createdAt DESC")
    fun getAllManualPlaylists(): Flow<List<ManualPlaylist>>

    @Query("SELECT * FROM manual_playlists WHERE id = :id")
    suspend fun getPlaylistById(id: String): ManualPlaylist?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: ManualPlaylist)

    @Delete
    suspend fun deletePlaylist(playlist: ManualPlaylist)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpisodeToPlaylist(crossRef: PlaylistEpisodeCrossRef)

    @Query("DELETE FROM playlist_episode_cross_ref WHERE playlistId = :playlistId AND episodeId = :episodeId")
    suspend fun removeEpisodeFromPlaylist(playlistId: String, episodeId: String)

    @Transaction
    @Query("SELECT e.* FROM podcast_episodes e INNER JOIN playlist_episode_cross_ref ref ON e.id = ref.episodeId WHERE ref.playlistId = :playlistId ORDER BY ref.orderIndex ASC LIMIT 100")
    fun getEpisodesForPlaylist(playlistId: String): Flow<List<PodcastEpisode>>

    @Transaction
    @Query("SELECT e.* FROM podcast_episodes e INNER JOIN playlist_episode_cross_ref ref ON e.id = ref.episodeId WHERE ref.playlistId = :playlistId ORDER BY ref.orderIndex ASC LIMIT 100")
    suspend fun getEpisodesForPlaylistSync(playlistId: String): List<PodcastEpisode>
}

@Dao
interface MagicMixDao {
    @Query("SELECT * FROM magic_mix_playlists ORDER BY createdAt DESC")
    fun getAllMagicMixes(): Flow<List<MagicMixPlaylist>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMagicMix(mix: MagicMixPlaylist)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpisodeToMix(crossRef: MagicMixEpisodeCrossRef)

    @Transaction
    @Query("SELECT e.* FROM podcast_episodes e INNER JOIN magic_mix_episode_cross_ref ref ON e.id = ref.episodeId WHERE ref.mixId = :mixId ORDER BY ref.orderIndex ASC LIMIT 100")
    fun getEpisodesForMix(mixId: String): Flow<List<PodcastEpisode>>

    @Transaction
    @Query("SELECT e.* FROM podcast_episodes e INNER JOIN magic_mix_episode_cross_ref ref ON e.id = ref.episodeId WHERE ref.mixId = :mixId ORDER BY ref.orderIndex ASC LIMIT 100")
    suspend fun getEpisodesForMixSync(mixId: String): List<PodcastEpisode>

    @Query("DELETE FROM magic_mix_playlists WHERE id = :id")
    suspend fun deleteMagicMixById(id: String)

    @Query("DELETE FROM magic_mix_episode_cross_ref WHERE mixId = :mixId AND episodeId = :episodeId")
    suspend fun removeEpisodeFromMix(mixId: String, episodeId: String)
}

@Dao
interface EpisodeEntityDao {
    @Query("SELECT * FROM episode_entity WHERE podcast_id = :podcastId ORDER BY data_publicacao DESC")
    fun getEpisodesForPodcast(podcastId: String): Flow<List<EpisodeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpisodes(episodes: List<EpisodeEntity>)
}

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists")
    fun getAllPlaylists(): Flow<List<Playlist>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: Playlist)

    @Delete
    suspend fun deletePlaylist(playlist: Playlist)
}

@Dao
interface UserStatsDao {
    @Query("SELECT * FROM user_stats WHERE userId = :userId LIMIT 1")
    fun getUserStats(userId: String = "current_user"): Flow<UserStats?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateUserStats(stats: UserStats)
}

@Dao
interface CreatorPerformanceDao {
    @Query("SELECT * FROM creator_performance")
    fun getAllCreatorMetrics(): Flow<List<CreatorPerformance>>

    @Query("SELECT * FROM creator_performance WHERE creatorId = :creatorId LIMIT 1")
    fun getCreatorMetrics(creatorId: String): Flow<CreatorPerformance?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCreatorMetrics(metrics: CreatorPerformance)
}

@Dao
interface PodcastChannelDao {
    @Query("SELECT * FROM podcast_channels ORDER BY authorityScore DESC")
    fun getAllChannels(): Flow<List<PodcastChannel>>

    @Query("SELECT * FROM podcast_channels WHERE isSubscribed = 1")
    fun getSubscribedChannels(): Flow<List<PodcastChannel>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChannel(channel: PodcastChannel)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChannels(channels: List<PodcastChannel>)

    @Query("SELECT * FROM podcast_channels WHERE feedUrl = :feedUrl")
    suspend fun getChannelByUrl(feedUrl: String): PodcastChannel?

    @Query("UPDATE podcast_channels SET isSubscribed = :isSubscribed WHERE feedUrl = :feedUrl")
    suspend fun updateSubscriptionStatus(feedUrl: String, isSubscribed: Boolean)

    @Query("DELETE FROM podcast_channels WHERE feedUrl = :feedUrl")
    suspend fun deleteChannel(feedUrl: String)

    @Query("DELETE FROM podcast_channels WHERE feedUrl NOT IN (:validUrls) AND isSubscribed = 0")
    suspend fun deleteUnsubscribedChannelsNotIn(validUrls: List<String>)
}

@Dao
interface SmartFolderDao {
    @Query("SELECT * FROM smart_folders ORDER BY createdAt DESC")
    fun getAllFolders(): Flow<List<SmartFolder>>

    @Transaction
    @Query("SELECT * FROM smart_folders ORDER BY createdAt DESC")
    fun getAllFoldersWithPodcasts(): Flow<List<SmartFolderWithPodcasts>>

    @Transaction
    @Query("SELECT * FROM smart_folders WHERE id = :folderId")
    fun getFolderWithPodcasts(folderId: String): Flow<SmartFolderWithPodcasts?>

    @Query("SELECT * FROM smart_folder_podcast_cross_ref")
    fun getAllCrossRefs(): Flow<List<SmartFolderPodcastCrossRef>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: SmartFolder)

    @Delete
    suspend fun deleteFolder(folder: SmartFolder)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCrossRef(crossRef: SmartFolderPodcastCrossRef)

    @Delete
    suspend fun deleteCrossRef(crossRef: SmartFolderPodcastCrossRef)

    @Query("DELETE FROM smart_folder_podcast_cross_ref WHERE folderId = :folderId AND podcastFeedUrl = :feedUrl")
    suspend fun removePodcastFromFolder(folderId: String, feedUrl: String)
}
