package com.example.data.repository

import android.content.Context
import com.example.data.database.AiLoadStatus
import com.example.data.database.AppDatabase
import com.example.data.database.EpisodeAiCacheContract
import com.example.data.database.EpisodeAiCacheEntity

/**
 * Lightweight persistence and Firestore-safe projection for transcript reading preferences
 * and compact smart summaries (never uploads full raw transcripts or changes artwork/PagerState).
 */
object TranscriptSyncPreferences {
    private const val PREFS_NAME = "lydra_transcript_prefs"
    private const val KEY_AUTO_FOLLOW = "auto_follow_transcript"
    private const val MAX_SYNCED_SUMMARIES = 40
    private const val MAX_SUMMARY_CHARS = 320

    fun isAutoFollowEnabled(context: Context): Boolean = runCatching {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_AUTO_FOLLOW, true)
    }.getOrDefault(true)

    fun setAutoFollowEnabled(context: Context, enabled: Boolean) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_AUTO_FOLLOW, enabled)
                .apply()
        }
    }

    suspend fun collectCompactSummariesForSync(db: AppDatabase): Map<String, String> = runCatching {
        db.episodeAiCacheDao().getAllWithTranscriptsSync()
            .asSequence()
            .mapNotNull { entity ->
                val compact = EpisodeAiCacheContract.decodeSummary(entity.summaryJson)
                    ?.executiveSummary
                    ?.trim()
                    ?.take(MAX_SUMMARY_CHARS)
                    ?.takeIf { it.isNotBlank() }
                    ?: entity.transcriptInsight.trim().take(MAX_SUMMARY_CHARS).takeIf { it.isNotBlank() }
                compact?.let { entity.episodeId to it }
            }
            .take(MAX_SYNCED_SUMMARIES)
            .toMap()
    }.getOrDefault(emptyMap())

    suspend fun restoreCompactSummariesFromSync(db: AppDatabase, summaries: Map<String, String>) {
        if (summaries.isEmpty()) return
        summaries.entries.take(MAX_SYNCED_SUMMARIES).forEach { (episodeId, summaryText) ->
            if (episodeId.isBlank() || summaryText.isBlank()) return@forEach
            runCatching {
                val existing = db.episodeAiCacheDao().getByEpisodeId(episodeId)
                if (existing == null) {
                    db.episodeAiCacheDao().upsert(
                        EpisodeAiCacheEntity(
                            episodeId = episodeId,
                            transcriptInsight = summaryText.take(MAX_SUMMARY_CHARS),
                            status = AiLoadStatus.READY.name,
                            updatedAtMs = System.currentTimeMillis()
                        )
                    )
                } else if (existing.transcriptInsight.isBlank() && existing.summaryJson.isBlank()) {
                    db.episodeAiCacheDao().upsert(
                        existing.copy(transcriptInsight = summaryText.take(MAX_SUMMARY_CHARS))
                    )
                }
            }
        }
    }
}
