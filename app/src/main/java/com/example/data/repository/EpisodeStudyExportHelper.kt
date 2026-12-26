package com.example.data.repository

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.Html
import com.example.data.database.Bookmark
import com.example.data.database.BookmarkHelper
import com.example.data.database.EpisodeChapter
import com.example.data.database.EpisodeQaMessage
import com.example.data.database.EpisodeSmartSummary
import com.example.data.database.EpisodeTranscript
import com.example.data.database.PodcastEpisode
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class EpisodeStudyExportBundle(
    val episode: PodcastEpisode,
    val bookmarks: List<Bookmark> = emptyList(),
    val chapters: List<EpisodeChapter> = emptyList(),
    val structuredSummary: EpisodeSmartSummary? = null,
    val rawSummaryText: String? = null,
    val structuredTranscript: EpisodeTranscript? = null,
    val rawTranscript: String? = null,
    val qaMessages: List<EpisodeQaMessage> = emptyList()
) {
    val hasSummary: Boolean
        get() = (structuredSummary?.isMeaningful() == true) ||
            !rawSummaryText.isNullOrBlank() ||
            !episode.summaryText.isNullOrBlank()

    val hasTranscript: Boolean
        get() = (structuredTranscript?.segments?.isNotEmpty() == true) ||
            !rawTranscript.isNullOrBlank()

    val hasShowNotes: Boolean
        get() = episode.description.isNotBlank()
}

object EpisodeStudyExportHelper {

    fun buildSuggestedFileName(episode: PodcastEpisode, format: StudyExportFormat): String {
        val creatorSlug = slugify(episode.creatorName.ifBlank { "podcast" }, maxLength = 24)
        val titleSlug = slugify(episode.title.ifBlank { "episodio" }, maxLength = 40)
        return "lydra_${creatorSlug}_${titleSlug}.${format.extension}"
    }

    fun buildExportContent(
        bundle: EpisodeStudyExportBundle,
        options: StudyExportOptions,
        exportedAtMs: Long = System.currentTimeMillis()
    ): String = when (options.format) {
        StudyExportFormat.MARKDOWN -> buildMarkdown(bundle, options, exportedAtMs)
        StudyExportFormat.PLAIN_TEXT -> buildPlainText(bundle, options, exportedAtMs)
    }

    private fun buildMarkdown(
        bundle: EpisodeStudyExportBundle,
        options: StudyExportOptions,
        exportedAtMs: Long
    ): String {
        val ep = bundle.episode
        val dateLabel = formatDateIso(exportedAtMs)
        val durationLabel = resolveDurationLabel(ep)
        val sb = StringBuilder()

        // YAML frontmatter (compatible with Obsidian, Notion, Logseq)
        sb.appendLine("---")
        sb.appendLine("title: \"${escapeYaml(ep.title.ifBlank { "Episódio" })}\"")
        if (ep.creatorName.isNotBlank()) {
            sb.appendLine("podcast: \"${escapeYaml(ep.creatorName)}\"")
        }
        if (ep.topic.isNotBlank()) {
            sb.appendLine("topic: \"${escapeYaml(ep.topic)}\"")
        }
        if (durationLabel.isNotBlank()) {
            sb.appendLine("duration: \"$durationLabel\"")
        }
        if (ep.language.isNotBlank()) {
            sb.appendLine("language: \"${escapeYaml(ep.language)}\"")
        }
        sb.appendLine("exported_at: \"$dateLabel\"")
        if (ep.audioUrl.isNotBlank()) {
            sb.appendLine("audio_url: \"${escapeYaml(ep.audioUrl)}\"")
        }
        sb.appendLine("---")
        sb.appendLine()
        sb.appendLine("# ${ep.title.ifBlank { "Episódio sem título" }}")
        if (ep.creatorName.isNotBlank()) {
            sb.appendLine("**Podcast:** ${ep.creatorName}")
        }
        if (durationLabel.isNotBlank()) {
            sb.appendLine("**Duração:** $durationLabel")
        }

        if (options.includeSummary && bundle.hasSummary) {
            sb.appendLine()
            sb.appendLine("## Resumo")
            val structured = bundle.structuredSummary
            val fallbackText = bundle.rawSummaryText?.trim().orEmpty()
                .ifBlank { ep.summaryText?.trim().orEmpty() }
            if (structured != null && structured.isMeaningful()) {
                if (structured.executiveSummary.isNotBlank()) {
                    sb.appendLine(structured.executiveSummary.trim())
                }
                if (structured.keyTakeaways.isNotEmpty()) {
                    sb.appendLine()
                    sb.appendLine("### Pontos-chave")
                    structured.keyTakeaways.forEach { item ->
                        if (item.isNotBlank()) sb.appendLine("- ${item.trim()}")
                    }
                }
            } else if (fallbackText.isNotBlank()) {
                sb.appendLine(fallbackText)
            }
        }

        if (options.includeBookmarks && bundle.bookmarks.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("## Marcadores e Notas (${bundle.bookmarks.size})")
            bundle.bookmarks.sortedBy { it.timestampMs }.forEach { bookmark ->
                val ts = BookmarkHelper.formatTimestamp(bookmark.timestampMs)
                val note = BookmarkHelper.effectiveNote(bookmark)
                val link = deepLink(ep.id, bookmark.timestampMs)
                val tsLabel = if (link != null) "[$ts]($link)" else "[$ts]"
                sb.appendLine("- **$tsLabel** — $note")
            }
        }

        if (options.includeChapters && bundle.chapters.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("## Capítulos (${bundle.chapters.size})")
            bundle.chapters.sortedBy { it.startTimeMs }.forEach { ch ->
                val ts = BookmarkHelper.formatTimestamp(ch.startTimeMs)
                val link = deepLink(ep.id, ch.startTimeMs)
                val tsLabel = if (link != null) "[$ts]($link)" else "[$ts]"
                val suffix = ch.shortSummary.trim().takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
                sb.appendLine("- $tsLabel ${ch.title.trim()}$suffix")
            }
        }

        if (options.includeShowNotes && bundle.hasShowNotes) {
            val cleanNotes = stripHtml(ep.description)
            if (cleanNotes.isNotBlank()) {
                sb.appendLine()
                sb.appendLine("## Notas do Episódio")
                sb.appendLine(cleanNotes)
            }
        }

        if (options.includeQa && bundle.qaMessages.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("## Perguntas e Respostas")
            bundle.qaMessages.forEach { msg ->
                val speaker = if (msg.role.equals("user", ignoreCase = true)) "Pergunta" else "Resposta"
                sb.appendLine("**$speaker:** ${msg.text.trim()}")
                sb.appendLine()
            }
        }

        if (options.includeTranscript && bundle.hasTranscript) {
            val transcriptText = formatTranscriptText(bundle)
            if (transcriptText.isNotBlank()) {
                sb.appendLine()
                sb.appendLine("## Transcrição")
                sb.appendLine(transcriptText)
            }
        }

        return sb.toString().trim() + "\n"
    }

    private fun buildPlainText(
        bundle: EpisodeStudyExportBundle,
        options: StudyExportOptions,
        exportedAtMs: Long
    ): String {
        val ep = bundle.episode
        val dateLabel = formatDateIso(exportedAtMs)
        val durationLabel = resolveDurationLabel(ep)
        val sb = StringBuilder()

        sb.appendLine(ep.title.ifBlank { "Episódio sem título" })
        if (ep.creatorName.isNotBlank()) sb.appendLine("Podcast: ${ep.creatorName}")
        if (durationLabel.isNotBlank()) sb.appendLine("Duração: $durationLabel")
        sb.appendLine("Exportado em: $dateLabel")
        sb.appendLine("========================================")

        if (options.includeSummary && bundle.hasSummary) {
            sb.appendLine()
            sb.appendLine("RESUMO")
            sb.appendLine("------")
            val structured = bundle.structuredSummary
            val fallbackText = bundle.rawSummaryText?.trim().orEmpty()
                .ifBlank { ep.summaryText?.trim().orEmpty() }
            if (structured != null && structured.isMeaningful()) {
                if (structured.executiveSummary.isNotBlank()) {
                    sb.appendLine(structured.executiveSummary.trim())
                }
                if (structured.keyTakeaways.isNotEmpty()) {
                    sb.appendLine()
                    sb.appendLine("Pontos-chave:")
                    structured.keyTakeaways.forEach { item ->
                        if (item.isNotBlank()) sb.appendLine("• ${item.trim()}")
                    }
                }
            } else if (fallbackText.isNotBlank()) {
                sb.appendLine(fallbackText)
            }
        }

        if (options.includeBookmarks && bundle.bookmarks.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("MARCADORES E NOTAS (${bundle.bookmarks.size})")
            sb.appendLine("------------------")
            bundle.bookmarks.sortedBy { it.timestampMs }.forEach { bookmark ->
                val ts = BookmarkHelper.formatTimestamp(bookmark.timestampMs)
                val note = BookmarkHelper.effectiveNote(bookmark)
                sb.appendLine("[$ts] $note")
            }
        }

        if (options.includeChapters && bundle.chapters.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("CAPÍTULOS (${bundle.chapters.size})")
            sb.appendLine("---------")
            bundle.chapters.sortedBy { it.startTimeMs }.forEach { ch ->
                val ts = BookmarkHelper.formatTimestamp(ch.startTimeMs)
                val suffix = ch.shortSummary.trim().takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
                sb.appendLine("[$ts] ${ch.title.trim()}$suffix")
            }
        }

        if (options.includeShowNotes && bundle.hasShowNotes) {
            val cleanNotes = stripHtml(ep.description)
            if (cleanNotes.isNotBlank()) {
                sb.appendLine()
                sb.appendLine("NOTAS DO EPISÓDIO")
                sb.appendLine("-----------------")
                sb.appendLine(cleanNotes)
            }
        }

        if (options.includeQa && bundle.qaMessages.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("PERGUNTAS E RESPOSTAS")
            sb.appendLine("---------------------")
            bundle.qaMessages.forEach { msg ->
                val speaker = if (msg.role.equals("user", ignoreCase = true)) "Pergunta" else "Resposta"
                sb.appendLine("$speaker: ${msg.text.trim()}")
                sb.appendLine()
            }
        }

        if (options.includeTranscript && bundle.hasTranscript) {
            val transcriptText = formatTranscriptText(bundle)
            if (transcriptText.isNotBlank()) {
                sb.appendLine()
                sb.appendLine("TRANSCRIÇÃO")
                sb.appendLine("-----------")
                sb.appendLine(transcriptText)
            }
        }

        return sb.toString().trim() + "\n"
    }

    private fun formatTranscriptText(bundle: EpisodeStudyExportBundle): String {
        val structured = bundle.structuredTranscript
        return if (structured != null && structured.segments.isNotEmpty()) {
            structured.toDisplayText()
        } else {
            bundle.rawTranscript?.trim().orEmpty()
        }
    }

    fun writeExportToUri(context: Context, uri: Uri, content: String): Result<Int> = runCatching {
        val bytes = content.toByteArray(Charsets.UTF_8)
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            stream.write(bytes)
            stream.flush()
        } ?: error("Não foi possível abrir o ficheiro para escrita.")
        bytes.size
    }

    fun copyToClipboard(context: Context, label: String, content: String): Boolean = runCatching {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return false
        clipboard.setPrimaryClip(ClipData.newPlainText(label, content))
        true
    }.getOrDefault(false)

    fun shareAsText(context: Context, title: String, content: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, content)
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, "Partilhar notas de estudo").apply {
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    internal fun stripHtml(raw: String): String {
        if (raw.isBlank()) return ""
        val parsed = runCatching {
            Html.fromHtml(raw, Html.FROM_HTML_MODE_COMPACT).toString()
        }.getOrElse {
            raw.replace(Regex("<[^>]*>"), " ")
        }
        return parsed.replace(Regex("\\n{3,}"), "\n\n").trim()
    }

    private fun resolveDurationLabel(ep: PodcastEpisode): String = when {
        ep.fullDuration.isNotBlank() -> ep.fullDuration.trim()
        ep.fullDurationMs > 0L -> BookmarkHelper.formatTimestamp(ep.fullDurationMs)
        else -> ""
    }

    private fun deepLink(episodeId: String, timestampMs: Long): String? {
        if (episodeId.isBlank()) return null
        val sec = (timestampMs / 1000L).coerceAtLeast(0L)
        return "https://lydracast.app/episode/$episodeId?t=$sec"
    }

    private fun formatDateIso(timestampMs: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(timestampMs))
    }

    private fun escapeYaml(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ").trim()

    private fun slugify(raw: String, maxLength: Int): String {
        val normalized = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
        return normalized.take(maxLength).trim('_').ifBlank { "nota" }
    }
}
