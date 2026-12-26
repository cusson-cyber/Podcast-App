package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.database.AppDatabase
import com.example.data.database.CuratedFeedEntity
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.model.CuratedFeedItem
import com.example.data.network.NetworkClient
import com.example.data.rss.PodcastUrlResolver
import com.example.data.rss.RssParser
import com.example.data.rss.UrlSanitizer
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Request

/**
 * Repositório Exclusivo LydraSheetRepository
 *
 * Conecta a aplicação LydraCast ao Google Sheets público em formato CSV como a
 * ÚNICA fonte de verdade e dados da aplicação (removendo qualquer fonte estática ou mockada).
 *
 * ID da planilha: 1eF_d9jVFSVQoPFJPClUX4MtoO4pF_ZJ-wU-HcQ45-zY
 * Exportação CSV: https://docs.google.com/spreadsheets/d/1eF_d9jVFSVQoPFJPClUX4MtoO4pF_ZJ-wU-HcQ45-zY/export?format=csv
 */
class LydraSheetRepository(context: Context) {

    private val db = AppDatabase.getDatabase(context.applicationContext)
    private val curatedFeedDao = db.curatedFeedDao()
    private val podcastChannelDao = db.podcastChannelDao()
    private val episodeDao = db.episodeDao()
    private val rssParser = RssParser()

    private val _sheetItems = MutableStateFlow<List<CuratedFeedItem>>(emptyList())
    val sheetItems: StateFlow<List<CuratedFeedItem>> = _sheetItems.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncTimestamp = MutableStateFlow(0L)
    val lastSyncTimestamp: StateFlow<Long> = _lastSyncTimestamp.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    val categories: StateFlow<List<String>> = _sheetItems.map { items ->
        val list = mutableListOf("Todos")
        val uniqueNames = items.map { it.categoryName.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        list.addAll(uniqueNames)
        list
    }.stateIn(CoroutineScope(Dispatchers.IO), SharingStarted.Eagerly, listOf("Todos"))

    /**
     * Retorna os canais de uma categoria específica (Room Flow).
     */
    fun getFeedsByCategory(category: String): Flow<List<PodcastChannel>> {
        return if (category == "Todos" || category.isBlank()) {
            curatedFeedDao.getChannelsByZone("")
        } else {
            curatedFeedDao.getChannelsByCategory(category)
        }
    }

    /**
     * Retorna os canais de uma secção editorial (destaques, top_charts, novos_notaveis, curadoria, destaques_locais).
     */
    fun getFeedsBySection(section: String): Flow<List<PodcastChannel>> {
        return curatedFeedDao.getChannelsByZone(section)
    }

    /**
     * Retorna todos os canais curados ativos.
     */
    fun getAllFeeds(): Flow<List<PodcastChannel>> {
        return curatedFeedDao.getAllCuratedFeeds().map { entities ->
            val urls = entities.map { it.rssUrl }.toSet()
            podcastChannelDao.getAllChannels().firstOrNull()?.filter { urls.contains(it.feedUrl) } ?: emptyList()
        }
    }

    /**
     * Faz o fetch assíncrono do CSV do Google Sheets e sincroniza a base de dados local.
     * Trata adições, edições e remoções imediatamente.
     */
    suspend fun fetchAndSyncSheet(forceRefresh: Boolean = false): Result<List<CuratedFeedItem>> = withContext(Dispatchers.IO) {
        if (_isSyncing.value && !forceRefresh) {
            Log.d(TAG, "Sincronização já em curso, reutilizando estado.")
            return@withContext Result.success(_sheetItems.value)
        }

        _isSyncing.value = true
        _syncError.value = null

        try {
            Log.d(TAG, "Iniciando download do CSV do Google Sheets via OkHttp: $CSV_EXPORT_URL")
            val rawCsv = downloadCsv(CSV_EXPORT_URL)
            if (rawCsv.isBlank()) {
                throw IllegalStateException("O CSV retornado pelo Google Sheets está vazio.")
            }

            val items = parseCsvToItems(rawCsv)
            Log.d(TAG, "CSV processado com sucesso: ${items.size} feeds curados obtidos.")

            if (items.isEmpty()) {
                throw IllegalStateException("Nenhum item válido encontrado na planilha.")
            }

            _sheetItems.value = items
            _lastSyncTimestamp.value = System.currentTimeMillis()

            // 1. Sincroniza a tabela de curadoria e canais no Room
            syncRoomWithSheetItems(items)

            // 2. Desencadeia o parse de RSS dos canais para obter artes e episódios reais
            coroutineScope {
                launch(Dispatchers.IO) {
                    refreshRssFeeds(items)
                }
            }

            Result.success(items)
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao sincronizar com Google Sheets: ${e.message}", e)
            _syncError.value = e.localizedMessage ?: "Erro ao descarregar a planilha"
            
            // Smart memory cache fallback
            val cachedItems = _sheetItems.value
            if (cachedItems.isNotEmpty()) {
                Log.d(TAG, "Utilizando cache em memória devido a falha na rede/planilha.")
                return@withContext Result.success(cachedItems)
            }
            
            Result.failure(e)
        } finally {
            _isSyncing.value = false
        }
    }

    /**
     * Sincroniza as entidades locais com a lista de itens da planilha.
     * Se uma linha foi removida na planilha, remove os feeds e episódios correspondentes.
     */
    private suspend fun syncRoomWithSheetItems(items: List<CuratedFeedItem>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val validUrls = items.map { UrlSanitizer.sanitizeUrl(it.rssUrl) }.filter { it.isNotBlank() }.distinct()

        // 1. REMOÇÕES: Podcasts apagados na planilha são eliminados da app
        try {
            curatedFeedDao.deleteFeedsNotIn(validUrls)
            podcastChannelDao.deleteUnsubscribedChannelsNotIn(validUrls)
            episodeDao.deleteEpisodesNotIn(validUrls)
            Log.d(TAG, "Limpeza de feeds obsoletos concluída.")
        } catch (e: Exception) {
            Log.w(TAG, "Aviso na remoção de feeds obsoletos: ${e.message}")
        }

        // 2. ATUALIZAÇÕES E ADIÇÕES de CuratedFeedEntity
        val entities = items.map { item ->
            val cleanUrl = UrlSanitizer.sanitizeUrl(item.rssUrl)
            CuratedFeedEntity(
                rssUrl = cleanUrl,
                categoryKey = item.categoryKey.trim(),
                category = item.categoryName.trim(),
                zones = item.sectionPlacement.trim(),
                updatedAt = now
            )
        }
        curatedFeedDao.upsertCuratedFeeds(entities)

        // 3. Garante que cada item tem um PodcastChannel base imediatamente disponível
        items.forEach { item ->
            val cleanUrl = UrlSanitizer.sanitizeUrl(item.rssUrl)
            val cleanImageUrl = UrlSanitizer.sanitizeUrl(item.imageUrl)
            val existing = podcastChannelDao.getChannelByUrl(cleanUrl)
            val baseChannel = PodcastChannel(
                feedUrl = cleanUrl,
                channelId = "lydra_${cleanUrl.hashCode()}",
                title = if (existing != null && existing.title.isNotBlank() && existing.title != "Podcast") {
                    existing.title
                } else {
                    item.podcastName.ifBlank { "Podcast" }
                },
                description = if (existing != null && existing.description.isNotBlank()) {
                    existing.description
                } else {
                    "Por ${item.author}"
                },
                imageUrl = if (cleanImageUrl.isNotBlank()) cleanImageUrl else (existing?.imageUrl ?: ""),
                rssImageUrl = existing?.rssImageUrl ?: "",
                category = item.categoryName.trim(),
                isSubscribed = existing?.isSubscribed ?: false,
                region = if (cleanUrl.contains(".pt")) "Portugal" else "Brasil",
                language = "Português",
                duration = "Longa",
                authorityScore = 150,
                lastUpdatedTimestamp = now,
                lastEpisodePubDateMs = existing?.lastEpisodePubDateMs ?: now
            )
            podcastChannelDao.upsertChannel(baseChannel)
        }
    }

    /**
     * Descarrega e analisa os feeds RSS em segundo plano para extrair os episódios mais recentes
     * e os metadados ricos (imagem em alta definição, autor real, duração, etc).
     */
    suspend fun refreshRssFeeds(items: List<CuratedFeedItem>) = withContext(Dispatchers.IO) {
        val semaphore = Semaphore(6) // Concorrência controlada para evitar estresse de rede
        val jobs = items.map { item ->
            async {
                semaphore.withPermit {
                    try {
                        val cleanRssUrl = UrlSanitizer.sanitizeUrl(item.rssUrl)
                        val resolvedUrl = PodcastUrlResolver.resolvePodcastUrl(cleanRssUrl)
                        if (resolvedUrl.isBlank()) return@withPermit

                        val xmlText = fetchRssXml(resolvedUrl)
                        if (xmlText.isNotBlank()) {
                            val parseResult = rssParser.parseResult(xmlText, cleanRssUrl)
                            val parsedChannel = parseResult.channel
                            val existing = podcastChannelDao.getChannelByUrl(cleanRssUrl)
                            val cleanSheetImage = UrlSanitizer.sanitizeUrl(item.imageUrl)

                            val updatedChannel = PodcastChannel(
                                feedUrl = cleanRssUrl,
                                channelId = "lydra_${cleanRssUrl.hashCode()}",
                                title = if (parsedChannel.title.isNotBlank() && parsedChannel.title != "Podcast RSS") parsedChannel.title else item.podcastName,
                                description = if (parsedChannel.description.isNotBlank()) parsedChannel.description else "Por ${item.author}",
                                imageUrl = if (cleanSheetImage.isNotBlank()) cleanSheetImage else (existing?.imageUrl ?: ""),
                                rssImageUrl = if (parsedChannel.rssImageUrl.isNotBlank()) parsedChannel.rssImageUrl else (existing?.rssImageUrl ?: ""),
                                category = item.categoryName.trim(),
                                isSubscribed = existing?.isSubscribed ?: false,
                                region = if (cleanRssUrl.contains(".pt")) "Portugal" else "Brasil",
                                language = parsedChannel.language.ifBlank { "Português" },
                                duration = parsedChannel.duration,
                                authorityScore = 180,
                                lastUpdatedTimestamp = System.currentTimeMillis(),
                                lastEpisodePubDateMs = parsedChannel.lastEpisodePubDateMs
                            )
                            podcastChannelDao.upsertChannel(updatedChannel)

                            if (parseResult.episodes.isNotEmpty()) {
                                val enrichedEpisodes = parseResult.episodes.map { ep ->
                                    val bestImage = updatedChannel.displayImageUrl
                                    ep.copy(
                                        topic = item.categoryName.trim(),
                                        creatorName = if (ep.creatorName.isNotBlank() && ep.creatorName != "Autor Desconhecido") {
                                            ep.creatorName
                                        } else {
                                            item.author
                                        },
                                        creatorAvatar = if (ep.creatorAvatar.isNotBlank()) ep.creatorAvatar else bestImage,
                                        feedUrl = cleanRssUrl
                                    )
                                }
                                episodeDao.insertEpisodes(enrichedEpisodes)
                            }
                        }
                    } catch (e: Exception) {
                        Log.e("LydraCast_RSS", "Falha ao obter RSS de ${item.podcastName} (${item.rssUrl}): ${e.message}", e)
                    }
                }
            }
        }
        jobs.awaitAll()
        Log.d(TAG, "Atualização de RSS dos feeds da planilha concluída.")
    }

    /**
     * Download HTTP resiliente do CSV utilizando OkHttpClient centralizado.
     */
    private fun downloadCsv(urlString: String): String {
        val request = Request.Builder()
            .url(urlString)
            .header("Accept", "text/csv, text/plain, */*")
            .build()

        NetworkClient.okHttpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Servidor do Google Sheets respondeu com HTTP ${response.code}")
            }
            return response.body?.string().orEmpty()
        }
    }

    /**
     * Download HTTP de feed XML/RSS utilizando OkHttpClient centralizado.
     */
    private fun fetchRssXml(feedUrl: String): String {
        val sanitizedFeedUrl = UrlSanitizer.sanitizeUrl(feedUrl)
        if (sanitizedFeedUrl.isBlank()) return ""

        try {
            val request = Request.Builder()
                .url(sanitizedFeedUrl)
                .header("Accept", "application/rss+xml, application/xml, text/xml, */*")
                .build()

            NetworkClient.okHttpClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    return response.body?.string().orEmpty()
                } else {
                    Log.w("LydraCast_RSS", "HTTP ${response.code} ao obter XML de $sanitizedFeedUrl")
                }
            }
        } catch (e: Exception) {
            Log.e("LydraCast_RSS", "Erro ao descarregar XML de $sanitizedFeedUrl: ${e.message}", e)
        }
        return ""
    }

    /**
     * Parser RFC 4180 de CSV estrito e tolerante.
     * Mapeia as colunas por nome: categoryKey, categoryName, podcastName, author, sectionPlacement, rssUrl, imageUrl
     */
    fun parseCsvToItems(csvText: String): List<CuratedFeedItem> {
        val rows = parseCsvRows(csvText)
        if (rows.isEmpty()) return emptyList()

        val headerRow = rows.first()
        val headerMap = headerRow.mapIndexed { index, name ->
            name.trim().lowercase().replace("_", "") to index
        }.toMap()

        val categoryKeyIdx = headerMap["categorykey"] ?: 1
        val categoryNameIdx = headerMap["categoryname"] ?: 2
        val podcastNameIdx = headerMap["podcastname"] ?: 3
        val authorIdx = headerMap["author"] ?: 4
        val sectionPlacementIdx = headerMap["sectionplacement"] ?: 5
        val rssUrlIdx = headerMap["rssurl"] ?: 6
        val imageUrlIdx = headerMap["imageurl"] ?: headerMap["image"] ?: 7

        val result = mutableListOf<CuratedFeedItem>()

        for (i in 1 until rows.size) {
            runCatching {
                val row = rows[i]
                if (row.isEmpty() || row.all { it.isBlank() }) return@runCatching

                val rawRssUrl = row.getOrNull(rssUrlIdx)?.trim().orEmpty()
                val rssUrl = UrlSanitizer.sanitizeUrl(rawRssUrl)
                if (rssUrl.isBlank()) return@runCatching

                val rawImageUrl = row.getOrNull(imageUrlIdx)?.trim().orEmpty()
                val imageUrl = UrlSanitizer.sanitizeUrl(rawImageUrl)

                val categoryKey = row.getOrNull(categoryKeyIdx)?.trim().orEmpty().ifBlank { "geral" }
                val categoryName = row.getOrNull(categoryNameIdx)?.trim().orEmpty().ifBlank { "Geral" }
                val podcastName = row.getOrNull(podcastNameIdx)?.trim().orEmpty().ifBlank { "Podcast" }
                val author = row.getOrNull(authorIdx)?.trim().orEmpty().ifBlank { "Autor" }
                val sectionPlacement = row.getOrNull(sectionPlacementIdx)?.trim().orEmpty().ifBlank { "curadoria" }

                result.add(
                    CuratedFeedItem(
                        categoryKey = categoryKey,
                        categoryName = categoryName,
                        podcastName = podcastName,
                        author = author,
                        sectionPlacement = sectionPlacement,
                        rssUrl = rssUrl,
                        imageUrl = imageUrl
                    )
                )
            }.onFailure { e ->
                Log.w(TAG, "Linha $i inválida no CSV ignorada: ${e.message}")
            }
        }

        return result
    }

    /**
     * Divide o texto CSV em linhas e campos respeitando aspas e quebras de linha dentro de aspas.
     */
    private fun parseCsvRows(csvText: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = csvText.length

        while (i < len) {
            val c = csvText[i]

            when {
                c == '"' -> {
                    if (inQuotes && i + 1 < len && csvText[i + 1] == '"') {
                        currentField.append('"')
                        i++ // Skip escaped quote
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == ',' && !inQuotes -> {
                    currentRow.add(currentField.toString())
                    currentField.setLength(0)
                }
                (c == '\r' || c == '\n') && !inQuotes -> {
                    if (c == '\r' && i + 1 < len && csvText[i + 1] == '\n') {
                        i++ // Handle \r\n
                    }
                    currentRow.add(currentField.toString())
                    currentField.setLength(0)
                    if (currentRow.isNotEmpty() && currentRow.any { it.isNotBlank() }) {
                        rows.add(ArrayList(currentRow))
                    }
                    currentRow.clear()
                }
                else -> {
                    currentField.append(c)
                }
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            if (currentRow.any { it.isNotBlank() }) {
                rows.add(currentRow)
            }
        }

        return rows
    }

    companion object {
        private const val TAG = "LydraSheetRepository"
        const val SHEET_ID = "1eF_d9jVFSVQoPFJPClUX4MtoO4pF_ZJ-wU-HcQ45-zY"
        const val CSV_EXPORT_URL = "https://docs.google.com/spreadsheets/d/$SHEET_ID/export?format=csv"

        @Volatile
        private var instance: LydraSheetRepository? = null

        fun getInstance(context: Context): LydraSheetRepository {
            return instance ?: synchronized(this) {
                instance ?: LydraSheetRepository(context.applicationContext).also { instance = it }
            }
        }
    }
}
