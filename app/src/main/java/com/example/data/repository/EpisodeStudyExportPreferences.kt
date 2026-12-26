package com.example.data.repository

import android.content.Context
import androidx.compose.runtime.Immutable

enum class StudyExportFormat(
    val storageKey: String,
    val extension: String,
    val mimeType: String,
    val label: String,
    val shortLabel: String
) {
    MARKDOWN(
        storageKey = "markdown",
        extension = "md",
        mimeType = "text/markdown",
        label = "Markdown (.md)",
        shortLabel = ".md"
    ),
    PLAIN_TEXT(
        storageKey = "plain_text",
        extension = "txt",
        mimeType = "text/plain",
        label = "Texto simples (.txt)",
        shortLabel = ".txt"
    );

    companion object {
        fun fromStorageKey(raw: String?): StudyExportFormat =
            entries.firstOrNull { it.storageKey == raw } ?: MARKDOWN
    }
}

@Immutable
data class StudyExportOptions(
    val format: StudyExportFormat = StudyExportFormat.MARKDOWN,
    val includeSummary: Boolean = true,
    val includeBookmarks: Boolean = true,
    val includeChapters: Boolean = true,
    val includeShowNotes: Boolean = true,
    val includeTranscript: Boolean = true,
    val includeQa: Boolean = true
)

/**
 * Lightweight local preference store for global episode study export defaults.
 * Configured in Settings and used to pre-populate the per-episode export sheet.
 */
object EpisodeStudyExportPreferences {
    private const val PREFS_NAME = "lydra_study_export_prefs"
    private const val KEY_FORMAT = "default_export_format"
    private const val KEY_SUMMARY = "include_summary"
    private const val KEY_BOOKMARKS = "include_bookmarks"
    private const val KEY_CHAPTERS = "include_chapters"
    private const val KEY_SHOW_NOTES = "include_show_notes"
    private const val KEY_TRANSCRIPT = "include_transcript"
    private const val KEY_QA = "include_qa"

    fun loadOptions(context: Context): StudyExportOptions = runCatching {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        StudyExportOptions(
            format = StudyExportFormat.fromStorageKey(prefs.getString(KEY_FORMAT, StudyExportFormat.MARKDOWN.storageKey)),
            includeSummary = prefs.getBoolean(KEY_SUMMARY, true),
            includeBookmarks = prefs.getBoolean(KEY_BOOKMARKS, true),
            includeChapters = prefs.getBoolean(KEY_CHAPTERS, true),
            includeShowNotes = prefs.getBoolean(KEY_SHOW_NOTES, true),
            includeTranscript = prefs.getBoolean(KEY_TRANSCRIPT, true),
            includeQa = prefs.getBoolean(KEY_QA, true)
        )
    }.getOrDefault(StudyExportOptions())

    fun saveOptions(context: Context, options: StudyExportOptions) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_FORMAT, options.format.storageKey)
                .putBoolean(KEY_SUMMARY, options.includeSummary)
                .putBoolean(KEY_BOOKMARKS, options.includeBookmarks)
                .putBoolean(KEY_CHAPTERS, options.includeChapters)
                .putBoolean(KEY_SHOW_NOTES, options.includeShowNotes)
                .putBoolean(KEY_TRANSCRIPT, options.includeTranscript)
                .putBoolean(KEY_QA, options.includeQa)
                .apply()
        }
    }
}
