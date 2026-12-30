package com.example.feature.discover

import android.content.Context
import com.example.data.api.AppleDirectorySearchDataSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class MutedShowEntry(
    val key: String,
    val name: String,
    val feedUrl: String = "",
    val artworkUrl: String = "",
    val mutedAtMs: Long = System.currentTimeMillis()
)

object MutedShowsStore {
    private const val PREFS_NAME = "lydra_muted_shows_prefs"
    private const val KEY_MUTED_LIST = "muted_shows_json"
    private const val MAX_MUTED = 200

    private val _mutedShows = MutableStateFlow<List<MutedShowEntry>>(emptyList())
    val mutedShows: StateFlow<List<MutedShowEntry>> = _mutedShows.asStateFlow()

    private val _lastMutedEvent = MutableStateFlow<MutedShowEntry?>(null)
    val lastMutedEvent: StateFlow<MutedShowEntry?> = _lastMutedEvent.asStateFlow()

    @Volatile
    private var loaded = false

    fun buildKey(feedUrl: String, name: String): String {
        val normFeed = AppleDirectorySearchDataSource.normalizeFeedUrlKey(feedUrl)
        if (normFeed.isNotBlank()) return "feed:$normFeed"
        val cleanName = name.trim().lowercase()
        return if (cleanName.isNotBlank()) "name:$cleanName" else ""
    }

    fun ensureLoaded(context: Context): List<MutedShowEntry> {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    val raw = prefs.getString(KEY_MUTED_LIST, null)
                    _mutedShows.value = decodeList(raw)
                    loaded = true
                }
            }
        }
        return _mutedShows.value
    }

    fun mute(context: Context, name: String, feedUrl: String = "", artworkUrl: String = ""): MutedShowEntry? {
        val cleanName = name.trim().ifBlank { "Canal" }
        val key = buildKey(feedUrl, cleanName)
        if (key.isBlank()) return null

        val current = ensureLoaded(context)
        val entry = MutedShowEntry(
            key = key,
            name = cleanName,
            feedUrl = feedUrl.trim(),
            artworkUrl = artworkUrl.trim(),
            mutedAtMs = System.currentTimeMillis()
        )
        val updated = (listOf(entry) + current.filterNot { it.key == key }).take(MAX_MUTED)
        persist(context, updated)
        _lastMutedEvent.value = entry
        return entry
    }

    fun unmute(context: Context, key: String) {
        val current = ensureLoaded(context)
        val updated = current.filterNot { it.key == key }
        if (updated.size != current.size) {
            persist(context, updated)
        }
        if (_lastMutedEvent.value?.key == key) {
            _lastMutedEvent.value = null
        }
    }

    fun unmuteAll(context: Context) {
        ensureLoaded(context)
        persist(context, emptyList())
        _lastMutedEvent.value = null
    }

    fun clearLastMutedEvent() {
        _lastMutedEvent.value = null
    }

    fun isMuted(feedUrl: String, name: String, mutedList: List<MutedShowEntry>): Boolean {
        if (mutedList.isEmpty()) return false
        val feedKey = AppleDirectorySearchDataSource.normalizeFeedUrlKey(feedUrl)
        val normName = name.trim().lowercase()
        return mutedList.any { entry ->
            (feedKey.isNotBlank() && entry.key == "feed:$feedKey") ||
                (normName.isNotBlank() && (entry.key == "name:$normName" || entry.name.trim().lowercase() == normName))
        }
    }

    private fun persist(context: Context, list: List<MutedShowEntry>) {
        _mutedShows.value = list
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_MUTED_LIST, encodeList(list)).apply()
    }

    private fun encodeList(list: List<MutedShowEntry>): String {
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("key", item.key)
                    put("name", item.name)
                    put("feedUrl", item.feedUrl)
                    put("artworkUrl", item.artworkUrl)
                    put("mutedAtMs", item.mutedAtMs)
                }
            )
        }
        return arr.toString()
    }

    private fun decodeList(raw: String?): List<MutedShowEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val key = obj.optString("key").trim()
                    val name = obj.optString("name").trim()
                    if (key.isNotBlank() && name.isNotBlank()) {
                        add(
                            MutedShowEntry(
                                key = key,
                                name = name,
                                feedUrl = obj.optString("feedUrl").trim(),
                                artworkUrl = obj.optString("artworkUrl").trim(),
                                mutedAtMs = obj.optLong("mutedAtMs", 0L)
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
