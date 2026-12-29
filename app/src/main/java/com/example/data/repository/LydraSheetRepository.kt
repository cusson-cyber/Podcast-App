package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.database.AppDatabase
import com.example.data.database.CuratedFeedEntity
import com.example.data.database.PodcastChannel
import com.example.data.model.CuratedFeedItem
import com.example.data.rss.LydraRssResolver
import com.example.data.rss.RssParser
import com.example.data.rss.UrlSanitizer
import com.example.feature.discover.DiscoveryRegion
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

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

    private val appContext = context.applicationContext
    private val db = AppDatabase.getDatabase(appContext)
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
    }.stateIn(
        CoroutineScope(
            SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, t -> Log.e(TAG, "Uncaught categories error", t) }
        ),
        SharingStarted.Eagerly,
        listOf("Todos")
    )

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
        AlgorithmConfigManager.initCache(appContext)

        try {
            Log.d(TAG, "Iniciando download das 4 abas regionais do Google Sheets (BR, PT, EN, FR)...")
            val multiTabItems = coroutineScope {
                DiscoveryRegion.SHEET_TABS.map { (tabName, regionCode) ->
                    async(Dispatchers.IO) {
                        runCatching {
                            val tabUrl = LydraSheetRemoteAndCsvHelper.buildTabCsvUrl(SHEET_ID, tabName)
                            val csv = LydraSheetRemoteAndCsvHelper.downloadCsv(tabUrl)
                            if (csv.isBlank()) emptyList() else parseCsvToItems(csv, defaultRegion = regionCode)
                        }.getOrElse { e ->
                            Log.w(TAG, "Aba '$tabName' indisponível: ${e.message}")
                            emptyList()
                        }
                    }
                }.awaitAll().flatten()
            }

            val items = if (multiTabItems.isNotEmpty()) {
                DiscoveryRegion.interleaveByRegion(multiTabItems, { it.region }, { it.rssUrl })
            } else {
                Log.d(TAG, "Fallback para CSV único: $CSV_EXPORT_URL")
                val rawCsv = LydraSheetRemoteAndCsvHelper.downloadCsv(CSV_EXPORT_URL)
                if (rawCsv.isBlank()) {
                    throw IllegalStateException("O CSV retornado pelo Google Sheets está vazio.")
                }
                parseCsvToItems(rawCsv)
            }
            Log.d(TAG, "Planilha processada com sucesso: ${items.size} feeds curados obtidos.")

            if (items.isEmpty()) {
                throw IllegalStateException("Nenhum item válido encontrado na planilha.")
            }

            _sheetItems.value = items
            _lastSyncTimestamp.value = System.currentTimeMillis()

            // 1. Sincroniza a tabela de curadoria e canais no Room
            syncRoomWithSheetItems(items)

            // 2. Sincroniza pesos do algoritmo + parse de RSS dos canais em paralelo
            coroutineScope {
                launch(Dispatchers.IO) {
                    AlgorithmConfigManager.fetchWeightsFromSheet(appContext)
                }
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

        // 1. REMOÇÕES: Podcasts apagados na planilha são eliminados da app (preservando subscritos e histórico)
        if (validUrls.isNotEmpty()) {
            try {
                curatedFeedDao.deleteFeedsNotIn(validUrls)
                podcastChannelDao.deleteUnsubscribedChannelsNotIn(validUrls)
                episodeDao.deleteEpisodesNotIn(validUrls)
                Log.d(TAG, "Limpeza de feeds obsoletos concluída.")
            } catch (e: Exception) {
                Log.w(TAG, "Aviso na remoção de feeds obsoletos: ${e.message}")
            }
        }

        // 2. ATUALIZAÇÕES E ADIÇÕES de CuratedFeedEntity
        val entities = items.map { item ->
            val cleanUrl = UrlSanitizer.sanitizeUrl(item.rssUrl)
            val regionCode = DiscoveryRegion.toSpecificCode(item.region)
            CuratedFeedEntity(
                rssUrl = cleanUrl,
                categoryKey = item.categoryKey.trim(),
                category = item.categoryName.trim(),
                zones = item.sectionPlacement.trim(),
                updatedAt = now,
                region = regionCode
            )
        }
        curatedFeedDao.upsertCuratedFeeds(entities)

        // 3. Garante que cada item tem um PodcastChannel base imediatamente disponível
        items.forEach { item ->
            val cleanUrl = UrlSanitizer.sanitizeUrl(item.rssUrl)
            val cleanImageUrl = UrlSanitizer.sanitizeUrl(item.imageUrl)
            val existing = podcastChannelDao.getChannelByUrl(cleanUrl)
                val itemRegionCode = DiscoveryRegion.toSpecificCode(item.region)
                val resolvedRegion = when {
                    itemRegionCode.isNotBlank() -> DiscoveryRegion.toDisplayCountry(itemRegionCode)
                    cleanUrl.contains(".pt") -> "Portugal"
                    else -> "Brasil"
                }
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
                    region = resolvedRegion,
                    language = DiscoveryRegion.toDefaultLanguage(itemRegionCode),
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
        val semaphore = Semaphore(3) // Concorrência moderada para evitar aborts/timeouts em servidores externos
        val jobs = items.map { item ->
            async {
                semaphore.withPermit {
                    try {
                        val cleanRssUrl = UrlSanitizer.sanitizeUrl(item.rssUrl)
                        val resolvedUrl = runCatching {
                            LydraRssResolver.resolveRssUrl(cleanRssUrl)
                        }.getOrElse { e ->
                            Log.w("LydraRssResolver", "Não foi possível extrair o RSS de: $cleanRssUrl (${e.message})")
                            cleanRssUrl
                        }

                        var xmlText = if (resolvedUrl.isNotBlank()) LydraSheetRemoteAndCsvHelper.fetchRssXml(resolvedUrl) else ""

                        // Fallback via Apple Podcasts se o servidor original bloqueou (HTML), abortou ligação ou fez timeout
                        if (xmlText.isBlank() && item.podcastName.isNotBlank()) {
                            val appleFeedUrl = LydraSheetRemoteAndCsvHelper.findAlternateFeedViaApple(item.podcastName, item.author, cleanRssUrl)
                            if (appleFeedUrl.isNotBlank()) {
                                val fallbackXml = LydraSheetRemoteAndCsvHelper.fetchRssXml(appleFeedUrl)
                                if (fallbackXml.isNotBlank()) {
                                    LydraRssResolver.cacheResolvedUrl(cleanRssUrl, appleFeedUrl)
                                    xmlText = fallbackXml
                                }
                            }
                        }

                        if (xmlText.isNotBlank()) {
                            val parseResult = rssParser.parseResult(xmlText, cleanRssUrl)
                                val parsedChannel = parseResult.channel
                                val existing = podcastChannelDao.getChannelByUrl(cleanRssUrl)
                                val cleanSheetImage = UrlSanitizer.sanitizeUrl(item.imageUrl)

                                    val itemRegionCode = DiscoveryRegion.toSpecificCode(item.region)
                                    val resolvedRegion = when {
                                        itemRegionCode.isNotBlank() -> DiscoveryRegion.toDisplayCountry(itemRegionCode)
                                        cleanRssUrl.contains(".pt") -> "Portugal"
                                        else -> "Brasil"
                                    }
                                    val updatedChannel = PodcastChannel(
                                        feedUrl = cleanRssUrl,
                                        channelId = "lydra_${cleanRssUrl.hashCode()}",
                                        title = if (parsedChannel.title.isNotBlank() && parsedChannel.title != "Podcast RSS") parsedChannel.title else item.podcastName,
                                        description = if (parsedChannel.description.isNotBlank()) parsedChannel.description else "Por ${item.author}",
                                        imageUrl = if (cleanSheetImage.isNotBlank()) cleanSheetImage else (existing?.imageUrl ?: ""),
                                        rssImageUrl = if (parsedChannel.rssImageUrl.isNotBlank()) parsedChannel.rssImageUrl else (existing?.rssImageUrl ?: ""),
                                        category = item.categoryName.trim(),
                                        isSubscribed = existing?.isSubscribed ?: false,
                                        region = resolvedRegion,
                                        language = parsedChannel.language.ifBlank { DiscoveryRegion.toDefaultLanguage(itemRegionCode) },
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
                                    CastRepository.upsertEpisodesPreservingUserState(episodeDao, enrichedEpisodes)
                                }
                            } else {
                                Log.w("LydraCast_RSS", "Feed indisponível ou bloqueado temporariamente: $cleanRssUrl")
                            }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("LydraCast_RSS", "Falha ao processar RSS de ${item.podcastName} (${item.rssUrl}): ${e.message}")
                    }
                }
            }
        }
        jobs.awaitAll()
        Log.d(TAG, "Atualização de RSS dos feeds da planilha concluída.")
    }

    /**
     * Parser RFC 4180 de CSV estrito e tolerante.
     * Mapeia as colunas por nome: categoryKey, categoryName, podcastName, author, sectionPlacement, rssUrl, imageUrl
     */
    fun parseCsvToItems(csvText: String, defaultRegion: String = ""): List<CuratedFeedItem> =
        LydraSheetRemoteAndCsvHelper.parseCsvToItems(csvText, defaultRegion)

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
