package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.data.api.AppleIdAndUrlHelper
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.rss.UrlSanitizer
import com.example.feature.foryou.PodcastRecommendation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class ChannelCategoryOverride(
    val feedUrlKey: String,
    val customCategory: String,
    val originalCategory: String = "",
    val updatedAtMs: Long = 0L
)

internal object ChannelCategoryOverrideHelper {
    private val CHANNEL_CATEGORY_OVERRIDES_JSON_KEY =
        stringPreferencesKey("channel_category_overrides_json")
    private const val FAST_PREFS_NAME = "channel_category_overrides_fast"
    private const val FAST_PREFS_JSON_KEY = "overrides_json"

    private val json = Json { ignoreUnknownKeys = true }

    fun canonicalKey(feedUrl: String?, channelId: String? = null): String {
        val normUrl = UrlSanitizer.normalizeFeedUrlKey(feedUrl)
        if (normUrl.isNotBlank()) return normUrl
        val appleId = AppleIdAndUrlHelper.extractAppleCollectionId(feedUrl)
            ?: AppleIdAndUrlHelper.extractAppleCollectionId(channelId)
        if (appleId != null) return "apple_$appleId"
        val rawUrl = feedUrl?.trim()?.lowercase().orEmpty()
        if (rawUrl.isNotBlank()) return rawUrl
        return channelId?.trim()?.lowercase().orEmpty()
    }

    fun candidateKeys(feedUrl: String?, channelId: String? = null): List<String> {
        val keys = LinkedHashSet<String>(5)
        UrlSanitizer.normalizeFeedUrlKey(feedUrl).takeIf { it.isNotBlank() }?.let(keys::add)
        AppleIdAndUrlHelper.extractAppleCollectionId(feedUrl)?.let { keys.add("apple_$it") }
        AppleIdAndUrlHelper.extractAppleCollectionId(channelId)?.let { keys.add("apple_$it") }
        feedUrl?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let(keys::add)
        channelId?.trim()?.lowercase()?.takeIf { it.isNotBlank() }?.let(keys::add)
        return keys.toList()
    }

    fun overridesFlow(context: Context): Flow<Map<String, ChannelCategoryOverride>> =
        context.dataStore.data.map { prefs ->
            val raw = prefs[CHANNEL_CATEGORY_OVERRIDES_JSON_KEY]
                ?: readFastRaw(context)
            decodeOverrides(raw)
        }

    fun getOverridesSync(context: Context): Map<String, ChannelCategoryOverride> =
        decodeOverrides(readFastRaw(context))

    suspend fun setCategoryOverride(
        context: Context,
        feedUrl: String,
        channelId: String,
        customCategory: String,
        originalCategory: String
    ): Map<String, ChannelCategoryOverride> {
        val cleanCustom = customCategory.trim()
        val key = canonicalKey(feedUrl, channelId)
        if (key.isBlank() || cleanCustom.isBlank()) return getOverridesSync(context)

        var updatedMap: Map<String, ChannelCategoryOverride> = emptyMap()
        context.dataStore.edit { prefs ->
            val current = decodeOverrides(
                prefs[CHANNEL_CATEGORY_OVERRIDES_JSON_KEY] ?: readFastRaw(context)
            ).toMutableMap()
            val existing = findOverride(current, feedUrl, channelId)
            val preservedOriginal = existing?.originalCategory?.takeIf { it.isNotBlank() }
                ?: originalCategory.trim()
            candidateKeys(feedUrl, channelId).forEach { current.remove(it) }
            current[key] = ChannelCategoryOverride(
                feedUrlKey = key,
                customCategory = cleanCustom,
                originalCategory = preservedOriginal,
                updatedAtMs = System.currentTimeMillis()
            )
            val encoded = json.encodeToString(current)
            prefs[CHANNEL_CATEGORY_OVERRIDES_JSON_KEY] = encoded
            writeFastRaw(context, encoded)
            updatedMap = current.toMap()
        }
        return updatedMap
    }

    suspend fun clearCategoryOverride(
        context: Context,
        feedUrl: String,
        channelId: String
    ): Pair<Map<String, ChannelCategoryOverride>, String?> {
        var restoredOriginal: String? = null
        var updatedMap: Map<String, ChannelCategoryOverride> = emptyMap()
        context.dataStore.edit { prefs ->
            val current = decodeOverrides(
                prefs[CHANNEL_CATEGORY_OVERRIDES_JSON_KEY] ?: readFastRaw(context)
            ).toMutableMap()
            val existing = findOverride(current, feedUrl, channelId)
            restoredOriginal = existing?.originalCategory?.takeIf { it.isNotBlank() }
            candidateKeys(feedUrl, channelId).forEach { current.remove(it) }
            val encoded = json.encodeToString(current)
            prefs[CHANNEL_CATEGORY_OVERRIDES_JSON_KEY] = encoded
            writeFastRaw(context, encoded)
            updatedMap = current.toMap()
        }
        return updatedMap to restoredOriginal
    }

    fun findOverride(
        overrides: Map<String, ChannelCategoryOverride>,
        feedUrl: String?,
        channelId: String? = null
    ): ChannelCategoryOverride? {
        if (overrides.isEmpty()) return null
        for (key in candidateKeys(feedUrl, channelId)) {
            overrides[key]?.let { return it }
        }
        return null
    }

    fun resolveEffectiveCategory(
        overrides: Map<String, ChannelCategoryOverride>,
        feedUrl: String?,
        channelId: String?,
        fallbackCategory: String
    ): String {
        val override = findOverride(overrides, feedUrl, channelId)
        return override?.customCategory?.takeIf { it.isNotBlank() } ?: fallbackCategory
    }

    fun applyOverridesToChannel(
        channel: PodcastChannel,
        overrides: Map<String, ChannelCategoryOverride>
    ): PodcastChannel {
        val custom = findOverride(overrides, channel.feedUrl, channel.channelId)
            ?.customCategory?.takeIf { it.isNotBlank() } ?: return channel
        return if (channel.category == custom) channel else channel.copy(category = custom)
    }

    fun applyOverridesToChannels(
        channels: List<PodcastChannel>,
        overrides: Map<String, ChannelCategoryOverride>
    ): List<PodcastChannel> {
        if (overrides.isEmpty() || channels.isEmpty()) return channels
        return channels.map { applyOverridesToChannel(it, overrides) }
    }

    fun applyOverridesToEpisodes(
        episodes: List<PodcastEpisode>,
        overrides: Map<String, ChannelCategoryOverride>
    ): List<PodcastEpisode> {
        if (overrides.isEmpty() || episodes.isEmpty()) return episodes
        return episodes.map { ep ->
            val custom = findOverride(overrides, ep.feedUrl, ep.channelId)
                ?.customCategory?.takeIf { it.isNotBlank() }
            if (custom == null || ep.topic == custom) ep else ep.copy(topic = custom)
        }
    }

    fun applyOverridesToRecommendations(
        recommendations: List<PodcastRecommendation>,
        overrides: Map<String, ChannelCategoryOverride>
    ): List<PodcastRecommendation> {
        if (overrides.isEmpty() || recommendations.isEmpty()) return recommendations
        return recommendations.map { rec ->
            val custom = findOverride(overrides, rec.feedUrl)
                ?.customCategory?.takeIf { it.isNotBlank() }
            if (custom == null || (rec.category == custom && rec.theme == custom)) {
                rec
            } else {
                rec.copy(category = custom, theme = custom)
            }
        }
    }

    private fun decodeOverrides(raw: String?): Map<String, ChannelCategoryOverride> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            json.decodeFromString<Map<String, ChannelCategoryOverride>>(raw)
        }.getOrDefault(emptyMap())
    }

    private fun readFastRaw(context: Context): String? = runCatching {
        context.getSharedPreferences(FAST_PREFS_NAME, Context.MODE_PRIVATE)
            .getString(FAST_PREFS_JSON_KEY, null)
    }.getOrNull()

    private fun writeFastRaw(context: Context, encoded: String) {
        runCatching {
            context.getSharedPreferences(FAST_PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(FAST_PREFS_JSON_KEY, encoded)
                .apply()
        }
    }
}
