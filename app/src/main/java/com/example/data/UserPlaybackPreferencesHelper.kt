package com.example.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.datastore.preferences.core.edit
import com.example.core.player.ActiveEpisodeSnapshotDto
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

internal object UserPlaybackPreferencesHelper {

    fun getOrCreateDeviceIdSync(fastPrefs: SharedPreferences): String {
        val existing = fastPrefs.getString("device_id", null)
        if (!existing.isNullOrBlank()) return existing
        val generated = "dev_${UUID.randomUUID()}"
        fastPrefs.edit().putString("device_id", generated).apply()
        return generated
    }

    suspend fun getOrCreateDeviceId(context: Context, fastPrefs: SharedPreferences): String {
        val cached = context.dataStore.data.map { it[UserPreferencesRepository.DEVICE_ID_KEY] }.firstOrNull()
        if (!cached.isNullOrBlank()) {
            if (fastPrefs.getString("device_id", null).isNullOrBlank()) {
                fastPrefs.edit().putString("device_id", cached).apply()
            }
            return cached
        }
        val id = getOrCreateDeviceIdSync(fastPrefs)
        context.dataStore.edit { it[UserPreferencesRepository.DEVICE_ID_KEY] = id }
        return id
    }

    fun getDeviceName(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        if (model.isBlank()) return "outro dispositivo"
        return if (manufacturer.isNotBlank() && !model.startsWith(manufacturer, ignoreCase = true)) {
            "${manufacturer.replaceFirstChar { it.uppercase() }} $model"
        } else {
            model
        }.take(80)
    }

    suspend fun getLastPlaybackState(
        context: Context,
        fastPrefs: SharedPreferences
    ): Pair<String?, Long?>? {
        val ds = context.dataStore.data.map {
            val id = it[UserPreferencesRepository.LAST_EPISODE_ID_KEY]
            val pos = it[UserPreferencesRepository.PLAYBACK_POSITION_KEY]
            if (id != null) Pair(id, pos) else null
        }.firstOrNull()
        if (ds != null) return ds
        val fastId = runCatching { fastPrefs.getString("last_episode_id", null) }.getOrNull()
        val fastPos = runCatching { fastPrefs.getLong("playback_position", 0L) }.getOrNull()
        return if (!fastId.isNullOrBlank()) Pair(fastId, fastPos) else null
    }

    suspend fun getLastActiveEpisodeSnapshot(
        context: Context,
        fastPrefs: SharedPreferences,
        json: Json
    ): ActiveEpisodeSnapshotDto? {
        val raw = context.dataStore.data
            .map { it[UserPreferencesRepository.LAST_ACTIVE_EPISODE_SNAPSHOT_JSON_KEY] }
            .firstOrNull()
            ?: runCatching { fastPrefs.getString("last_active_episode_snapshot_json", null) }.getOrNull()
        if (raw.isNullOrBlank()) return null
        return try {
            json.decodeFromString<ActiveEpisodeSnapshotDto>(raw)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun savePlaybackState(
        context: Context,
        fastPrefs: SharedPreferences,
        json: Json,
        episodeId: String,
        positionMs: Long,
        updatedAtMs: Long,
        updateLastUpdated: Boolean,
        snapshot: ActiveEpisodeSnapshotDto?
    ) {
        val localDeviceId = getOrCreateDeviceId(context, fastPrefs)
        val localDeviceName = getDeviceName()
        val safePos = positionMs.coerceAtLeast(0L)
        val encodedSnapshot = snapshot?.let { runCatching { json.encodeToString(it) }.getOrNull() }
        runCatching {
            fastPrefs.edit().apply {
                putString("last_episode_id", episodeId)
                putLong("playback_position", safePos)
                if (encodedSnapshot != null) {
                    putString("last_active_episode_snapshot_json", encodedSnapshot)
                }
            }.apply()
        }
        context.dataStore.edit {
            it[UserPreferencesRepository.LAST_EPISODE_ID_KEY] = episodeId
            it[UserPreferencesRepository.PLAYBACK_POSITION_KEY] = safePos
            it[UserPreferencesRepository.ACTIVE_PLAYBACK_UPDATED_AT_KEY] = updatedAtMs
            it[UserPreferencesRepository.LAST_PLAYBACK_DEVICE_ID_KEY] = localDeviceId
            it[UserPreferencesRepository.LAST_PLAYBACK_DEVICE_NAME_KEY] = localDeviceName
            if (encodedSnapshot != null) {
                it[UserPreferencesRepository.LAST_ACTIVE_EPISODE_SNAPSHOT_JSON_KEY] = encodedSnapshot
            }
            if (updateLastUpdated) {
                it[UserPreferencesRepository.LAST_UPDATED_KEY] = updatedAtMs
            }
        }
    }

    suspend fun saveRestoredPlaybackState(
        context: Context,
        json: Json,
        episodeId: String,
        positionMs: Long,
        updatedAtMs: Long,
        sourceDeviceId: String?,
        sourceDeviceName: String?,
        snapshot: ActiveEpisodeSnapshotDto?
    ) {
        context.dataStore.edit {
            it[UserPreferencesRepository.LAST_EPISODE_ID_KEY] = episodeId
            it[UserPreferencesRepository.PLAYBACK_POSITION_KEY] = positionMs.coerceAtLeast(0L)
            it[UserPreferencesRepository.ACTIVE_PLAYBACK_UPDATED_AT_KEY] = updatedAtMs
            if (!sourceDeviceId.isNullOrBlank()) {
                it[UserPreferencesRepository.LAST_PLAYBACK_DEVICE_ID_KEY] = sourceDeviceId
            }
            if (!sourceDeviceName.isNullOrBlank()) {
                it[UserPreferencesRepository.LAST_PLAYBACK_DEVICE_NAME_KEY] = sourceDeviceName
            }
            if (snapshot != null) {
                it[UserPreferencesRepository.LAST_ACTIVE_EPISODE_SNAPSHOT_JSON_KEY] = json.encodeToString(snapshot)
            }
        }
    }

    suspend fun updateQueue(context: Context, fastPrefs: SharedPreferences, queue: List<String>) {
        val joined = queue.joinToString(",")
        runCatching { fastPrefs.edit().putString("playback_queue", joined).apply() }
        context.dataStore.edit { it[UserPreferencesRepository.QUEUE_KEY] = joined }
    }

    suspend fun getQueueSnapshots(
        context: Context,
        fastPrefs: SharedPreferences,
        json: Json
    ): Map<String, ActiveEpisodeSnapshotDto> {
        val raw = context.dataStore.data
            .map { it[UserPreferencesRepository.QUEUE_SNAPSHOTS_JSON_KEY] }
            .firstOrNull()
            ?: runCatching { fastPrefs.getString("queue_episode_snapshots_json", null) }.getOrNull()
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            json.decodeFromString<Map<String, ActiveEpisodeSnapshotDto>>(raw)
        } catch (_: Exception) {
            emptyMap()
        }
    }

    suspend fun saveQueueSnapshots(
        context: Context,
        fastPrefs: SharedPreferences,
        json: Json,
        snapshots: Map<String, ActiveEpisodeSnapshotDto>
    ) {
        val encoded = json.encodeToString(snapshots)
        runCatching { fastPrefs.edit().putString("queue_episode_snapshots_json", encoded).apply() }
        context.dataStore.edit {
            it[UserPreferencesRepository.QUEUE_SNAPSHOTS_JSON_KEY] = encoded
        }
    }

    suspend fun saveInterruptedState(
        context: Context,
        fastPrefs: SharedPreferences,
        json: Json,
        snapshot: ActiveEpisodeSnapshotDto?,
        positionMs: Long
    ) {
        val encoded = snapshot?.let { runCatching { json.encodeToString(it) }.getOrNull() }
        val safePos = positionMs.coerceAtLeast(0L)
        runCatching {
            fastPrefs.edit().apply {
                if (encoded != null) {
                    putString("interrupted_episode_snapshot_json", encoded)
                    putLong("interrupted_position_ms", safePos)
                } else {
                    remove("interrupted_episode_snapshot_json")
                    remove("interrupted_position_ms")
                }
            }.apply()
        }
        context.dataStore.edit {
            if (encoded != null) {
                it[UserPreferencesRepository.INTERRUPTED_EPISODE_SNAPSHOT_JSON_KEY] = encoded
                it[UserPreferencesRepository.INTERRUPTED_POSITION_MS_KEY] = safePos
            } else {
                it.remove(UserPreferencesRepository.INTERRUPTED_EPISODE_SNAPSHOT_JSON_KEY)
                it.remove(UserPreferencesRepository.INTERRUPTED_POSITION_MS_KEY)
            }
        }
    }

    suspend fun getInterruptedState(
        context: Context,
        fastPrefs: SharedPreferences,
        json: Json
    ): Pair<ActiveEpisodeSnapshotDto, Long>? {
        val prefs = context.dataStore.data.firstOrNull()
        val raw = prefs?.get(UserPreferencesRepository.INTERRUPTED_EPISODE_SNAPSHOT_JSON_KEY)
            ?: runCatching { fastPrefs.getString("interrupted_episode_snapshot_json", null) }.getOrNull()
        if (raw.isNullOrBlank()) return null
        val pos = prefs?.get(UserPreferencesRepository.INTERRUPTED_POSITION_MS_KEY)
            ?: runCatching { fastPrefs.getLong("interrupted_position_ms", 0L) }.getOrDefault(0L)
        return runCatching {
            json.decodeFromString<ActiveEpisodeSnapshotDto>(raw) to pos
        }.getOrNull()
    }

    suspend fun savePendingReturnState(
        context: Context,
        fastPrefs: SharedPreferences,
        json: Json,
        snapshot: ActiveEpisodeSnapshotDto?,
        positionMs: Long
    ) {
        val encoded = snapshot?.let { runCatching { json.encodeToString(it) }.getOrNull() }
        val safePos = positionMs.coerceAtLeast(0L)
        runCatching {
            fastPrefs.edit().apply {
                if (encoded != null) {
                    putString("pending_return_snapshot_json", encoded)
                    putLong("pending_return_position_ms", safePos)
                } else {
                    remove("pending_return_snapshot_json")
                    remove("pending_return_position_ms")
                }
            }.apply()
        }
        context.dataStore.edit {
            if (encoded != null) {
                it[UserPreferencesRepository.PENDING_RETURN_SNAPSHOT_JSON_KEY] = encoded
                it[UserPreferencesRepository.PENDING_RETURN_POSITION_MS_KEY] = safePos
            } else {
                it.remove(UserPreferencesRepository.PENDING_RETURN_SNAPSHOT_JSON_KEY)
                it.remove(UserPreferencesRepository.PENDING_RETURN_POSITION_MS_KEY)
            }
        }
    }

    suspend fun getPendingReturnState(
        context: Context,
        fastPrefs: SharedPreferences,
        json: Json
    ): Pair<ActiveEpisodeSnapshotDto, Long>? {
        val prefs = context.dataStore.data.firstOrNull()
        val raw = prefs?.get(UserPreferencesRepository.PENDING_RETURN_SNAPSHOT_JSON_KEY)
            ?: runCatching { fastPrefs.getString("pending_return_snapshot_json", null) }.getOrNull()
        if (raw.isNullOrBlank()) return null
        val pos = prefs?.get(UserPreferencesRepository.PENDING_RETURN_POSITION_MS_KEY)
            ?: runCatching { fastPrefs.getLong("pending_return_position_ms", 0L) }.getOrDefault(0L)
        return runCatching {
            json.decodeFromString<ActiveEpisodeSnapshotDto>(raw) to pos
        }.getOrNull()
    }
}
