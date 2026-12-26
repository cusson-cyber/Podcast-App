package com.example.core.player

import android.content.Context
import android.net.Uri
import com.example.core.config.AppConfig
import com.example.data.database.PodcastEpisode
import com.example.data.repository.DownloadManager
import com.example.data.rss.PodcastUrlResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

internal object PlaybackStreamResolver {

    suspend fun resolvePlayableAudioUrl(
        context: Context,
        episode: PodcastEpisode,
        attempt: Int
    ): String {
        val dm = DownloadManager(context.applicationContext)
        val localFile = episode.localFilePath
            ?.takeIf { it.isNotBlank() }
            ?.let { File(it) }
            ?.takeIf { it.exists() && it.length() > 0L }
            ?: dm.getLocalFileForEpisode(episode.id).takeIf { it.exists() && it.length() > 0L }
            ?: runCatching {
                com.example.data.database.AppDatabase.getDatabase(context.applicationContext)
                    .episodeDao()
                    .getEpisodeById(episode.id)
                    ?.localFilePath
                    ?.takeIf { it.isNotBlank() }
                    ?.let { File(it) }
                    ?.takeIf { it.exists() && it.length() > 0L }
            }.getOrNull()

        if (localFile != null) {
            return Uri.fromFile(localFile).toString()
        }

        val isYoutube = episode.id.startsWith("yt_") ||
            AppConfig.pipedInstances.any { episode.audioUrl.contains(it) } ||
            episode.youtubeUrl.contains("youtube.com") ||
            episode.youtubeUrl.contains("youtu.be")

        if (isYoutube) {
            val videoId = if (episode.id.startsWith("yt_")) {
                episode.id.substring(3)
            } else {
                extractYoutubeVideoId(episode.audioUrl) ?: extractYoutubeVideoId(episode.youtubeUrl)
            }
            if (videoId != null) {
                val fallbackDomain = AppConfig.pipedInstances.firstOrNull().orEmpty()
                val path = AppConfig.pipedLatestVersionPath
                val fallbackUrl = if (fallbackDomain.isNotEmpty() && path.isNotEmpty()) {
                    "https://$fallbackDomain/$path$videoId&itag=140"
                } else {
                    episode.audioUrl
                }
                return if (attempt == 2) {
                    fetchYoutubeAudioFromCobalt(videoId) ?: getUrlForAttempt(fallbackUrl, attempt)
                } else {
                    getUrlForAttempt(fallbackUrl, attempt)
                }
            }
            return getUrlForAttempt(episode.audioUrl, attempt)
        }

        val candidateUrl = episode.audioUrl.trim().ifBlank {
            com.example.data.api.AppleIdAndUrlHelper.resolveEpisodeAudioFallback(episode).orEmpty()
        }
        if (candidateUrl.isBlank()) return ""

        // Resolve audio URL in case it is a landing page on first attempt (ignoring signed query strings)
        return if (attempt == 0 && !PodcastUrlResolver.hasDirectAudioExtension(candidateUrl)) {
            PodcastUrlResolver.resolveAudioUrl(candidateUrl)
        } else {
            candidateUrl
        }
    }

    private fun extractYoutubeVideoId(url: String): String? {
        val pattern = "(?i)(?:youtube\\.com\\/(?:[^\\/]+\\/.+\\/|(?:v|e(?:mbed)?)\\/|.*[?&]v=)|youtu\\.be\\/)([^\"&?\\/\\s]{11})".toRegex()
        return pattern.find(url)?.groupValues?.get(1)
    }

    private fun getUrlForAttempt(originalUrl: String, attempt: Int): String {
        val domains = AppConfig.pipedInstances
        if (domains.isEmpty()) return originalUrl

        val isPipedOrLatest = domains.any { originalUrl.contains(it) } || originalUrl.contains("latest_version")
        if (isPipedOrLatest) {
            val index = attempt % domains.size
            val baseHost = try {
                URI(originalUrl).host ?: domains.first()
            } catch (_: Exception) {
                domains.first()
            }
            return originalUrl.replace(baseHost, domains[index])
        }
        return originalUrl
    }

    private suspend fun fetchYoutubeAudioFromCobalt(videoId: String): String? {
        val cobaltUrl = AppConfig.cobaltApiUrl
        return withContext(Dispatchers.IO) {
            try {
                val url = URL(cobaltUrl)
                val connection = url.openConnection() as HttpURLConnection
                connection.requestMethod = "POST"
                connection.setRequestProperty("Accept", "application/json")
                connection.setRequestProperty("Content-Type", "application/json")
                connection.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/91.0.4472.124 Safari/537.36"
                )
                connection.connectTimeout = 10000
                connection.readTimeout = 10000
                connection.doOutput = true

                val watchBase = AppConfig.youtubeWatchBaseUrl
                val jsonInputString = "{\"url\":\"$watchBase$videoId\",\"isAudioOnly\":true,\"audioFormat\":\"mp3\"}"
                connection.outputStream.use { os ->
                    val input = jsonInputString.toByteArray(charset("utf-8"))
                    os.write(input, 0, input.size)
                }

                if (connection.responseCode == 200) {
                    val responseText = connection.inputStream.bufferedReader().use { it.readText() }
                    val urlRegex = "\"url\"\\s*:\\s*\"([^\"]+)\"".toRegex()
                    val match = urlRegex.find(responseText)
                    if (match != null) {
                        return@withContext match.groupValues[1].replace("\\/", "/")
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
            null
        }
    }
}
