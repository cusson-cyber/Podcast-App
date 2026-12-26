package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import android.widget.Toast
import com.example.core.config.AppConfig
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.data.repository.CloudSyncRepository
import com.example.data.rss.OpmlManager
import com.example.data.rss.PodcastUrlResolver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL

internal class CastMediaImportDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val setLoadingAudio: (Boolean) -> Unit,
    private val playEpisode: (PodcastEpisode, Boolean) -> Unit,
    private val parseRssFeedNetwork: suspend (String) -> List<PodcastEpisode>
) {
    private val _isImportingOpml = MutableStateFlow(false)
    val isImportingOpml: StateFlow<Boolean> = _isImportingOpml.asStateFlow()

    private val _isExportingOpml = MutableStateFlow(false)
    val isExportingOpml: StateFlow<Boolean> = _isExportingOpml.asStateFlow()

    fun addAndPlayYoutubeVideo(urlOrId: String, context: Context) {
        scope.launch(Dispatchers.IO) {
            setLoadingAudio(true)
            val videoId = extractYoutubeVideoId(urlOrId)
            if (videoId == null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Link do YouTube inválido!", Toast.LENGTH_SHORT).show()
                    setLoadingAudio(false)
                }
                return@launch
            }

            val details = fetchYoutubeVideoDetailsOembed(videoId)
            val title = details?.first ?: "Vídeo do YouTube"
            val author = details?.second ?: "Canal do YouTube"
            val thumbnail = details?.third ?: "${AppConfig.youtubeThumbnailBaseUrl}$videoId/hqdefault.jpg"
            val streamUrl = fetchYoutubeAudioStream(videoId)

            val watchBase = AppConfig.youtubeWatchBaseUrl
            val newEpisode = PodcastEpisode(
                id = "yt_$videoId",
                title = title,
                description = "Conteúdo real importado via busca em tempo real do YouTube. Respeitamos todos os direitos autorais, redirecionando para a reprodução integral na plataforma original.",
                creatorName = author,
                creatorAvatar = thumbnail,
                topic = "YouTube Busca",
                audioUrl = streamUrl,
                cutStartMs = 0L,
                cutEndMs = 180000L,
                fullDuration = "15:00",
                fullDurationMs = 900000L,
                cutDuration = "3:00",
                youtubeUrl = "$watchBase$videoId",
                likesCount = 285,
                sharesCount = 54,
                tipsCount = 10,
                summaryText = null
            )

            repository.insertEpisode(newEpisode)

            withContext(Dispatchers.Main) {
                playEpisode(newEpisode, true)
                Toast.makeText(context, "Importado e reproduzindo: $title", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun addAndPlayRssFeed(url: String, context: Context) {
        scope.launch(Dispatchers.IO) {
            setLoadingAudio(true)
            try {
                val episodes = parseRssFeedNetwork(url)
                if (episodes.isNotEmpty()) {
                    for (ep in episodes.take(15)) {
                        repository.insertEpisode(ep)
                    }
                    val latestEp = episodes.first()
                    withContext(Dispatchers.Main) {
                        playEpisode(latestEp, true)
                        Toast.makeText(context, "Feed RSS importado! Reproduzindo: ${latestEp.title}", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Nenhum episódio encontrado neste feed RSS.", Toast.LENGTH_SHORT).show()
                        setLoadingAudio(false)
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Erro ao processar ou ler feed RSS.", Toast.LENGTH_SHORT).show()
                    setLoadingAudio(false)
                }
            }
        }
    }

    private fun extractYoutubeVideoId(url: String): String? {
        if (url.length in 11..12 && !url.contains("/")) return url
        val patterns = listOf(
            "v=([a-zA-Z0-9_-]{11})",
            "be/([a-zA-Z0-9_-]{11})",
            "embed/([a-zA-Z0-9_-]{11})",
            "shorts/([a-zA-Z0-9_-]{11})"
        )
        for (pattern in patterns) {
            val match = pattern.toRegex().find(url)
            if (match != null) return match.groupValues[1]
        }
        return null
    }

    private suspend fun fetchYoutubeVideoDetailsOembed(videoId: String): Triple<String, String, String>? {
        return withContext(Dispatchers.IO) {
            try {
                val url = URL("${AppConfig.youtubeOembedUrl}${AppConfig.youtubeWatchBaseUrl}$videoId&format=json")
                val connection = url.openConnection() as HttpURLConnection
                connection.requestMethod = "GET"
                connection.connectTimeout = 5000
                connection.readTimeout = 5000
                if (connection.responseCode == 200) {
                    val jsonText = connection.inputStream.bufferedReader().use { it.readText() }
                    val title = "\"title\"\\s*:\\s*\"([^\"]+)\"".toRegex().find(jsonText)?.groupValues?.get(1) ?: "Vídeo do YouTube"
                    val author = "\"author_name\"\\s*:\\s*\"([^\"]+)\"".toRegex().find(jsonText)?.groupValues?.get(1) ?: "YouTube Creator"
                    val thumbnail = "\"thumbnail_url\"\\s*:\\s*\"([^\"]+)\"".toRegex().find(jsonText)?.groupValues?.get(1)
                        ?: "${AppConfig.youtubeThumbnailBaseUrl}$videoId/hqdefault.jpg"
                    Triple(decodeUnicodeEscapes(title), decodeUnicodeEscapes(author), thumbnail)
                } else {
                    null
                }
            } catch (e: Exception) {
                e.printStackTrace()
                null
            }
        }
    }

    private suspend fun fetchYoutubeAudioStream(videoId: String): String {
        return withContext(Dispatchers.IO) {
            val instances = if (AppConfig.pipedApiInstances.isNotEmpty()) {
                AppConfig.pipedApiInstances.map { instance -> "$instance$videoId" }
            } else {
                emptyList()
            }
            for (apiUrl in instances) {
                try {
                    val connection = URL(apiUrl).openConnection() as HttpURLConnection
                    connection.requestMethod = "GET"
                    connection.connectTimeout = 4000
                    connection.readTimeout = 4000
                    if (connection.responseCode == 200) {
                        val jsonText = connection.inputStream.bufferedReader().use { it.readText() }
                        val matches = "\"url\"\\s*:\\s*\"([^\"]+)\"".toRegex().findAll(jsonText).map { it.groupValues[1] }.toList()
                        val streamUrl = matches.find { it.contains("googlevideo.com") || it.contains("/videoplayback") }
                            ?: matches.firstOrNull()
                        if (streamUrl != null) {
                            val decodedUrl = decodeUnicodeEscapes(streamUrl).replace("\\/", "/")
                            if (decodedUrl.startsWith("http")) return@withContext decodedUrl
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            val domains = AppConfig.pipedInstances
            val fallbackDomain = if (domains.isNotEmpty()) domains.first() else ""
            val path = AppConfig.pipedLatestVersionPath
            if (fallbackDomain.isNotEmpty() && path.isNotEmpty()) {
                "https://$fallbackDomain/$path$videoId&itag=140"
            } else {
                ""
            }
        }
    }

    fun importOpmlFromUri(
        context: Context,
        uri: Uri,
        onResult: (Result<CastViewModel.OpmlImportSummary>) -> Unit
    ) {
        if (_isImportingOpml.value) return
        scope.launch(Dispatchers.IO) {
            _isImportingOpml.value = true
            try {
                val content = context.contentResolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader(Charsets.UTF_8).readText()
                } ?: throw IllegalStateException("Não foi possível ler o ficheiro selecionado.")

                val entries = OpmlManager.parseOpml(content)
                if (entries.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        onResult(Result.failure(IllegalArgumentException("Nenhum feed RSS válido encontrado no ficheiro OPML.")))
                    }
                    return@launch
                }

                val existingSubscribedUrls = repository.allSubscribedChannels.first()
                    .map { it.feedUrl.trim().lowercase() }
                    .toSet()

                var alreadyCount = 0
                val newEntries = entries.filter { entry ->
                    val already = existingSubscribedUrls.contains(entry.feedUrl.trim().lowercase())
                    if (already) alreadyCount++
                    !already
                }

                val semaphore = Semaphore(4)
                val cloudSync = CloudSyncRepository.getInstance(application)
                val results = coroutineScope {
                    newEntries.map { entry ->
                        async {
                            semaphore.withPermit {
                                try {
                                    val resolvedUrl = withTimeoutOrNull(8_000L) {
                                        PodcastUrlResolver.resolvePodcastUrl(entry.feedUrl)
                                    }?.takeIf { it.isNotBlank() } ?: entry.feedUrl

                                    val fetched = withTimeoutOrNull(12_000L) {
                                        repository.fetchChannelFromRss(resolvedUrl)
                                    }

                                    val candidateChannel = if (fetched != null) {
                                        fetched.copy(
                                            title = if (fetched.title.isBlank() || fetched.title == "Podcast" || fetched.title == "Podcast RSS") {
                                                entry.title
                                            } else {
                                                fetched.title
                                            },
                                            category = if (entry.category.isNotBlank() && entry.category != "Podcast") {
                                                entry.category
                                            } else {
                                                fetched.category
                                            },
                                            isSubscribed = true
                                        )
                                    } else {
                                        PodcastChannel(
                                            feedUrl = entry.feedUrl,
                                            channelId = entry.feedUrl,
                                            title = entry.title,
                                            description = "Importado via OPML",
                                            imageUrl = "",
                                            category = entry.category,
                                            isSubscribed = true
                                        )
                                    }

                                    val saved = repository.subscribeChannel(candidateChannel)
                                    runCatching { cloudSync.subscribePodcast(saved) }
                                    true
                                } catch (e: Exception) {
                                    Log.w("CastViewModel", "Falha ao importar feed OPML: ${entry.feedUrl}", e)
                                    false
                                }
                            }
                        }
                    }.awaitAll()
                }

                val importedCount = results.count { it }
                val failedCount = results.count { !it }
                val summary = CastViewModel.OpmlImportSummary(
                    totalFound = entries.size,
                    importedCount = importedCount,
                    alreadySubscribedCount = alreadyCount,
                    failedCount = failedCount
                )
                withContext(Dispatchers.Main) {
                    onResult(Result.success(summary))
                }
            } catch (e: Exception) {
                Log.e("CastViewModel", "Erro na importação OPML", e)
                withContext(Dispatchers.Main) {
                    onResult(Result.failure(e))
                }
            } finally {
                _isImportingOpml.value = false
            }
        }
    }

    fun exportOpmlToUri(
        context: Context,
        uri: Uri,
        onResult: (Result<Int>) -> Unit
    ) {
        if (_isExportingOpml.value) return
        scope.launch(Dispatchers.IO) {
            _isExportingOpml.value = true
            try {
                val channels = repository.allSubscribedChannels.first()
                if (channels.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        onResult(Result.failure(IllegalStateException("Não existem assinaturas para exportar.")))
                    }
                    return@launch
                }
                val opmlXml = OpmlManager.generateOpml(channels)
                val outputStream = context.contentResolver.openOutputStream(uri)
                    ?: throw IllegalStateException("Não foi possível escrever no ficheiro de destino.")
                outputStream.use { stream ->
                    stream.write(opmlXml.toByteArray(Charsets.UTF_8))
                    stream.flush()
                }
                withContext(Dispatchers.Main) {
                    onResult(Result.success(channels.size))
                }
            } catch (e: Exception) {
                Log.e("CastViewModel", "Erro na exportação OPML", e)
                withContext(Dispatchers.Main) {
                    onResult(Result.failure(e))
                }
            } finally {
                _isExportingOpml.value = false
            }
        }
    }

    fun subscribeManualRssFeed(
        rawUrl: String,
        onResult: (Result<PodcastChannel>) -> Unit
    ) {
        scope.launch(Dispatchers.IO) {
            try {
                val normalized = OpmlManager.normalizeManualRssUrl(rawUrl)
                if (normalized.isBlank()) {
                    withContext(Dispatchers.Main) {
                        onResult(Result.failure(IllegalArgumentException("Insira um link RSS válido (ex.: https://exemplo.com/feed.xml).")))
                    }
                    return@launch
                }
                val resolvedUrl = withTimeoutOrNull(12_000L) {
                    PodcastUrlResolver.resolvePodcastUrl(normalized)
                }?.takeIf { it.isNotBlank() } ?: normalized

                val channel = withTimeoutOrNull(15_000L) {
                    repository.fetchChannelFromRss(resolvedUrl)
                } ?: throw IllegalStateException("Não foi possível ler episódios deste link RSS.")

                val saved = repository.subscribeChannel(channel.copy(isSubscribed = true))
                runCatching { CloudSyncRepository.getInstance(application).subscribePodcast(saved) }
                withContext(Dispatchers.Main) {
                    onResult(Result.success(saved))
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onResult(Result.failure(e))
                }
            }
        }
    }

    private fun decodeUnicodeEscapes(input: String): String {
        return try {
            "\\\\u([0-9a-fA-F]{4})".toRegex().replace(input) { matchResult ->
                matchResult.groupValues[1].toInt(16).toChar().toString()
            }
        } catch (_: Exception) {
            input
        }
    }
}
