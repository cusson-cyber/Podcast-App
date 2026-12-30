package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.core.player.ActiveEpisodeSnapshotDto
import com.example.data.database.PodcastEpisode
import com.example.ui.viewmodel.ListeningStatsCalculator
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal object UserStatsAndLibraryPrefsHelper {
    private val FOR_YOU_CATEGORY_ORDER_JSON_KEY = stringPreferencesKey("for_you_category_order_json")
    private val PLAYER_TOOLBAR_ORDER_JSON_KEY = stringPreferencesKey("player_toolbar_order_json")

    fun forYouCategoryOrderFlow(
        context: Context,
        json: Json = Json { ignoreUnknownKeys = true }
    ): Flow<List<String>> = context.dataStore.data.map { prefs ->
        runCatching {
            json.decodeFromString<List<String>>(prefs[FOR_YOU_CATEGORY_ORDER_JSON_KEY] ?: "[]")
        }.getOrDefault(emptyList())
    }

    suspend fun saveForYouCategoryOrder(
        context: Context,
        order: List<String>,
        json: Json = Json { ignoreUnknownKeys = true }
    ) {
        val clean = order.map { it.trim() }
            .filter { it.isNotBlank() && !it.equals("Todos", ignoreCase = true) }
            .distinct()
        context.dataStore.edit { prefs ->
            prefs[FOR_YOU_CATEGORY_ORDER_JSON_KEY] = json.encodeToString(clean)
        }
    }

    fun playerToolbarOrderFlow(
        context: Context,
        json: Json = Json { ignoreUnknownKeys = true }
    ): Flow<List<String>> = context.dataStore.data.map { prefs ->
        runCatching {
            json.decodeFromString<List<String>>(prefs[PLAYER_TOOLBAR_ORDER_JSON_KEY] ?: "[]")
        }.getOrDefault(emptyList())
    }

    suspend fun savePlayerToolbarOrder(
        context: Context,
        order: List<String>,
        json: Json = Json { ignoreUnknownKeys = true }
    ) {
        val clean = order.map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        context.dataStore.edit { prefs ->
            prefs[PLAYER_TOOLBAR_ORDER_JSON_KEY] = json.encodeToString(clean)
        }
    }

    suspend fun toggleStringInSet(
        context: Context,
        key: Preferences.Key<Set<String>>,
        item: String
    ) {
        val now = System.currentTimeMillis()
        context.dataStore.edit {
            val current = it[key] ?: emptySet()
            it[key] = if (current.contains(item)) current - item else current + item
            it[UserPreferencesRepository.LAST_UPDATED_KEY] = now
        }
    }

    suspend fun registerDislike(context: Context, showId: String) {
        context.dataStore.edit { prefs ->
            val counts = (prefs[UserPreferencesRepository.DISLIKED_SHOW_COUNTS_KEY] ?: emptySet())
                .associate { entry ->
                    val parts = entry.split(":")
                    parts[0] to (parts.getOrNull(1)?.toIntOrNull() ?: 0)
                }.toMutableMap()

            val newCount = (counts[showId] ?: 0) + 1
            counts[showId] = newCount

            prefs[UserPreferencesRepository.DISLIKED_SHOW_COUNTS_KEY] =
                counts.map { "${it.key}:${it.value}" }.toSet()

            if (newCount > 3) {
                val blacklisted = prefs[UserPreferencesRepository.BLACKLISTED_SHOW_IDS_KEY] ?: emptySet()
                prefs[UserPreferencesRepository.BLACKLISTED_SHOW_IDS_KEY] = blacklisted + showId
            }
        }
    }

    suspend fun recordListeningTime(
        context: Context,
        json: Json,
        seconds: Float,
        timestampMs: Long
    ) {
        if (seconds <= 0f) return
        val deltaMinutes = seconds / 60f
        val todayKey = ListeningStatsCalculator.dayKeyForTimestamp(timestampMs)
        val yesterdayKey = ListeningStatsCalculator.dayKeyForTimestamp(
            timestampMs - 24L * 60L * 60L * 1000L
        )

        context.dataStore.edit { prefs ->
            val currentTotal = prefs[UserPreferencesRepository.TOTAL_MINUTES_LISTENED_KEY] ?: 0f
            prefs[UserPreferencesRepository.TOTAL_MINUTES_LISTENED_KEY] = currentTotal + deltaMinutes

            val rawMap = prefs[UserPreferencesRepository.DAILY_LISTENING_MINUTES_JSON_KEY] ?: "{}"
            val currentMap = try {
                json.decodeFromString<Map<String, Float>>(rawMap).toMutableMap()
            } catch (_: Exception) {
                mutableMapOf()
            }
            currentMap[todayKey] = (currentMap[todayKey] ?: 0f) + deltaMinutes
            val trimmedMap = if (currentMap.size > 365) {
                currentMap.entries.sortedByDescending { it.key }.take(365).associate { it.key to it.value }
            } else {
                currentMap
            }
            prefs[UserPreferencesRepository.DAILY_LISTENING_MINUTES_JSON_KEY] = json.encodeToString(trimmedMap)

            val lastStreakMs = prefs[UserPreferencesRepository.LAST_STREAK_DATE_MS_KEY] ?: 0L
            val lastStreakKey = if (lastStreakMs > 0L) {
                ListeningStatsCalculator.dayKeyForTimestamp(lastStreakMs)
            } else ""
            if (lastStreakKey != todayKey) {
                val prevStreak = prefs[UserPreferencesRepository.STREAK_DAYS_KEY] ?: 0
                val nextStreak = if (lastStreakKey == yesterdayKey) (prevStreak + 1).coerceAtLeast(1) else 1
                prefs[UserPreferencesRepository.STREAK_DAYS_KEY] = nextStreak
                prefs[UserPreferencesRepository.LAST_STREAK_DATE_MS_KEY] = timestampMs
            }
        }
    }

    suspend fun mergeListeningStats(
        context: Context,
        json: Json,
        remoteTotalMinutes: Float,
        remoteDailyMinutes: Map<String, Float>
    ) {
        context.dataStore.edit { prefs ->
            val localTotal = prefs[UserPreferencesRepository.TOTAL_MINUTES_LISTENED_KEY] ?: 0f
            val rawMap = prefs[UserPreferencesRepository.DAILY_LISTENING_MINUTES_JSON_KEY] ?: "{}"
            val localMap = try {
                json.decodeFromString<Map<String, Float>>(rawMap).toMutableMap()
            } catch (_: Exception) {
                mutableMapOf()
            }
            remoteDailyMinutes.forEach { (dateKey, remoteMins) ->
                if (dateKey.isNotBlank() && remoteMins > 0f) {
                    localMap[dateKey] = maxOf(localMap[dateKey] ?: 0f, remoteMins)
                }
            }
            val trimmedMap = if (localMap.size > 365) {
                localMap.entries.sortedByDescending { it.key }.take(365).associate { it.key to it.value }
            } else {
                localMap
            }
            prefs[UserPreferencesRepository.DAILY_LISTENING_MINUTES_JSON_KEY] = json.encodeToString(trimmedMap)
            val mergedTotal = maxOf(localTotal, remoteTotalMinutes, trimmedMap.values.sum())
            prefs[UserPreferencesRepository.TOTAL_MINUTES_LISTENED_KEY] = mergedTotal
        }
    }

    suspend fun addToHistory(context: Context, json: Json, episodeId: String) {
        if (episodeId.isBlank()) return
        context.dataStore.edit { prefs ->
            val jsonStr = prefs[UserPreferencesRepository.HISTORY_EPISODE_IDS_JSON_KEY] ?: "[]"
            val current = try {
                json.decodeFromString<List<String>>(jsonStr).toMutableList()
            } catch (_: Exception) {
                mutableListOf()
            }
            current.remove(episodeId)
            current.add(0, episodeId)
            prefs[UserPreferencesRepository.HISTORY_EPISODE_IDS_JSON_KEY] = json.encodeToString(
                current.take(com.example.core.player.UpNextQueueStateHelper.MAX_PREVIOUS_SIZE)
            )
        }
    }

    suspend fun saveHistoryEpisodeSnapshot(context: Context, json: Json, episode: PodcastEpisode) {
        if (episode.id.isBlank()) return
        val snapshot = ActiveEpisodeSnapshotDto.fromEpisode(episode)
        context.dataStore.edit { prefs ->
            val raw = prefs[UserPreferencesRepository.HISTORY_SNAPSHOTS_JSON_KEY] ?: "{}"
            val current = try {
                json.decodeFromString<Map<String, ActiveEpisodeSnapshotDto>>(raw).toMutableMap()
            } catch (_: Exception) {
                mutableMapOf()
            }
            current[episode.id] = snapshot
            val maxItems = com.example.core.player.UpNextQueueStateHelper.MAX_PREVIOUS_SIZE
            if (current.size > maxItems) {
                val idsOrder = runCatching {
                    json.decodeFromString<List<String>>(prefs[UserPreferencesRepository.HISTORY_EPISODE_IDS_JSON_KEY] ?: "[]")
                }.getOrDefault(emptyList())
                val keepKeys = (listOf(episode.id) + idsOrder).distinct().take(maxItems).toSet()
                current.keys.retainAll(keepKeys)
            }
            prefs[UserPreferencesRepository.HISTORY_SNAPSHOTS_JSON_KEY] = json.encodeToString(current)
        }
    }

    suspend fun getHistorySnapshots(
        context: Context,
        json: Json
    ): Map<String, ActiveEpisodeSnapshotDto> {
        val raw = context.dataStore.data
            .map { it[UserPreferencesRepository.HISTORY_SNAPSHOTS_JSON_KEY] }
            .firstOrNull()
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            json.decodeFromString<Map<String, ActiveEpisodeSnapshotDto>>(raw)
        } catch (_: Exception) {
            emptyMap()
        }
    }

    suspend fun createFolder(
        context: Context,
        json: Json,
        currentFolders: List<com.example.data.database.CollectionFolder>,
        name: String
    ) {
        val updated = currentFolders + com.example.data.database.CollectionFolder(
            id = System.currentTimeMillis().toString(),
            name = name,
            feedUrls = emptySet()
        )
        context.dataStore.edit {
            it[UserPreferencesRepository.COLLECTION_FOLDERS_JSON_KEY] = json.encodeToString(updated)
        }
    }

    suspend fun updateFolderFeed(
        context: Context,
        json: Json,
        currentFolders: List<com.example.data.database.CollectionFolder>,
        folderId: String,
        feedUrl: String,
        add: Boolean
    ) {
        val updated = currentFolders.map { folder ->
            if (folder.id == folderId) {
                folder.copy(feedUrls = if (add) folder.feedUrls + feedUrl else folder.feedUrls - feedUrl)
            } else {
                folder
            }
        }
        context.dataStore.edit {
            it[UserPreferencesRepository.COLLECTION_FOLDERS_JSON_KEY] = json.encodeToString(updated)
        }
    }

    suspend fun updateDownloadSet(
        context: Context,
        updateTimestamp: Boolean = true,
        transform: (Set<String>) -> Set<String>
    ) {
        val now = System.currentTimeMillis()
        context.dataStore.edit {
            val current = it[UserPreferencesRepository.DOWNLOADED_EPISODE_IDS_KEY] ?: emptySet()
            it[UserPreferencesRepository.DOWNLOADED_EPISODE_IDS_KEY] = transform(current)
            if (updateTimestamp) it[UserPreferencesRepository.LAST_UPDATED_KEY] = now
        }
    }
}
