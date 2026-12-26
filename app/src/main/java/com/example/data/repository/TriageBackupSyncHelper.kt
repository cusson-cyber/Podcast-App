package com.example.data.repository

import com.example.data.database.AppDatabase
import com.example.data.database.EpisodeTriageState
import com.example.data.database.NewEpisodeRouting
import com.example.data.database.PodcastPlaybackProfileEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

internal object TriageBackupSyncHelper {
    suspend fun collectArchivedIds(db: AppDatabase): List<String> = try {
        db.episodeDao().observeArchivedEpisodeIds().first().distinct().take(2000)
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Exception) {
        emptyList()
    }

    suspend fun collectChannelRoutingRules(db: AppDatabase): Map<String, String> = try {
        db.podcastPlaybackProfileDao().observeAll().first()
            .filter { it.feedUrl.isNotBlank() }
            .associate { profile ->
                profile.feedUrl to NewEpisodeRouting.fromStorage(profile.newEpisodeRouting).storageValue
            }
    } catch (ce: CancellationException) {
        throw ce
    } catch (_: Exception) {
        emptyMap()
    }

    suspend fun restoreTriageAndRouting(db: AppDatabase, backup: PodcastBackup) {
        try {
            val archivedIds = backup.archivedEpisodeIds.filter { it.isNotBlank() }.distinct()
            if (archivedIds.isNotEmpty()) {
                val now = System.currentTimeMillis()
                archivedIds.chunked(250).forEach { chunk ->
                    db.episodeDao().updateTriageStatesBulk(
                        ids = chunk,
                        state = EpisodeTriageState.ARCHIVED.storageValue,
                        timestampMs = now
                    )
                }
            }
            val rules = backup.channelRoutingRules
            if (rules.isNotEmpty()) {
                val profileDao = db.podcastPlaybackProfileDao()
                val now = System.currentTimeMillis()
                rules.forEach { (feedUrl, rawRouting) ->
                    if (feedUrl.isBlank()) return@forEach
                    val normalized = NewEpisodeRouting.fromStorage(rawRouting).storageValue
                    val existing = profileDao.getByFeedUrl(feedUrl)
                    if (existing == null) {
                        profileDao.upsert(
                            PodcastPlaybackProfileEntity(
                                feedUrl = feedUrl,
                                newEpisodeRouting = normalized,
                                updatedAtMs = now
                            )
                        )
                    } else if (existing.newEpisodeRouting != normalized) {
                        profileDao.upsert(
                            existing.copy(
                                newEpisodeRouting = normalized,
                                updatedAtMs = maxOf(existing.updatedAtMs, now)
                            )
                        )
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            // Non-fatal backup merge step
        }
    }
}
