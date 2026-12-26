package com.example.data.repository

import com.example.data.database.PodcastEpisode

data class EpisodeStorageInfo(
    val episode: PodcastEpisode,
    val sizeBytes: Long
)

data class ChannelStorageBreakdown(
    val channelKey: String,
    val channelName: String,
    val episodeCount: Int,
    val totalBytes: Long,
    val episodes: List<EpisodeStorageInfo>
)

data class StorageCleanupPlan(
    val episodesToDelete: List<PodcastEpisode>,
    val completedDeletedCount: Int,
    val perChannelPrunedCount: Int,
    val storageLimitPrunedCount: Int,
    val estimatedBytesFreed: Long
)

object StorageRetentionPlanner {

    fun channelKeyFor(episode: PodcastEpisode): String {
        return episode.feedUrl.trim()
            .ifBlank { episode.creatorName.trim() }
            .ifBlank { episode.id }
    }

    fun buildChannelBreakdowns(
        downloadedEpisodes: List<PodcastEpisode>,
        episodeSizeBytes: (PodcastEpisode) -> Long
    ): List<ChannelStorageBreakdown> {
        return downloadedEpisodes
            .groupBy { channelKeyFor(it) }
            .map { (key, eps) ->
                val infos = eps
                    .sortedByDescending { it.pubDateMs }
                    .map { ep -> EpisodeStorageInfo(ep, episodeSizeBytes(ep).coerceAtLeast(0L)) }
                val channelName = eps.firstNotNullOfOrNull { ep ->
                    ep.creatorName.trim().takeIf { it.isNotBlank() }
                } ?: "Canal desconhecido"
                ChannelStorageBreakdown(
                    channelKey = key,
                    channelName = channelName,
                    episodeCount = infos.size,
                    totalBytes = infos.sumOf { it.sizeBytes },
                    episodes = infos
                )
            }
            .sortedWith(
                compareByDescending<ChannelStorageBreakdown> { it.totalBytes }
                    .thenByDescending { it.episodeCount }
                    .thenBy { it.channelName }
            )
    }

    fun planCleanup(
        downloadedEpisodes: List<PodcastEpisode>,
        episodeSizeBytes: (PodcastEpisode) -> Long,
        completedIds: Set<String>,
        autoDeleteCompleted: Boolean,
        maxPerChannel: Int,
        storageLimitMb: Int,
        activeEpisodeId: String? = null
    ): StorageCleanupPlan {
        if (downloadedEpisodes.isEmpty()) {
            return StorageCleanupPlan(
                episodesToDelete = emptyList(),
                completedDeletedCount = 0,
                perChannelPrunedCount = 0,
                storageLimitPrunedCount = 0,
                estimatedBytesFreed = 0L
            )
        }

        val toDelete = mutableListOf<PodcastEpisode>()
        val deletedIds = mutableSetOf<String>()
        var completedDeletedCount = 0
        var perChannelPrunedCount = 0
        var storageLimitPrunedCount = 0

        // 1. Auto-delete completed episodes (skipping the currently active playback item)
        if (autoDeleteCompleted) {
            downloadedEpisodes.forEach { ep ->
                val isCompleted = ep.isListened || ep.id in completedIds
                if (isCompleted && ep.id != activeEpisodeId && deletedIds.add(ep.id)) {
                    toDelete.add(ep)
                    completedDeletedCount++
                }
            }
        }

        // 2. Enforce per-channel limit (keep newest N per channel)
        val afterCompleted = downloadedEpisodes.filter { it.id !in deletedIds }
        if (maxPerChannel > 0) {
            afterCompleted
                .groupBy { channelKeyFor(it) }
                .values
                .forEach { channelEpisodes ->
                    if (channelEpisodes.size > maxPerChannel) {
                        val sortedKeepFirst = channelEpisodes.sortedWith(
                            compareByDescending<PodcastEpisode> { it.id == activeEpisodeId }
                                .thenByDescending { it.pubDateMs }
                                .thenByDescending { it.lastPlayedTimestamp }
                                .thenBy { it.id }
                        )
                        sortedKeepFirst.drop(maxPerChannel).forEach { pruned ->
                            if (deletedIds.add(pruned.id)) {
                                toDelete.add(pruned)
                                perChannelPrunedCount++
                            }
                        }
                    }
                }
        }

        // 3. Enforce total device storage cap (evict oldest episodes first)
        val afterChannelCap = downloadedEpisodes.filter { it.id !in deletedIds }
        if (storageLimitMb > 0) {
            val limitBytes = storageLimitMb.toLong() * 1024L * 1024L
            var currentBytes = afterChannelCap.sumOf { episodeSizeBytes(it).coerceAtLeast(0L) }
            if (currentBytes > limitBytes) {
                val oldestFirst = afterChannelCap.sortedWith(
                    compareBy<PodcastEpisode> { it.id == activeEpisodeId }
                        .thenBy { it.pubDateMs }
                        .thenBy { it.lastPlayedTimestamp }
                        .thenBy { it.id }
                )
                for (candidate in oldestFirst) {
                    if (currentBytes <= limitBytes) break
                    if (candidate.id == activeEpisodeId) continue
                    val size = episodeSizeBytes(candidate).coerceAtLeast(0L)
                    if (deletedIds.add(candidate.id)) {
                        toDelete.add(candidate)
                        storageLimitPrunedCount++
                        currentBytes = (currentBytes - size).coerceAtLeast(0L)
                    }
                }
            }
        }

        val freedBytes = toDelete.sumOf { episodeSizeBytes(it).coerceAtLeast(0L) }
        return StorageCleanupPlan(
            episodesToDelete = toDelete,
            completedDeletedCount = completedDeletedCount,
            perChannelPrunedCount = perChannelPrunedCount,
            storageLimitPrunedCount = storageLimitPrunedCount,
            estimatedBytesFreed = freedBytes
        )
    }

    fun selectEpisodesForAutoDownload(
        subscribedChannelFeeds: Set<String>,
        allEpisodes: List<PodcastEpisode>,
        alreadyDownloadedIds: Set<String>,
        completedIds: Set<String>,
        failedIds: Set<String>,
        maxPerChannel: Int,
        autoDeleteCompleted: Boolean
    ): List<PodcastEpisode> {
        if (subscribedChannelFeeds.isEmpty()) return emptyList()
        val effectiveCap = if (maxPerChannel > 0) maxPerChannel else 3

        return allEpisodes
            .asSequence()
            .filter { ep ->
                ep.feedUrl in subscribedChannelFeeds &&
                    ep.audioUrl.trim().let { it.startsWith("http://") || it.startsWith("https://") }
            }
            .groupBy { it.feedUrl }
            .values
            .flatMap { channelEpisodes ->
                channelEpisodes
                    .sortedWith(
                        compareByDescending<PodcastEpisode> { it.pubDateMs }
                            .thenBy { it.id }
                    )
                    .filter { ep ->
                        !autoDeleteCompleted || (!ep.isListened && ep.id !in completedIds)
                    }
                    .take(effectiveCap)
                    .filter { ep ->
                        ep.id !in alreadyDownloadedIds && ep.id !in failedIds
                    }
            }
            .toList()
    }
}
