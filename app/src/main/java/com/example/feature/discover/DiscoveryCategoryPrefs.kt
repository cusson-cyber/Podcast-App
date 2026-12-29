package com.example.feature.discover

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.Normalizer

enum class DiscoveryCategoryMode(val value: String) {
    MIXED("mixed"),
    EXPANDED("expanded"),
    MULTI("multi");

    companion object {
        fun fromRaw(raw: String?): DiscoveryCategoryMode {
            return when (raw?.trim()?.lowercase()) {
                "expanded" -> EXPANDED
                "multi" -> MULTI
                else -> MIXED
            }
        }
    }
}

object DiscoveryCategoryHelper {
    private val diacriticsRegex = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val nonAlnumRegex = Regex("[^a-z0-9]+")

    fun toCategoryKey(raw: String): String {
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        val stripped = diacriticsRegex.replace(decomposed, "").lowercase()
        val key = nonAlnumRegex.replace(stripped, "_").trim('_')
        return key.ifBlank { "geral" }
    }

    fun normalizeKeys(rawKeys: Collection<String>): Set<String> {
        val out = linkedSetOf<String>()
        for (raw in rawKeys) {
            val key = toCategoryKey(raw)
            if (key.isNotBlank() && key != "todos") {
                out.add(key)
                if (out.size >= 50) break
            }
        }
        return out
    }

    /** Round-robin interleaving across categoryKeys so "Todas as categorias (misto)" mixes themes evenly. */
    fun <T> interleaveByCategory(
        items: List<T>,
        categoryKeySelector: (T) -> String,
        uniqueKeySelector: (T) -> String
    ): List<T> {
        if (items.size <= 1) return items
        val buckets = linkedMapOf<String, MutableList<T>>()
        items.forEach { item ->
            val catKey = toCategoryKey(categoryKeySelector(item))
            buckets.getOrPut(catKey) { mutableListOf() }.add(item)
        }
        val result = mutableListOf<T>()
        val seen = mutableSetOf<String>()
        var round = 0
        var added = true
        while (added) {
            added = false
            for (bucket in buckets.values) {
                if (round < bucket.size) {
                    added = true
                    val candidate = bucket[round]
                    val dedupeKey = uniqueKeySelector(candidate)
                    if (dedupeKey.isBlank() || seen.add(dedupeKey)) {
                        result.add(candidate)
                    }
                }
            }
            round++
        }
        return result
    }
}

/**
 * Dedicated local persistence for Discover's "Todos" category mode and multi-selected categoryKeys.
 * Kept separate so UserPreferencesRepository.kt stays under 500 lines.
 */
object DiscoveryCategoryPrefsStore {
    private const val PREFS_NAME = "lydra_discovery_category_prefs"
    private const val KEY_MODE = "discovery_category_mode"
    private const val KEY_SELECTED_KEYS = "discovery_category_keys"

    @Volatile
    private var initialized = false
    private val _modeFlow = MutableStateFlow(DiscoveryCategoryMode.MIXED)
    val modeFlow: StateFlow<DiscoveryCategoryMode> = _modeFlow.asStateFlow()

    private val _selectedKeysFlow = MutableStateFlow<Set<String>>(emptySet())
    val selectedKeysFlow: StateFlow<Set<String>> = _selectedKeysFlow.asStateFlow()

    private fun ensureInit(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _modeFlow.value = DiscoveryCategoryMode.fromRaw(prefs.getString(KEY_MODE, DiscoveryCategoryMode.MIXED.value))
            val savedKeys = prefs.getStringSet(KEY_SELECTED_KEYS, emptySet()).orEmpty()
            _selectedKeysFlow.value = DiscoveryCategoryHelper.normalizeKeys(savedKeys)
            initialized = true
        }
    }

    fun getMode(context: Context): DiscoveryCategoryMode {
        ensureInit(context)
        return _modeFlow.value
    }

    fun getSelectedKeys(context: Context): Set<String> {
        ensureInit(context)
        return _selectedKeysFlow.value
    }

    fun set(context: Context, mode: DiscoveryCategoryMode, keys: Collection<String>) {
        ensureInit(context)
        val cleanKeys = DiscoveryCategoryHelper.normalizeKeys(keys)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_MODE, mode.value)
            .putStringSet(KEY_SELECTED_KEYS, cleanKeys)
            .apply()
        _modeFlow.value = mode
        _selectedKeysFlow.value = cleanKeys
    }
}
