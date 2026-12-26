package com.example.data.repository

import com.example.data.database.PodcastEpisode
import com.example.data.database.SmartFolderRuleSpec
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Locale

object SmartFolderRuleEngine {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encodeRule(rule: SmartFolderRuleSpec): String {
        if (!rule.isDynamic) return ""
        return runCatching { json.encodeToString(rule) }.getOrDefault("")
    }

    fun decodeRule(ruleJson: String): SmartFolderRuleSpec {
        val clean = ruleJson.trim()
        if (clean.isBlank()) return SmartFolderRuleSpec()
        return runCatching { json.decodeFromString<SmartFolderRuleSpec>(clean) }
            .getOrDefault(SmartFolderRuleSpec())
    }

    fun evaluateMatchingEpisodes(
        rule: SmartFolderRuleSpec,
        allEpisodes: List<PodcastEpisode>,
        downloadedIds: Set<String>,
        completedIds: Set<String>,
        manualChannelFeedUrls: Set<String> = emptySet(),
        nowMs: Long = System.currentTimeMillis()
    ): List<PodcastEpisode> {
        val base = if (manualChannelFeedUrls.isNotEmpty()) {
            allEpisodes.filter { it.feedUrl in manualChannelFeedUrls }
        } else {
            allEpisodes
        }

        val filtered = if (!rule.isDynamic) {
            base
        } else {
            val maxDurationMs = rule.maxDurationMinutes?.takeIf { it > 0 }?.let { it * 60_000L }
            val recentCutoffMs = rule.recentDays?.takeIf { it > 0 }?.let { nowMs - it * 86_400_000L }
            val cleanTopic = rule.topicFilter.trim()
            val cleanLang = rule.languageFilter.trim()

            base.filter { ep ->
                val effectiveDurationMs = if (ep.fullDurationMs > 0L) {
                    ep.fullDurationMs
                } else {
                    parseDurationMsFallback(ep.fullDuration)
                }

                val matchesDuration = maxDurationMs == null ||
                    (effectiveDurationMs in 1L..maxDurationMs)

                val matchesUnplayed = !rule.unplayedOnly ||
                    (!ep.isListened && ep.id !in completedIds)

                val matchesDownloaded = !rule.downloadedOnly ||
                    ep.isDownloaded ||
                    ep.id in downloadedIds ||
                    !ep.localFilePath.isNullOrBlank()

                val matchesRecent = recentCutoffMs == null ||
                    ep.pubDateMs <= 0L ||
                    ep.pubDateMs >= recentCutoffMs

                val matchesTopic = cleanTopic.isBlank() ||
                    ep.topic.contains(cleanTopic, ignoreCase = true) ||
                    ep.title.contains(cleanTopic, ignoreCase = true) ||
                    ep.creatorName.contains(cleanTopic, ignoreCase = true)

                val matchesLang = cleanLang.isBlank() ||
                    cleanLang.equals("Todas", ignoreCase = true) ||
                    ep.language.contains(cleanLang, ignoreCase = true)

                matchesDuration && matchesUnplayed && matchesDownloaded && matchesRecent && matchesTopic && matchesLang
            }
        }

        return filtered
            .distinctBy { it.id }
            .sortedByDescending { it.pubDateMs }
    }

    fun buildRuleSummaryBadges(rule: SmartFolderRuleSpec): List<String> {
        if (!rule.isDynamic) return emptyList()
        return buildList {
            rule.maxDurationMinutes?.takeIf { it > 0 }?.let { add("≤ $it min") }
            if (rule.unplayedOnly) add("Não ouvidos")
            if (rule.downloadedOnly) add("Offline")
            rule.recentDays?.takeIf { it > 0 }?.let { add("Últimos $it dias") }
            if (rule.topicFilter.isNotBlank()) add("Tema: ${rule.topicFilter.trim()}")
            if (rule.languageFilter.isNotBlank() && !rule.languageFilter.equals("Todas", ignoreCase = true)) {
                add(rule.languageFilter.trim())
            }
        }
    }

    internal fun parseDurationMsFallback(durationText: String): Long {
        val clean = durationText.trim().lowercase(Locale.ROOT)
        if (clean.isBlank()) return 0L
        if (clean.contains(':')) {
            val parts = clean.split(':').mapNotNull { it.trim().toLongOrNull() }
            return when (parts.size) {
                2 -> (parts[0] * 60L + parts[1]) * 1000L
                3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
                else -> 0L
            }
        }
        val numericMin = Regex("(\\d+)\\s*m").find(clean)?.groupValues?.getOrNull(1)?.toLongOrNull()
        if (numericMin != null) return numericMin * 60_000L
        return 0L
    }
}
