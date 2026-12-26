package com.example.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface EpisodeAiCacheDao {
    @Query("SELECT * FROM episode_ai_cache WHERE episodeId = :episodeId LIMIT 1")
    suspend fun getByEpisodeId(episodeId: String): EpisodeAiCacheEntity?

    @Query("SELECT * FROM episode_ai_cache WHERE episodeId = :episodeId LIMIT 1")
    fun observeByEpisodeId(episodeId: String): Flow<EpisodeAiCacheEntity?>

    @Query("SELECT * FROM episode_ai_cache WHERE transcriptText != '' ORDER BY updatedAtMs DESC LIMIT 200")
    fun observeAllWithTranscripts(): Flow<List<EpisodeAiCacheEntity>>

    @Query("SELECT * FROM episode_ai_cache WHERE transcriptText != '' ORDER BY updatedAtMs DESC LIMIT 200")
    suspend fun getAllWithTranscriptsSync(): List<EpisodeAiCacheEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EpisodeAiCacheEntity)

    @Query("DELETE FROM episode_ai_cache WHERE expiresAtMs > 0 AND expiresAtMs <= :nowMs AND qaHistoryJson = ''")
    suspend fun deleteExpiredWithoutQa(nowMs: Long = System.currentTimeMillis())
}

@Dao
interface PodcastPlaybackProfileDao {
    @Query("SELECT * FROM podcast_playback_profiles WHERE feedUrl = :feedUrl LIMIT 1")
    suspend fun getByFeedUrl(feedUrl: String): PodcastPlaybackProfileEntity?

    @Query("SELECT * FROM podcast_playback_profiles ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<PodcastPlaybackProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: PodcastPlaybackProfileEntity)

    @Query("DELETE FROM podcast_playback_profiles WHERE feedUrl = :feedUrl")
    suspend fun deleteByFeedUrl(feedUrl: String)
}
