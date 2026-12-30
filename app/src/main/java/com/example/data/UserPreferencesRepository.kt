package com.example.data

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.player.ActiveEpisodeSnapshotDto
import com.example.data.database.Bookmark
import com.example.data.database.BookmarkHelper
import com.example.data.database.CollectionFolder
import com.example.data.database.PodcastEpisode
import com.example.feature.foryou.UserBehaviorProfile
import com.example.ui.theme.AppTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val Context.dataStore by preferencesDataStore(name = "user_preferences")

class UserPreferencesRepository(internal val context: Context) {
    private val TAG = "Persistence"

    companion object {
        val THEME_KEY = stringPreferencesKey("theme")
        val LAST_TAB_KEY = stringPreferencesKey("last_tab")
        val LAST_EPISODE_ID_KEY = stringPreferencesKey("last_episode_id")
        val PLAYBACK_POSITION_KEY = longPreferencesKey("playback_position")
        val PLAYBACK_SPEED_KEY = floatPreferencesKey("playback_speed")
        val SKIP_SILENCE_KEY = booleanPreferencesKey("skip_silence")
        val LAST_UPDATED_KEY = longPreferencesKey("last_updated")
        val LIKED_EPISODE_IDS_KEY = stringSetPreferencesKey("liked_episode_ids")
        val SAVED_EPISODE_IDS_KEY = stringSetPreferencesKey("saved_episode_ids")
        val BLACKLISTED_SHOW_IDS_KEY = stringSetPreferencesKey("blacklisted_show_ids")
        val DISLIKED_SHOW_COUNTS_KEY = stringSetPreferencesKey("disliked_show_counts")
        val QUEUE_KEY = stringPreferencesKey("playback_queue")
        val PREVIOUS_QUEUE_KEY = stringPreferencesKey("previous_playback_queue")
        val QUEUE_SNAPSHOTS_JSON_KEY = stringPreferencesKey("queue_episode_snapshots_json")
        val SELECTED_TOPIC_KEY = stringPreferencesKey("selected_topic")
        val FOR_YOU_SELECTED_CATEGORY_KEY = stringPreferencesKey("for_you_selected_category")
        val SKIP_INTRO_MS_KEY = longPreferencesKey("skip_intro_ms")
        val SKIP_OUTRO_MS_KEY = longPreferencesKey("skip_outro_ms")
        val AUTO_PLAY_NEXT_KEY = booleanPreferencesKey("auto_play_next")
        val COMPLETED_EPISODE_IDS_KEY = stringSetPreferencesKey("completed_episode_ids")
        val DOWNLOADED_EPISODE_IDS_KEY = stringSetPreferencesKey("downloaded_episode_ids")
        val FOLLOWED_CREATOR_IDS_KEY = stringSetPreferencesKey("followed_creator_ids")
        val SHARED_EPISODE_IDS_KEY = stringSetPreferencesKey("shared_episode_ids")
        val LIKED_SHOW_IDS_KEY = stringSetPreferencesKey("liked_show_ids")
        val TOTAL_MINUTES_LISTENED_KEY = floatPreferencesKey("total_minutes_listened")
        val BOOKMARKS_JSON_KEY = stringPreferencesKey("bookmarks_json")
        val USER_BEHAVIOR_PROFILE_JSON_KEY = stringPreferencesKey("user_behavior_profile_json")
        val STREAK_DAYS_KEY = intPreferencesKey("streak_days")
        val LAST_STREAK_DATE_MS_KEY = longPreferencesKey("streak_last_date")
        val PODCASTS_LAYOUT_MODE_KEY = stringPreferencesKey("podcasts_layout_mode")
        val PODCASTS_CUSTOM_ORDER_JSON_KEY = stringPreferencesKey("podcasts_custom_order_json")
        val PODCASTS_SORT_ORDER_KEY = stringPreferencesKey("podcasts_sort_order")
        val COLLECTION_FOLDERS_JSON_KEY = stringPreferencesKey("collection_folders_json")
        val HISTORY_EPISODE_IDS_JSON_KEY = stringPreferencesKey("history_episode_ids_json")
        val HISTORY_SNAPSHOTS_JSON_KEY = stringPreferencesKey("history_episode_snapshots_json")
        val HAS_CLEANED_DEFAULTS_KEY = booleanPreferencesKey("has_cleaned_defaults")
        val HAS_PERFORMED_SUBSCRIBED_FIX_V3 = booleanPreferencesKey("has_performed_subscribed_fix_v3")
        val DATA_SAVER_ENABLED_KEY = booleanPreferencesKey("data_saver_enabled")
        val DOWNLOAD_WIFI_ONLY_KEY = booleanPreferencesKey("download_wifi_only")
        val DAILY_LISTENING_MINUTES_JSON_KEY = stringPreferencesKey("daily_listening_minutes_json")
        val AUTO_DOWNLOAD_SUBSCRIBED_KEY = booleanPreferencesKey("auto_download_subscribed")
        val MAX_DOWNLOADS_PER_CHANNEL_KEY = intPreferencesKey("max_downloads_per_channel")
        val AUTO_DELETE_COMPLETED_DOWNLOADS_KEY = booleanPreferencesKey("auto_delete_completed_downloads")
        val STORAGE_LIMIT_MB_KEY = intPreferencesKey("storage_limit_mb")
        val DEVICE_ID_KEY = stringPreferencesKey("device_id")
        val ACTIVE_PLAYBACK_UPDATED_AT_KEY = longPreferencesKey("active_playback_updated_at")
        val LAST_PLAYBACK_DEVICE_ID_KEY = stringPreferencesKey("last_playback_device_id")
        val LAST_PLAYBACK_DEVICE_NAME_KEY = stringPreferencesKey("last_playback_device_name")
        val LAST_ACTIVE_EPISODE_SNAPSHOT_JSON_KEY = stringPreferencesKey("last_active_episode_snapshot_json")
        val INTERRUPTED_EPISODE_SNAPSHOT_JSON_KEY = stringPreferencesKey("interrupted_episode_snapshot_json")
        val INTERRUPTED_POSITION_MS_KEY = longPreferencesKey("interrupted_position_ms")
        val PENDING_RETURN_SNAPSHOT_JSON_KEY = stringPreferencesKey("pending_return_snapshot_json")
        val PENDING_RETURN_POSITION_MS_KEY = longPreferencesKey("pending_return_position_ms")
        val DISMISSED_HANDOFF_SIGNATURE_KEY = stringPreferencesKey("dismissed_handoff_signature")
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val fastPrefs by lazy {
        context.getSharedPreferences("user_preferences_fast", Context.MODE_PRIVATE)
    }

    val collectionFoldersFlow: Flow<List<CollectionFolder>> = context.dataStore.data.map {
        runCatching { json.decodeFromString<List<CollectionFolder>>(it[COLLECTION_FOLDERS_JSON_KEY] ?: "[]") }
            .getOrDefault(emptyList())
    }

    suspend fun updateCollectionFolders(folders: List<CollectionFolder>) {
        context.dataStore.edit { it[COLLECTION_FOLDERS_JSON_KEY] = json.encodeToString(folders) }
    }

    suspend fun createFolder(name: String) =
        UserStatsAndLibraryPrefsHelper.createFolder(context, json, collectionFoldersFlow.first(), name)

    suspend fun deleteFolder(folderId: String) =
        updateCollectionFolders(collectionFoldersFlow.first().filterNot { it.id == folderId })

    suspend fun addFeedToFolder(folderId: String, feedUrl: String) =
        UserStatsAndLibraryPrefsHelper.updateFolderFeed(context, json, collectionFoldersFlow.first(), folderId, feedUrl, add = true)

    suspend fun removeFeedFromFolder(folderId: String, feedUrl: String) =
        UserStatsAndLibraryPrefsHelper.updateFolderFeed(context, json, collectionFoldersFlow.first(), folderId, feedUrl, add = false)

    val likedShowIdsFlow: Flow<Set<String>> = context.dataStore.data.map { it[LIKED_SHOW_IDS_KEY] ?: emptySet() }

    suspend fun updateLikedShows(showIds: Set<String>) {
        context.dataStore.edit { it[LIKED_SHOW_IDS_KEY] = showIds }
    }

    suspend fun toggleLikedShow(showId: String) =
        UserStatsAndLibraryPrefsHelper.toggleStringInSet(context, LIKED_SHOW_IDS_KEY, showId)

    val bookmarksFlow: Flow<List<Bookmark>> = context.dataStore.data.map {
        runCatching { json.decodeFromString<List<Bookmark>>(it[BOOKMARKS_JSON_KEY] ?: "[]") }
            .getOrDefault(emptyList())
    }

    val playbackSpeedFlow: Flow<Float> = context.dataStore.data.map { it[PLAYBACK_SPEED_KEY] ?: 1.0f }
    val queueFlow: Flow<List<String>> = context.dataStore.data.map { it[QUEUE_KEY]?.split(",")?.filter { id -> id.isNotEmpty() } ?: emptyList() }
    val previousQueueFlow: Flow<List<String>> = context.dataStore.data.map { it[PREVIOUS_QUEUE_KEY]?.split(",")?.filter { id -> id.isNotEmpty() }?.distinct()?.take(com.example.core.player.UpNextQueueStateHelper.MAX_PREVIOUS_SIZE) ?: emptyList() }
    val selectedTopicFlow: Flow<String?> = context.dataStore.data.map { it[SELECTED_TOPIC_KEY] }
    val forYouSelectedCategoryFlow: Flow<String?> = context.dataStore.data.map { it[FOR_YOU_SELECTED_CATEGORY_KEY] }
    val skipIntroMsFlow: Flow<Long> = context.dataStore.data.map { it[SKIP_INTRO_MS_KEY] ?: 0L }
    val skipOutroMsFlow: Flow<Long> = context.dataStore.data.map { it[SKIP_OUTRO_MS_KEY] ?: 0L }
    val autoPlayNextFlow: Flow<Boolean> = context.dataStore.data.map { it[AUTO_PLAY_NEXT_KEY] ?: true }
    val completedEpisodeIdsFlow: Flow<Set<String>> = context.dataStore.data.map { it[COMPLETED_EPISODE_IDS_KEY] ?: emptySet() }
    val downloadedEpisodeIdsFlow: Flow<Set<String>> = context.dataStore.data.map { it[DOWNLOADED_EPISODE_IDS_KEY] ?: emptySet() }
    val followedCreatorIdsFlow: Flow<Set<String>> = context.dataStore.data.map { it[FOLLOWED_CREATOR_IDS_KEY] ?: emptySet() }
    val sharedEpisodeIdsFlow: Flow<Set<String>> = context.dataStore.data.map { it[SHARED_EPISODE_IDS_KEY] ?: emptySet() }
    val totalMinutesListenedFlow: Flow<Float> = context.dataStore.data.map { it[TOTAL_MINUTES_LISTENED_KEY] ?: 0f }
    val streakDaysFlow: Flow<Int> = context.dataStore.data.map { it[STREAK_DAYS_KEY] ?: 0 }
    val lastStreakDateMsFlow: Flow<Long> = context.dataStore.data.map { it[LAST_STREAK_DATE_MS_KEY] ?: 0L }
    val podcastsLayoutModeFlow: Flow<String> = context.dataStore.data.map { it[PODCASTS_LAYOUT_MODE_KEY] ?: "grid_small" }
    val podcastsCustomOrderFlow: Flow<List<String>> = context.dataStore.data.map {
        runCatching { json.decodeFromString<List<String>>(it[PODCASTS_CUSTOM_ORDER_JSON_KEY] ?: "[]") }
            .getOrDefault(emptyList())
    }
    val podcastsSortOrderFlow: Flow<String> = context.dataStore.data.map { it[PODCASTS_SORT_ORDER_KEY] ?: "custom" }

    val queueSnapshotsFlow: Flow<Map<String, ActiveEpisodeSnapshotDto>> = context.dataStore.data.map { prefs ->
        val raw = prefs[QUEUE_SNAPSHOTS_JSON_KEY]
        if (raw.isNullOrBlank()) emptyMap()
        else runCatching { json.decodeFromString<Map<String, ActiveEpisodeSnapshotDto>>(raw) }.getOrDefault(emptyMap())
    }

    val historySnapshotsFlow: Flow<Map<String, ActiveEpisodeSnapshotDto>> = context.dataStore.data.map { prefs ->
        val raw = prefs[HISTORY_SNAPSHOTS_JSON_KEY]
        if (raw.isNullOrBlank()) emptyMap()
        else runCatching { json.decodeFromString<Map<String, ActiveEpisodeSnapshotDto>>(raw) }.getOrDefault(emptyMap())
    }

    val lastPlaybackStateFlow: Flow<Triple<String, Long, ActiveEpisodeSnapshotDto?>?> = context.dataStore.data.map { prefs ->
        val id = prefs[LAST_EPISODE_ID_KEY]
        if (id.isNullOrBlank()) null
        else {
            val pos = prefs[PLAYBACK_POSITION_KEY] ?: 0L
            val snap = prefs[LAST_ACTIVE_EPISODE_SNAPSHOT_JSON_KEY]?.let { raw ->
                runCatching { json.decodeFromString<ActiveEpisodeSnapshotDto>(raw) }.getOrNull()
            }
            Triple(id, pos, snap)
        }
    }

    val dailyListeningMinutesFlow: Flow<Map<String, Float>> = context.dataStore.data.map { prefs ->
        runCatching { json.decodeFromString<Map<String, Float>>(prefs[DAILY_LISTENING_MINUTES_JSON_KEY] ?: "{}") }
            .getOrDefault(emptyMap())
    }

    val userBehaviorProfileFlow: Flow<UserBehaviorProfile> = context.dataStore.data.map {
        runCatching { json.decodeFromString<UserBehaviorProfile>(it[USER_BEHAVIOR_PROFILE_JSON_KEY] ?: "{}") }
            .getOrDefault(UserBehaviorProfile())
    }

    val likedEpisodeIdsFlow: Flow<Set<String>> = context.dataStore.data.map { it[LIKED_EPISODE_IDS_KEY] ?: emptySet() }
    val savedEpisodeIdsFlow: Flow<Set<String>> = context.dataStore.data.map { it[SAVED_EPISODE_IDS_KEY] ?: emptySet() }
    val blacklistedShowIdsFlow: Flow<Set<String>> = context.dataStore.data.map { it[BLACKLISTED_SHOW_IDS_KEY] ?: emptySet() }
    val dislikedShowCountsFlow: Flow<Map<String, Int>> = context.dataStore.data.map {
        it[DISLIKED_SHOW_COUNTS_KEY]?.associate { entry ->
            val parts = entry.split(":")
            parts[0] to (parts.getOrNull(1)?.toIntOrNull() ?: 0)
        } ?: emptyMap()
    }

    suspend fun toggleLikedEpisode(episodeId: String) =
        UserStatsAndLibraryPrefsHelper.toggleStringInSet(context, LIKED_EPISODE_IDS_KEY, episodeId)

    suspend fun toggleSavedEpisode(episodeId: String) =
        UserStatsAndLibraryPrefsHelper.toggleStringInSet(context, SAVED_EPISODE_IDS_KEY, episodeId)

    suspend fun markEpisodeDownloaded(episodeId: String) =
        UserStatsAndLibraryPrefsHelper.updateDownloadSet(context) { it + episodeId }

    suspend fun unmarkEpisodeDownloaded(episodeId: String) =
        UserStatsAndLibraryPrefsHelper.updateDownloadSet(context) { it - episodeId }

    suspend fun updateDownloadedEpisodeIds(episodeIds: Set<String>, updateTimestamp: Boolean = true) =
        UserStatsAndLibraryPrefsHelper.updateDownloadSet(context, updateTimestamp) { episodeIds }

    suspend fun clearDownloadedEpisodeIds() =
        UserStatsAndLibraryPrefsHelper.updateDownloadSet(context) { emptySet() }

    suspend fun registerDislike(showId: String) =
        UserStatsAndLibraryPrefsHelper.registerDislike(context, showId)

    val themeFlow: Flow<AppTheme?> = context.dataStore.data.map {
        it[THEME_KEY]?.let { name -> runCatching { AppTheme.valueOf(name) }.getOrNull() }
    }
    val lastTabFlow: Flow<String?> = context.dataStore.data.map { it[LAST_TAB_KEY] }

    fun getThemeSync(): AppTheme? {
        val name = fastPrefs.getString("theme", null) ?: return null
        return runCatching { AppTheme.valueOf(name) }.getOrNull()
    }

    suspend fun getTheme(): AppTheme? {
        return getThemeSync() ?: context.dataStore.data.map {
            it[THEME_KEY]?.let { name -> runCatching { AppTheme.valueOf(name) }.getOrNull() }
        }.firstOrNull()
    }

    suspend fun getLastTab(): String? = context.dataStore.data.map { it[LAST_TAB_KEY] }.firstOrNull()

    suspend fun getLastPlaybackState(): Pair<String?, Long?>? =
        UserPlaybackPreferencesHelper.getLastPlaybackState(context, fastPrefs)

    suspend fun getLastUpdated(): Long? = context.dataStore.data.map { it[LAST_UPDATED_KEY] }.firstOrNull()

    suspend fun saveLastUpdated(timestamp: Long) {
        context.dataStore.edit { it[LAST_UPDATED_KEY] = timestamp }
    }

    suspend fun saveTheme(theme: AppTheme) {
        Log.d(TAG, "Tema aplicado e salvo: ${theme.name}")
        val now = System.currentTimeMillis()
        runCatching {
            fastPrefs.edit().putString("theme", theme.name).putLong("last_updated", now).apply()
        }.onFailure { Log.e(TAG, "Failed to write theme to fast prefs", it) }
        context.dataStore.edit {
            it[THEME_KEY] = theme.name
            it[LAST_UPDATED_KEY] = now
        }
    }

    suspend fun saveLastActiveTab(route: String) {
        Log.d(TAG, "Persistindo Tab: $route")
        context.dataStore.edit { it[LAST_TAB_KEY] = route }
    }

    val dismissedHandoffSignatureFlow: Flow<String?> = context.dataStore.data.map {
        it[DISMISSED_HANDOFF_SIGNATURE_KEY]
    }

    fun getOrCreateDeviceIdSync(): String = UserPlaybackPreferencesHelper.getOrCreateDeviceIdSync(fastPrefs)

    suspend fun getOrCreateDeviceId(): String = UserPlaybackPreferencesHelper.getOrCreateDeviceId(context, fastPrefs)

    fun getDeviceName(): String = UserPlaybackPreferencesHelper.getDeviceName()

    suspend fun getLastPlaybackUpdatedAt(): Long? =
        context.dataStore.data.map { it[ACTIVE_PLAYBACK_UPDATED_AT_KEY] }.firstOrNull()

    suspend fun getDismissedHandoffSignature(): String? =
        context.dataStore.data.map { it[DISMISSED_HANDOFF_SIGNATURE_KEY] }.firstOrNull()

    suspend fun dismissHandoffSignature(signature: String) {
        context.dataStore.edit { it[DISMISSED_HANDOFF_SIGNATURE_KEY] = signature }
    }

    suspend fun getLastPlaybackDeviceId(): String? =
        context.dataStore.data.map { it[LAST_PLAYBACK_DEVICE_ID_KEY] }.firstOrNull()

    suspend fun getLastPlaybackDeviceName(): String? =
        context.dataStore.data.map { it[LAST_PLAYBACK_DEVICE_NAME_KEY] }.firstOrNull()

    suspend fun getLastActiveEpisodeSnapshot(): ActiveEpisodeSnapshotDto? =
        UserPlaybackPreferencesHelper.getLastActiveEpisodeSnapshot(context, fastPrefs, json)

    suspend fun savePlaybackState(
        episodeId: String,
        positionMs: Long,
        updatedAtMs: Long = System.currentTimeMillis(),
        updateLastUpdated: Boolean = true,
        snapshot: ActiveEpisodeSnapshotDto? = null
    ) = UserPlaybackPreferencesHelper.savePlaybackState(
        context, fastPrefs, json, episodeId, positionMs, updatedAtMs, updateLastUpdated, snapshot
    )

    suspend fun saveRestoredPlaybackState(
        episodeId: String,
        positionMs: Long,
        updatedAtMs: Long,
        sourceDeviceId: String?,
        sourceDeviceName: String?,
        snapshot: ActiveEpisodeSnapshotDto?
    ) = UserPlaybackPreferencesHelper.saveRestoredPlaybackState(
        context, json, episodeId, positionMs, updatedAtMs, sourceDeviceId, sourceDeviceName, snapshot
    )

    suspend fun updatePlaybackSpeed(speed: Float) {
        context.dataStore.edit { it[PLAYBACK_SPEED_KEY] = speed }
    }

    suspend fun updateQueue(queue: List<String>) =
        UserPlaybackPreferencesHelper.updateQueue(context, fastPrefs, queue)

    suspend fun updatePreviousQueue(queue: List<String>) {
        context.dataStore.edit { it[PREVIOUS_QUEUE_KEY] = queue.distinct().take(com.example.core.player.UpNextQueueStateHelper.MAX_PREVIOUS_SIZE).joinToString(",") }
    }

    suspend fun getQueueSnapshots(): Map<String, ActiveEpisodeSnapshotDto> =
        UserPlaybackPreferencesHelper.getQueueSnapshots(context, fastPrefs, json)

    suspend fun saveQueueSnapshots(snapshots: Map<String, ActiveEpisodeSnapshotDto>) =
        UserPlaybackPreferencesHelper.saveQueueSnapshots(context, fastPrefs, json, snapshots)

    suspend fun saveInterruptedState(snapshot: ActiveEpisodeSnapshotDto?, positionMs: Long) =
        UserPlaybackPreferencesHelper.saveInterruptedState(context, fastPrefs, json, snapshot, positionMs)

    suspend fun getInterruptedState(): Pair<ActiveEpisodeSnapshotDto, Long>? =
        UserPlaybackPreferencesHelper.getInterruptedState(context, fastPrefs, json)

    suspend fun savePendingReturnState(snapshot: ActiveEpisodeSnapshotDto?, positionMs: Long) =
        UserPlaybackPreferencesHelper.savePendingReturnState(context, fastPrefs, json, snapshot, positionMs)

    suspend fun getPendingReturnState(): Pair<ActiveEpisodeSnapshotDto, Long>? =
        UserPlaybackPreferencesHelper.getPendingReturnState(context, fastPrefs, json)

    suspend fun updateSelectedTopic(topic: String?) {
        context.dataStore.edit {
            if (topic == null) it.remove(SELECTED_TOPIC_KEY) else it[SELECTED_TOPIC_KEY] = topic
        }
    }

    suspend fun saveForYouSelectedCategory(category: String) {
        context.dataStore.edit { it[FOR_YOU_SELECTED_CATEGORY_KEY] = category.ifBlank { "Todos" } }
    }

    suspend fun updateAutoPlayNext(autoPlay: Boolean) {
        context.dataStore.edit { it[AUTO_PLAY_NEXT_KEY] = autoPlay }
    }

    suspend fun updateSkipIntroMs(ms: Long, updateTimestamp: Boolean = true) {
        val now = System.currentTimeMillis()
        context.dataStore.edit {
            it[SKIP_INTRO_MS_KEY] = ms.coerceAtLeast(0L)
            if (updateTimestamp) it[LAST_UPDATED_KEY] = now
        }
    }

    suspend fun updateSkipOutroMs(ms: Long, updateTimestamp: Boolean = true) {
        val now = System.currentTimeMillis()
        context.dataStore.edit {
            it[SKIP_OUTRO_MS_KEY] = ms.coerceAtLeast(0L)
            if (updateTimestamp) it[LAST_UPDATED_KEY] = now
        }
    }

    suspend fun markEpisodeCompleted(episodeId: String) {
        context.dataStore.edit {
            it[COMPLETED_EPISODE_IDS_KEY] = (it[COMPLETED_EPISODE_IDS_KEY] ?: emptySet()) + episodeId
        }
    }

    suspend fun addMinutesListened(minutes: Float) {
        if (minutes <= 0f) return
        recordListeningTime(seconds = minutes * 60f, timestampMs = System.currentTimeMillis())
    }

    suspend fun recordListeningTime(seconds: Float, timestampMs: Long = System.currentTimeMillis()) =
        UserStatsAndLibraryPrefsHelper.recordListeningTime(context, json, seconds, timestampMs)

    suspend fun mergeListeningStats(remoteTotalMinutes: Float, remoteDailyMinutes: Map<String, Float>) =
        UserStatsAndLibraryPrefsHelper.mergeListeningStats(context, json, remoteTotalMinutes, remoteDailyMinutes)

    suspend fun updateBookmarks(bookmarks: List<Bookmark>, updateTimestamp: Boolean = true) {
        val now = System.currentTimeMillis()
        context.dataStore.edit {
            it[BOOKMARKS_JSON_KEY] = json.encodeToString(bookmarks)
            if (updateTimestamp) it[LAST_UPDATED_KEY] = now
        }
    }

    suspend fun updateUserBehaviorProfile(profile: UserBehaviorProfile) {
        context.dataStore.edit { it[USER_BEHAVIOR_PROFILE_JSON_KEY] = json.encodeToString(profile) }
    }

    suspend fun addBookmark(bookmark: Bookmark) = upsertBookmark(bookmark)

    suspend fun upsertBookmark(bookmark: Bookmark) {
        updateBookmarks(BookmarkHelper.upsertBookmark(bookmarksFlow.first(), bookmark))
    }

    suspend fun updateBookmarkNote(bookmark: Bookmark, newNote: String) {
        updateBookmarks(BookmarkHelper.updateNote(bookmarksFlow.first(), bookmark, newNote))
    }

    suspend fun removeBookmark(bookmark: Bookmark) {
        updateBookmarks(BookmarkHelper.removeBookmark(bookmarksFlow.first(), bookmark))
    }

    suspend fun updateFollowedCreators(creatorIds: Set<String>) {
        context.dataStore.edit { it[FOLLOWED_CREATOR_IDS_KEY] = creatorIds }
    }

    suspend fun updateStreak(days: Int, lastDateMs: Long) {
        context.dataStore.edit {
            it[STREAK_DAYS_KEY] = days
            it[LAST_STREAK_DATE_MS_KEY] = lastDateMs
        }
    }

    suspend fun updatePodcastsLayoutMode(mode: String) {
        context.dataStore.edit { it[PODCASTS_LAYOUT_MODE_KEY] = mode }
    }

    suspend fun updatePodcastsCustomOrder(feedUrls: List<String>) {
        val distinct = feedUrls.filter { it.isNotBlank() }.distinct()
        context.dataStore.edit { it[PODCASTS_CUSTOM_ORDER_JSON_KEY] = json.encodeToString(distinct) }
    }

    fun getPodcastsSortOrderSync(): String = fastPrefs.getString("podcasts_sort_order", null) ?: "custom"

    suspend fun updatePodcastsSortOrder(order: String) {
        fastPrefs.edit().putString("podcasts_sort_order", order).apply()
        context.dataStore.edit { it[PODCASTS_SORT_ORDER_KEY] = order }
    }

    val historyEpisodeIdsFlow: Flow<List<String>> = context.dataStore.data.map {
        runCatching { json.decodeFromString<List<String>>(it[HISTORY_EPISODE_IDS_JSON_KEY] ?: "[]") }.getOrDefault(emptyList()).distinct().take(com.example.core.player.UpNextQueueStateHelper.MAX_PREVIOUS_SIZE)
    }

    suspend fun addToHistory(episodeId: String) =
        UserStatsAndLibraryPrefsHelper.addToHistory(context, json, episodeId)

    suspend fun saveHistoryEpisodeSnapshot(episode: PodcastEpisode) =
        UserStatsAndLibraryPrefsHelper.saveHistoryEpisodeSnapshot(context, json, episode)

    suspend fun getHistorySnapshots(): Map<String, ActiveEpisodeSnapshotDto> =
        UserStatsAndLibraryPrefsHelper.getHistorySnapshots(context, json)

    suspend fun updateHistory(ids: List<String>) {
        context.dataStore.edit { it[HISTORY_EPISODE_IDS_JSON_KEY] = json.encodeToString(ids.distinct().take(com.example.core.player.UpNextQueueStateHelper.MAX_PREVIOUS_SIZE)) }
    }

    val hasCleanedDefaultsFlow: Flow<Boolean> = context.dataStore.data.map { it[HAS_CLEANED_DEFAULTS_KEY] ?: false }
    val hasPerformedSubscribedFixV3Flow: Flow<Boolean> = context.dataStore.data.map { it[HAS_PERFORMED_SUBSCRIBED_FIX_V3] ?: false }
    val dataSaverEnabledFlow: Flow<Boolean> = context.dataStore.data.map { it[DATA_SAVER_ENABLED_KEY] ?: false }
    val downloadWifiOnlyFlow: Flow<Boolean> = context.dataStore.data.map { it[DOWNLOAD_WIFI_ONLY_KEY] ?: true }
    val autoDownloadSubscribedFlow: Flow<Boolean> = context.dataStore.data.map { it[AUTO_DOWNLOAD_SUBSCRIBED_KEY] ?: false }
    val maxDownloadsPerChannelFlow: Flow<Int> = context.dataStore.data.map { it[MAX_DOWNLOADS_PER_CHANNEL_KEY] ?: 3 }
    val autoDeleteCompletedDownloadsFlow: Flow<Boolean> = context.dataStore.data.map { it[AUTO_DELETE_COMPLETED_DOWNLOADS_KEY] ?: true }
    val storageLimitMbFlow: Flow<Int> = context.dataStore.data.map { it[STORAGE_LIMIT_MB_KEY] ?: 1000 }

    suspend fun updateDataSaverEnabled(enabled: Boolean) {
        context.dataStore.edit { it[DATA_SAVER_ENABLED_KEY] = enabled }
    }

    suspend fun updateDownloadWifiOnly(wifiOnly: Boolean) {
        context.dataStore.edit { it[DOWNLOAD_WIFI_ONLY_KEY] = wifiOnly }
    }

    suspend fun updateAutoDownloadSubscribed(enabled: Boolean) {
        context.dataStore.edit { it[AUTO_DOWNLOAD_SUBSCRIBED_KEY] = enabled }
    }

    suspend fun updateMaxDownloadsPerChannel(limit: Int) {
        context.dataStore.edit { it[MAX_DOWNLOADS_PER_CHANNEL_KEY] = limit.coerceAtLeast(0) }
    }

    suspend fun updateAutoDeleteCompletedDownloads(enabled: Boolean) {
        context.dataStore.edit { it[AUTO_DELETE_COMPLETED_DOWNLOADS_KEY] = enabled }
    }

    suspend fun updateStorageLimitMb(limitMb: Int) {
        context.dataStore.edit { it[STORAGE_LIMIT_MB_KEY] = limitMb.coerceAtLeast(0) }
    }

    suspend fun markDefaultsCleaned() {
        context.dataStore.edit { it[HAS_CLEANED_DEFAULTS_KEY] = true }
    }

    suspend fun markSubscribedFixV3Performed() {
        context.dataStore.edit { it[HAS_PERFORMED_SUBSCRIBED_FIX_V3] = true }
    }
}
