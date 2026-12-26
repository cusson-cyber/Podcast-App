package com.example.data.repository

import android.util.Log
import com.example.data.database.EpisodeDao
import com.example.data.database.EpisodeTriageState
import com.example.data.database.NewEpisodeRouting
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastChannelDao
import com.example.data.database.PodcastEpisode
import com.example.data.database.PodcastPlaybackProfileDao
import com.example.data.network.NetworkClient
import com.example.data.rss.LydraRssResolver
import com.example.data.rss.RssParser
import com.example.data.rss.UrlSanitizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.Request

internal object CastRssSyncHelper {

    suspend fun fetchChannelFromRss(
        feedUrl: String,
        rssParser: RssParser,
        podcastChannelDao: PodcastChannelDao,
        episodeDao: EpisodeDao
    ): PodcastChannel? = withContext(Dispatchers.IO) {
        try {
            val resolvedUrl = LydraRssResolver.resolveRssUrl(feedUrl)
            val xmlText = fetchXmlWithTimeout(resolvedUrl) ?: return@withContext null
            if (xmlText.isBlank() || xmlText.trim() == "[]") return@withContext null

            val parseResult = rssParser.parseResult(xmlText, feedUrl)
            val variants = com.example.data.api.AppleIdAndUrlHelper.normalizeFeedUrlVariants(feedUrl) +
                com.example.data.api.AppleIdAndUrlHelper.normalizeFeedUrlVariants(resolvedUrl)
            val existing = variants.distinct().firstNotNullOfOrNull { podcastChannelDao.getChannelByUrl(it) }

            val mergedChannel = parseResult.channel.copy(
                channelId = existing?.channelId?.takeIf { it.isNotBlank() } ?: parseResult.channel.channelId,
                title = if (existing != null && existing.title.isNotBlank() && existing.title != "Podcast" && existing.title != "Podcast RSS") {
                    existing.title
                } else {
                    parseResult.channel.title
                },
                description = if (existing != null && existing.description.isNotBlank() && !existing.description.startsWith("Por ")) {
                    existing.description
                } else {
                    parseResult.channel.description
                },
                imageUrl = existing?.imageUrl?.takeIf { it.isNotBlank() } ?: parseResult.channel.imageUrl,
                rssImageUrl = parseResult.channel.rssImageUrl.ifBlank { existing?.rssImageUrl ?: "" },
                category = existing?.category?.takeIf { it.isNotBlank() && it != "Podcast" } ?: parseResult.channel.category,
                isSubscribed = existing?.isSubscribed ?: false,
                region = existing?.region ?: parseResult.channel.region,
                authorityScore = maxOf(existing?.authorityScore ?: 0, 100),
                lastUpdatedTimestamp = System.currentTimeMillis()
            )
            val resolvedMergedChannel = mergedChannel.copy(
                feedUrl = feedUrl.ifBlank { resolvedUrl }
            )
            if (resolvedMergedChannel.feedUrl.isNotBlank()) {
                podcastChannelDao.upsertChannel(resolvedMergedChannel)
            }
            if (parseResult.episodes.isNotEmpty()) {
                val bestImage = resolvedMergedChannel.displayImageUrl
                val enrichedEpisodes = parseResult.episodes.take(30).map { ep ->
                    ep.copy(
                        feedUrl = resolvedMergedChannel.feedUrl,
                        creatorAvatar = ep.creatorAvatar.ifBlank { bestImage }
                    )
                }
                upsertEpisodesPreservingUserState(episodeDao, enrichedEpisodes)
            }
            return@withContext resolvedMergedChannel
        } catch (e: Exception) {
            Log.e("CastRepository", "Erro ao buscar canal RSS: $feedUrl", e)
        }
        null
    }

    suspend fun fetchAndParseRssFeed(
        rssParser: RssParser,
        feedUrl: String,
        topic: String,
        defaultCreator: String,
        fallbackImage: String,
        language: String = "Português"
    ): List<PodcastEpisode> = withContext(Dispatchers.IO) {
        val resolvedUrl = runCatching { LydraRssResolver.resolveRssUrl(feedUrl) }.getOrDefault(feedUrl)
        val xmlText = fetchXmlWithTimeout(resolvedUrl)
        if (xmlText.isNullOrBlank() || xmlText.trim() == "[]") return@withContext emptyList()

        try {
            val parseResult = rssParser.parseResult(xmlText, feedUrl)
            return@withContext parseResult.episodes.map { ep ->
                ep.copy(
                    topic = if (ep.topic.isBlank() || ep.topic == "Podcast") topic else ep.topic,
                    creatorName = if (ep.creatorName.isBlank() || ep.creatorName == "Autor Desconhecido") defaultCreator else ep.creatorName,
                    creatorAvatar = if (ep.creatorAvatar.isBlank()) fallbackImage else ep.creatorAvatar,
                    language = language
                )
            }.take(15)
        } catch (e: Exception) {
            Log.e("CastRepository", "Erro ao buscar feed RSS: $feedUrl", e)
        }
        emptyList()
    }

    suspend fun syncEpisodesFromFeeds(
        feeds: List<CastRepository.RssFeedItem>,
        rssParser: RssParser,
        podcastChannelDao: PodcastChannelDao,
        episodeDao: EpisodeDao
    ) {
        withContext(Dispatchers.IO) {
            coroutineScope {
                feeds.map { feed ->
                    async {
                        try {
                            val xml = fetchXmlWithTimeout(feed.url)
                            if (xml != null) {
                                val result = rssParser.parseResult(xml, feed.url)
                                val channel = result.channel.copy(
                                    category = feed.category,
                                    language = feed.language,
                                    isSubscribed = false
                                )
                                podcastChannelDao.upsertChannel(channel)
                                upsertEpisodesPreservingUserState(episodeDao, result.episodes)
                            }
                        } catch (e: Exception) {
                            Log.e("CastRepository", "Error syncing feed ${feed.url}: ${e.message}")
                        }
                    }
                }.awaitAll()
            }
        }
    }

    suspend fun refreshLibraryData(
        rssParser: RssParser,
        podcastChannelDao: PodcastChannelDao,
        episodeDao: EpisodeDao,
        profileDao: PodcastPlaybackProfileDao? = null,
        onAutoRoutedEpisodes: (playNext: List<PodcastEpisode>, playLast: List<PodcastEpisode>) -> Unit = { _, _ -> }
    ) {
        withContext(Dispatchers.IO) {
            val channels = podcastChannelDao.getSubscribedChannels().first()
            val profilesByKey = runCatching {
                profileDao?.observeAll()?.first()?.associateBy {
                    UrlSanitizer.normalizeFeedUrlKey(it.feedUrl).ifBlank { it.feedUrl }
                }.orEmpty()
            }.getOrDefault(emptyMap())
            val autoPlayNext = java.util.Collections.synchronizedList(mutableListOf<PodcastEpisode>())
            val autoPlayLast = java.util.Collections.synchronizedList(mutableListOf<PodcastEpisode>())

            coroutineScope {
                channels.map { channel ->
                    async {
                        try {
                            val resolved = runCatching { LydraRssResolver.resolveRssUrl(channel.feedUrl) }
                                .getOrDefault(channel.feedUrl)
                            val xml = fetchXmlWithTimeout(resolved)
                            if (xml != null) {
                                val result = rssParser.parseResult(xml, channel.feedUrl)
                                val parsed = result.channel
                                val updatedChannel = channel.copy(
                                    rssImageUrl = parsed.rssImageUrl.ifBlank { channel.rssImageUrl },
                                    title = if (channel.title.isBlank() || channel.title == "Podcast") parsed.title else channel.title,
                                    description = if (channel.description.isBlank()) parsed.description else channel.description,
                                    isSubscribed = true,
                                    lastEpisodePubDateMs = maxOf(channel.lastEpisodePubDateMs, parsed.lastEpisodePubDateMs)
                                )
                                podcastChannelDao.upsertChannel(updatedChannel)
                                val bestImage = updatedChannel.displayImageUrl
                                val normalizedKey = UrlSanitizer.normalizeFeedUrlKey(channel.feedUrl).ifBlank { channel.feedUrl }
                                val routing = NewEpisodeRouting.fromStorage(profilesByKey[normalizedKey]?.newEpisodeRouting)
                                val incoming = result.episodes.map { ep ->
                                    ep.copy(
                                        feedUrl = channel.feedUrl,
                                        creatorAvatar = ep.creatorAvatar.ifBlank { bestImage }
                                    )
                                }
                                val routed = upsertEpisodesPreservingUserState(
                                    episodeDao = episodeDao,
                                    episodes = incoming,
                                    newEpisodeRouting = routing
                                )
                                if (routed.isNotEmpty()) {
                                    when (routing) {
                                        NewEpisodeRouting.PLAY_NEXT -> autoPlayNext.addAll(routed)
                                        NewEpisodeRouting.PLAY_LAST -> autoPlayLast.addAll(routed)
                                        else -> Unit
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            if (e is kotlinx.coroutines.CancellationException) throw e
                            Log.e("CastRepository", "Error refreshing channel ${channel.feedUrl}: ${e.message}")
                        }
                    }
                }.awaitAll()
            }
            if (autoPlayNext.isNotEmpty() || autoPlayLast.isNotEmpty()) {
                onAutoRoutedEpisodes(
                    autoPlayNext.distinctBy { it.id }.sortedBy { it.pubDateMs },
                    autoPlayLast.distinctBy { it.id }.sortedByDescending { it.pubDateMs }
                )
            }
        }
    }

    suspend fun upsertEpisodesPreservingUserState(
        episodeDao: EpisodeDao,
        episodes: List<PodcastEpisode>,
        newEpisodeRouting: NewEpisodeRouting? = null
    ): List<PodcastEpisode> {
        if (episodes.isEmpty()) return emptyList()
        val distinctIncoming = episodes.distinctBy { it.id }
        val existingById = HashMap<String, PodcastEpisode>(distinctIncoming.size)
        distinctIncoming.map { it.id }.filter { it.isNotBlank() }.chunked(400).forEach { chunk ->
            episodeDao.getEpisodesByIds(chunk).forEach { existing ->
                existingById[existing.id] = existing
            }
        }
        val nowMs = System.currentTimeMillis()
        val newlyRouted = mutableListOf<PodcastEpisode>()
        val targetNewTriageState = when (newEpisodeRouting) {
            NewEpisodeRouting.INBOX -> EpisodeTriageState.INBOX.storageValue
            NewEpisodeRouting.PLAY_NEXT, NewEpisodeRouting.PLAY_LAST -> EpisodeTriageState.QUEUED.storageValue
            NewEpisodeRouting.ARCHIVE -> EpisodeTriageState.ARCHIVED.storageValue
            null -> null
        }

        val merged = distinctIncoming.map { ep ->
            val existing = existingById[ep.id]
            if (existing == null) {
                if (targetNewTriageState != null && !ep.isListened) {
                    val routedEp = ep.copy(triageState = targetNewTriageState, triagedAtMs = nowMs)
                    newlyRouted.add(routedEp)
                    routedEp
                } else {
                    ep
                }
            } else {
                ep.copy(
                    playbackPositionMs = maxOf(ep.playbackPositionMs, existing.playbackPositionMs),
                    lastPlayedTimestamp = maxOf(ep.lastPlayedTimestamp, existing.lastPlayedTimestamp),
                    isListened = ep.isListened || existing.isListened,
                    isLiked = ep.isLiked || existing.isLiked,
                    likesCount = maxOf(ep.likesCount, existing.likesCount),
                    isSavedForOffline = ep.isSavedForOffline || existing.isSavedForOffline,
                    isDownloaded = ep.isDownloaded || existing.isDownloaded,
                    localFilePath = existing.localFilePath?.takeIf { it.isNotBlank() } ?: ep.localFilePath,
                    summaryText = existing.summaryText?.takeIf { it.isNotBlank() } ?: ep.summaryText,
                    chaptersJson = ep.chaptersJson.ifBlank { existing.chaptersJson },
                    fullDurationMs = if (existing.fullDurationMs > 0L && ep.fullDurationMs <= 0L) {
                        existing.fullDurationMs
                    } else {
                        ep.fullDurationMs
                    },
                    feedUrl = ep.feedUrl.ifBlank { existing.feedUrl },
                    triageState = existing.triageState,
                    triagedAtMs = existing.triagedAtMs
                )
            }
        }
        episodeDao.insertEpisodes(merged)
        return newlyRouted
    }

    private suspend fun fetchXmlWithTimeout(urlStr: String, depth: Int = 0): String? = withContext(Dispatchers.IO) {
        val trimmed = urlStr.trim()
        val sanitized = UrlSanitizer.sanitizeUrl(trimmed)
        if (sanitized.isBlank() || depth > 1) return@withContext null

        val candidates = if (trimmed.startsWith("http://", ignoreCase = true) && trimmed != sanitized) {
            listOf(sanitized, trimmed)
        } else {
            listOf(sanitized)
        }

        for (targetUrl in candidates) {
            try {
                val request = Request.Builder()
                    .url(targetUrl)
                    .header("Accept", "application/rss+xml, application/xml, text/xml;q=0.9, */*;q=0.5")
                    .build()

                NetworkClient.executeWithRetry(request).use { response ->
                    val finalUrl = response.request.url.toString()
                    val contentType = response.body?.contentType()?.toString()?.lowercase().orEmpty()
                    val bodyString = response.body?.string().orEmpty()

                    if (!response.isSuccessful) {
                        return@use null
                    }

                    val isHtml = contentType.contains("text/html") ||
                        bodyString.trimStart().startsWith("<!DOCTYPE html", ignoreCase = true) ||
                        bodyString.trimStart().startsWith("<html", ignoreCase = true)

                    if (isHtml && !bodyString.contains("<?xml") && !bodyString.contains("<rss") && !bodyString.contains("<feed")) {
                        val alternateUrl = LydraRssResolver.extractRssFromHtml(bodyString, finalUrl)
                        if (alternateUrl.isNotBlank() && alternateUrl != targetUrl) {
                            LydraRssResolver.cacheResolvedUrl(targetUrl, alternateUrl)
                            return@withContext fetchXmlWithTimeout(alternateUrl, depth + 1)
                        }
                        return@use null
                    }
                    return@withContext bodyString
                }
            } catch (e: Exception) {
                Log.w("CastRepository", "Error fetching XML from $targetUrl: ${e.message}")
            }
        }
        null
    }
}
