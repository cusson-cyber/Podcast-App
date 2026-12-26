package com.example.data

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.database.SmartFolder
import com.example.data.database.SmartFolderRuleSpec
import com.example.data.database.SmartFolderWithPodcasts
import com.example.data.repository.SmartFolderRuleEngine
import com.example.ui.viewmodel.CastViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class SmartFolderCustomization(
    val folderId: String,
    val colorKey: String = "coral",
    val iconKey: String = "folder",
    val isPinned: Boolean = false,
    val showUnplayedBadge: Boolean = true,
    val sortMode: String = "custom"
)

@Serializable
data class SmartFolderPrefsState(
    val customizations: Map<String, SmartFolderCustomization> = emptyMap(),
    val folderOrder: List<String> = emptyList()
)

data class FolderColorOption(
    val key: String,
    val label: String,
    val accent: Color
)

data class FolderIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector
)

data class SmartFolderSnapshot(
    val folderWithPodcasts: SmartFolderWithPodcasts,
    val folder: SmartFolder,
    val rule: SmartFolderRuleSpec,
    val ruleBadges: List<String>,
    val podcasts: List<PodcastChannel>,
    val previewPodcasts: List<PodcastChannel>,
    val matchingEpisodes: List<PodcastEpisode>,
    val unplayedCount: Int,
    val hasNew: Boolean,
    val remainingDurationMs: Long,
    val overallProgress: Float,
    val customization: SmartFolderCustomization
) {
    val isDynamic: Boolean get() = rule.isDynamic
    val accentColor: Color get() = SmartFolderPrefsHelper.resolveColor(customization.colorKey, isDynamic)
    val icon: ImageVector get() = SmartFolderPrefsHelper.resolveIcon(customization.iconKey, isDynamic)
}

internal object SmartFolderPrefsHelper {
    private val FOLDER_PREFS_JSON_KEY = stringPreferencesKey("smart_folder_prefs_v1")
    private const val FAST_PREFS_NAME = "smart_folder_prefs_fast"
    private const val FAST_PREFS_JSON_KEY = "prefs_json"

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val colorPalette: List<FolderColorOption> = listOf(
        FolderColorOption("coral", "Coral", Color(0xFFFF5A5F)),
        FolderColorOption("violet", "Violeta", Color(0xFF8B5CF6)),
        FolderColorOption("cobalt", "Cobalto", Color(0xFF3B82F6)),
        FolderColorOption("emerald", "Esmeralda", Color(0xFF10B981)),
        FolderColorOption("amber", "Âmbar", Color(0xFFF59E0B)),
        FolderColorOption("rose", "Rosa", Color(0xFFEC4899)),
        FolderColorOption("teal", "Turquesa", Color(0xFF06B6D4)),
        FolderColorOption("indigo", "Índigo", Color(0xFF6366F1))
    )

    val iconPalette: List<FolderIconOption> = listOf(
        FolderIconOption("folder", "Pasta", Icons.Filled.Folder),
        FolderIconOption("headphones", "Áudio", Icons.Filled.Headphones),
        FolderIconOption("sparkles", "IA", Icons.Filled.AutoAwesome),
        FolderIconOption("bolt", "Rápido", Icons.Filled.Bolt),
        FolderIconOption("bookmark", "Favoritos", Icons.Filled.Bookmark),
        FolderIconOption("star", "Destaque", Icons.Filled.Star),
        FolderIconOption("news", "Mundo", Icons.Filled.Public),
        FolderIconOption("music", "Música", Icons.Filled.MusicNote),
        FolderIconOption("work", "Trabalho", Icons.Filled.Work),
        FolderIconOption("night", "Noite", Icons.Filled.Nightlight)
    )

    fun resolveColor(colorKey: String?, isDynamic: Boolean): Color {
        val fallback = if (isDynamic) "violet" else "coral"
        val resolvedKey = colorKey?.takeIf { it.isNotBlank() } ?: fallback
        return colorPalette.firstOrNull { it.key == resolvedKey }?.accent
            ?: colorPalette.first().accent
    }

    fun resolveIcon(iconKey: String?, isDynamic: Boolean): ImageVector {
        val fallback = if (isDynamic) "sparkles" else "folder"
        val resolvedKey = iconKey?.takeIf { it.isNotBlank() } ?: fallback
        return iconPalette.firstOrNull { it.key == resolvedKey }?.icon ?: Icons.Filled.Folder
    }

    fun prefsFlow(context: Context): Flow<SmartFolderPrefsState> =
        context.dataStore.data.map { prefs ->
            decode(prefs[FOLDER_PREFS_JSON_KEY] ?: readFastRaw(context))
        }

    fun getPrefsSync(context: Context): SmartFolderPrefsState =
        decode(readFastRaw(context))

    suspend fun saveState(context: Context, state: SmartFolderPrefsState) {
        val encoded = json.encodeToString(state)
        writeFastRaw(context, encoded)
        context.dataStore.edit { it[FOLDER_PREFS_JSON_KEY] = encoded }
    }

    fun defaultCustomization(folder: SmartFolder): SmartFolderCustomization {
        val isDyn = SmartFolderRuleEngine.decodeRule(folder.ruleJson).isDynamic || folder.isAutoGenerated
        return SmartFolderCustomization(
            folderId = folder.id,
            colorKey = if (isDyn) "violet" else "coral",
            iconKey = if (isDyn) "sparkles" else "folder"
        )
    }

    fun sortFolderPodcasts(
        podcasts: List<PodcastChannel>,
        sortMode: String,
        channelStats: Map<String, CastViewModel.ChannelStats>
    ): List<PodcastChannel> = when (sortMode) {
        "az" -> podcasts.sortedBy { it.title.lowercase() }
        "recent" -> podcasts.sortedByDescending { it.lastUpdatedTimestamp }
        "unplayed" -> podcasts.sortedByDescending { channelStats[it.feedUrl]?.unplayedCount ?: 0 }
        else -> podcasts
    }

    fun computeSnapshots(
        foldersWithPodcasts: List<SmartFolderWithPodcasts>,
        prefsState: SmartFolderPrefsState,
        allEpisodes: List<PodcastEpisode>,
        allSubscribedChannels: List<PodcastChannel>,
        downloadedIds: Set<String>,
        completedIds: Set<String>,
        nowMs: Long = System.currentTimeMillis()
    ): List<SmartFolderSnapshot> {
        val channelByFeed = allSubscribedChannels.associateBy { it.feedUrl }
        val orderIndex = prefsState.folderOrder.withIndex().associate { it.value to it.index }

        val snapshots = foldersWithPodcasts.distinctBy { it.folder.id }.map { entry ->
            val folder = entry.folder
            val rule = SmartFolderRuleEngine.decodeRule(folder.ruleJson)
            val ruleBadges = SmartFolderRuleEngine.buildRuleSummaryBadges(rule)
            val manualFeeds = entry.podcasts.map { it.feedUrl }.toSet()

            val matchingEpisodes = if (rule.isDynamic) {
                SmartFolderRuleEngine.evaluateMatchingEpisodes(
                    rule = rule,
                    allEpisodes = allEpisodes,
                    downloadedIds = downloadedIds,
                    completedIds = completedIds,
                    manualChannelFeedUrls = manualFeeds,
                    nowMs = nowMs
                )
            } else {
                allEpisodes.filter { it.feedUrl in manualFeeds }.distinctBy { it.id }
            }

            val previewPodcasts = if (entry.podcasts.isNotEmpty()) {
                entry.podcasts.take(4)
            } else {
                matchingEpisodes
                    .mapNotNull { ep -> channelByFeed[ep.feedUrl] }
                    .distinctBy { it.feedUrl }
                    .take(4)
            }

            val unplayed = matchingEpisodes.filter { !it.isListened && it.id !in completedIds }
            val hasNew = matchingEpisodes.any { it.pubDateMs > 0L && (nowMs - it.pubDateMs) < 86_400_000L }
            val remainingMs = unplayed.sumOf { ep ->
                val total = if (ep.fullDurationMs > 0L) ep.fullDurationMs
                else SmartFolderRuleEngine.parseDurationMsFallback(ep.fullDuration)
                (total - ep.playbackPositionMs).coerceAtLeast(0L)
            }
            val progress = if (matchingEpisodes.isEmpty()) 0f
            else (matchingEpisodes.size - unplayed.size).toFloat() / matchingEpisodes.size.toFloat()

            val customization = prefsState.customizations[folder.id] ?: defaultCustomization(folder)

            SmartFolderSnapshot(
                folderWithPodcasts = entry,
                folder = folder,
                rule = rule,
                ruleBadges = ruleBadges,
                podcasts = entry.podcasts,
                previewPodcasts = previewPodcasts,
                matchingEpisodes = matchingEpisodes,
                unplayedCount = unplayed.size,
                hasNew = hasNew,
                remainingDurationMs = remainingMs,
                overallProgress = progress,
                customization = customization
            )
        }

        return snapshots.sortedWith(
            compareByDescending<SmartFolderSnapshot> { it.customization.isPinned }
                .thenBy { orderIndex[it.folder.id] ?: Int.MAX_VALUE }
                .thenByDescending { it.folder.createdAt }
        )
    }

    fun formatDurationSummary(durationMs: Long): String {
        if (durationMs <= 0L) return "0m"
        val totalMinutes = (durationMs / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60L
        val mins = totalMinutes % 60L
        return when {
            hours > 0L && mins > 0L -> "${hours}h ${mins}m"
            hours > 0L -> "${hours}h"
            else -> "${mins}m"
        }
    }

    private fun decode(raw: String?): SmartFolderPrefsState {
        if (raw.isNullOrBlank()) return SmartFolderPrefsState()
        return runCatching { json.decodeFromString<SmartFolderPrefsState>(raw) }
            .getOrDefault(SmartFolderPrefsState())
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
                .commit()
        }
    }
}
