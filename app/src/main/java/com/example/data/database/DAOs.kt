package com.example.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface EpisodeDao {
    @Query("SELECT * FROM podcast_episodes")
    fun getAllEpisodes(): Flow<List<PodcastEpisode>>

    @Query("SELECT * FROM podcast_episodes WHERE id = :id")
    suspend fun getEpisodeById(id: String): PodcastEpisode?

    @Query("SELECT * FROM podcast_episodes WHERE topic = :topic")
    fun getEpisodesByTopic(topic: String): Flow<List<PodcastEpisode>>

    @Query("SELECT * FROM podcast_episodes WHERE isSavedForOffline = 1 OR isDownloaded = 1")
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

    @Query("UPDATE podcast_episodes SET playbackPositionMs = :position WHERE id = :id")
    suspend fun updatePlaybackPosition(id: String, position: Long)

    @Query("SELECT playbackPositionMs FROM podcast_episodes WHERE id = :id")
    suspend fun getPlaybackPosition(id: String): Long?

    @Query("UPDATE podcast_episodes SET isSavedForOffline = 0, isDownloaded = 0")
    suspend fun clearAllOfflineEpisodes()

    @Query("DELETE FROM podcast_episodes WHERE id IN ('real_astro_680', 'real_scifri_mammals', 'real_ted_ai_medicine', 'real_nasa_curious', 'news_bbc_climate', 'news_tech_graphene', 'news_g1_assunto', 'show_huberman_sleep', 'show_veritasium_paradox') OR id NOT LIKE 'real_br_%' AND id NOT LIKE 'yt_%'")
    suspend fun deleteOldMockEpisodes()

    @Delete
    suspend fun deleteEpisode(episode: PodcastEpisode)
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
    @Query("SELECT * FROM podcast_channels")
    fun getAllSubscribedChannels(): Flow<List<PodcastChannel>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun subscribeChannel(channel: PodcastChannel)

    @Query("DELETE FROM podcast_channels WHERE feedUrl = :feedUrl")
    suspend fun unsubscribeChannel(feedUrl: String)
}
