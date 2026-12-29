package com.example.feature.discover

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DiscoveryRegion(val code: String, val label: String) {
    ALL("ALL", "Todas"),
    BR("BR", "Brasil"),
    PT("PT", "Portugal"),
    EN("EN", "English"),
    FR("FR", "Français");

    companion object {
        val SHEET_TABS: List<Pair<String, String>> = listOf(
            "Brasil" to "BR",
            "Portugal" to "PT",
            "EN" to "EN",
            "FR" to "FR"
        )

        fun fromRaw(raw: String?): DiscoveryRegion {
            return when (raw?.trim()?.lowercase()) {
                "br", "brasil", "brazil" -> BR
                "pt", "portugal" -> PT
                "en", "english", "inglês", "ingles" -> EN
                "fr", "français", "francais", "french", "frança" -> FR
                else -> ALL
            }
        }

        fun toSpecificCode(raw: String?): String {
            val region = fromRaw(raw)
            return if (region == ALL) "" else region.code
        }

        fun toDisplayCountry(raw: String?): String {
            return when (fromRaw(raw)) {
                BR -> "Brasil"
                PT -> "Portugal"
                EN -> "Internacional"
                FR -> "Internacional"
                ALL -> "Internacional"
            }
        }

        fun toDefaultLanguage(raw: String?): String {
            return when (fromRaw(raw)) {
                BR, PT -> "Português"
                EN -> "English"
                FR -> "Français"
                ALL -> "Português"
            }
        }

        /**
         * Deterministic round-robin interleaving across BR, PT, EN, FR so "Todas"
         * never displays podcasts grouped solely by one country/region.
         */
        fun <T> interleaveByRegion(
            items: List<T>,
            regionSelector: (T) -> String,
            keySelector: (T) -> String
        ): List<T> {
            if (items.size <= 1) return items
            val buckets = linkedMapOf(
                "BR" to mutableListOf<T>(),
                "PT" to mutableListOf<T>(),
                "EN" to mutableListOf<T>(),
                "FR" to mutableListOf<T>(),
                "OTHER" to mutableListOf<T>()
            )
            items.forEach { item ->
                val code = toSpecificCode(regionSelector(item))
                val targetKey = if (code.isNotBlank()) code else "OTHER"
                buckets[targetKey]?.add(item)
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
                        val key = keySelector(candidate)
                        if (key.isBlank() || seen.add(key)) {
                            result.add(candidate)
                        }
                    }
                }
                round++
            }
            return result
        }
    }
}

/**
 * Dedicated local persistence for the Discover-only region preference.
 * Kept separate so UserPreferencesRepository.kt stays under 500 lines.
 */
object DiscoveryRegionPrefs {
    private const val PREFS_NAME = "lydra_discovery_region_prefs"
    private const val KEY_REGION = "discovery_region"

    @Volatile
    private var initialized = false
    private val _regionFlow = MutableStateFlow(DiscoveryRegion.ALL)
    val regionFlow: StateFlow<DiscoveryRegion> = _regionFlow.asStateFlow()

    private fun ensureInit(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            _regionFlow.value = DiscoveryRegion.fromRaw(prefs.getString(KEY_REGION, DiscoveryRegion.ALL.code))
            initialized = true
        }
    }

    fun get(context: Context): DiscoveryRegion {
        ensureInit(context)
        return _regionFlow.value
    }

    fun set(context: Context, region: DiscoveryRegion) {
        ensureInit(context)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_REGION, region.code).apply()
        _regionFlow.value = region
    }
}
