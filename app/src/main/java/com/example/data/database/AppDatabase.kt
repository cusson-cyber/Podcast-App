package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PodcastEpisode::class,
        Playlist::class,
        UserStats::class,
        CreatorPerformance::class,
        PodcastChannel::class,
        PodcastEntity::class,
        EpisodeEntity::class,
        SearchHistoryEntity::class,
        SmartFolder::class,
        SmartFolderPodcastCrossRef::class,
        ManualPlaylist::class,
        PlaylistEpisodeCrossRef::class,
        MagicMixPlaylist::class,
        MagicMixEpisodeCrossRef::class,
        CuratedFeedEntity::class,
        RadioStationEntity::class,
        ScheduledRecordingEntity::class,
        EpisodeAiCacheEntity::class,
        PodcastPlaybackProfileEntity::class
    ],
    version = 24,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun curatedFeedDao(): CuratedFeedDao
    abstract fun radioDao(): RadioDao
    abstract fun episodeDao(): EpisodeDao
    abstract fun episodeEntityDao(): EpisodeEntityDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun manualPlaylistDao(): ManualPlaylistDao
    abstract fun magicMixDao(): MagicMixDao
    abstract fun userStatsDao(): UserStatsDao
    abstract fun creatorPerformanceDao(): CreatorPerformanceDao
    abstract fun podcastChannelDao(): PodcastChannelDao
    abstract fun podcastDao(): PodcastDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun smartFolderDao(): SmartFolderDao
    abstract fun episodeAiCacheDao(): EpisodeAiCacheDao
    abstract fun podcastPlaybackProfileDao(): PodcastPlaybackProfileDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_18_19 = object : androidx.room.migration.Migration(18, 19) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE podcast_episodes ADD COLUMN transcriptUrl TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_19_20 = object : androidx.room.migration.Migration(19, 20) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE podcast_episodes ADD COLUMN chaptersUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE podcast_episodes ADD COLUMN chaptersJson TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_20_21 = object : androidx.room.migration.Migration(20, 21) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE smart_folders ADD COLUMN ruleJson TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS episode_ai_cache (
                        episodeId TEXT NOT NULL PRIMARY KEY,
                        transcriptText TEXT NOT NULL DEFAULT '',
                        transcriptInsight TEXT NOT NULL DEFAULT '',
                        qaHistoryJson TEXT NOT NULL DEFAULT '',
                        updatedAtMs INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS podcast_playback_profiles (
                        feedUrl TEXT NOT NULL PRIMARY KEY,
                        playbackSpeed REAL NOT NULL DEFAULT 1.0,
                        skipIntroMs INTEGER NOT NULL DEFAULT 0,
                        skipOutroMs INTEGER NOT NULL DEFAULT 0,
                        updatedAtMs INTEGER NOT NULL DEFAULT 0
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_21_22 = object : androidx.room.migration.Migration(21, 22) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE episode_ai_cache ADD COLUMN audioUrlFingerprint TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE episode_ai_cache ADD COLUMN feedHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE episode_ai_cache ADD COLUMN transcriptJson TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE episode_ai_cache ADD COLUMN transcriptSource TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE episode_ai_cache ADD COLUMN transcriptLanguage TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE episode_ai_cache ADD COLUMN summaryJson TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE episode_ai_cache ADD COLUMN status TEXT NOT NULL DEFAULT 'IDLE'")
                db.execSQL("ALTER TABLE episode_ai_cache ADD COLUMN errorMessage TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE episode_ai_cache ADD COLUMN expiresAtMs INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_22_23 = object : androidx.room.migration.Migration(22, 23) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE podcast_episodes ADD COLUMN triageState TEXT NOT NULL DEFAULT 'NONE'")
                db.execSQL("ALTER TABLE podcast_episodes ADD COLUMN triagedAtMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE podcast_playback_profiles ADD COLUMN newEpisodeRouting TEXT NOT NULL DEFAULT 'INBOX'")
                db.execSQL("ALTER TABLE podcast_playback_profiles ADD COLUMN autoArchiveOnComplete INTEGER NOT NULL DEFAULT 0")
            }
        }

        private val MIGRATION_23_24 = object : androidx.room.migration.Migration(23, 24) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE curated_feeds ADD COLUMN region TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "castflow_database"
                )
                .addMigrations(MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
