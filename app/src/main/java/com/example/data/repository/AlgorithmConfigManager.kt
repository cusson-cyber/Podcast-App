package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.network.NetworkClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * Parâmetros dinâmicos do algoritmo "Para Você (IA)" carregados a partir da planilha externa.
 */
data class SheetAlgorithmWeights(
    val affinityWeight: Float = 0.25f,
    val freshnessWeight: Float = 0.20f,
    val authorityWeight: Float = 0.20f,
    val engagementWeight: Float = 0.15f,
    val contextualWeight: Float = 0.10f,
    val fatiguePenalty: Float = -0.10f,
    val fatigueActive: Boolean = true,
    val contextualBoostActive: Boolean = true,
    val newsDecayRate: Float = 0.08f,
    val coldStartBoost: Float = 1.2f,
    val maxHistoryDays: Int = 30
)

/**
 * Gere o carregamento, parsing CSV, cache local (SharedPreferences) e estado reativo
 * dos pesos do motor de recomendação (RecommendationEngine / ScoringEngine).
 */
object AlgorithmConfigManager {

    private const val TAG = "AlgorithmConfigManager"
    private const val PREFS_NAME = "lydra_algorithm_config"

    private const val KEY_AFFINITY = "affinity_weight"
    private const val KEY_FRESHNESS = "freshness_weight"
    private const val KEY_AUTHORITY = "authority_weight"
    private const val KEY_ENGAGEMENT = "engagement_weight"
    private const val KEY_CONTEXTUAL = "contextual_weight"
    private const val KEY_FATIGUE_PENALTY = "fatigue_penalty"
    private const val KEY_FATIGUE_ACTIVE = "fatigue_active"
    private const val KEY_CONTEXTUAL_BOOST_ACTIVE = "contextual_boost_active"
    private const val KEY_NEWS_DECAY_RATE = "news_decay_rate"
    private const val KEY_COLD_START_BOOST = "cold_start_weight_boost"
    private const val KEY_MAX_HISTORY_DAYS = "max_history_days"
    private const val KEY_LAST_SYNC_MS = "last_sync_ms"
    private const val KEY_CUSTOM_URL = "custom_sheet_url"

    private val KNOWN_KEYS = setOf(
        KEY_AFFINITY,
        KEY_FRESHNESS,
        KEY_AUTHORITY,
        KEY_ENGAGEMENT,
        KEY_CONTEXTUAL,
        KEY_FATIGUE_PENALTY,
        KEY_FATIGUE_ACTIVE,
        KEY_CONTEXTUAL_BOOST_ACTIVE,
        KEY_NEWS_DECAY_RATE,
        KEY_COLD_START_BOOST,
        KEY_MAX_HISTORY_DAYS
    )

    val DEFAULT_CANDIDATE_URLS: List<String> = listOf(
        "https://docs.google.com/spreadsheets/d/${LydraSheetRepository.SHEET_ID}/gviz/tq?tqx=out:csv&sheet=RecommendationEngine",
        "https://docs.google.com/spreadsheets/d/${LydraSheetRepository.SHEET_ID}/gviz/tq?tqx=out:csv&sheet=AlgoritmoConfig",
        "https://docs.google.com/spreadsheets/d/${LydraSheetRepository.SHEET_ID}/gviz/tq?tqx=out:csv&sheet=AlgorithmConfig",
        "https://docs.google.com/spreadsheets/d/${LydraSheetRepository.SHEET_ID}/gviz/tq?tqx=out:csv&sheet=Parametros",
        "https://docs.google.com/spreadsheets/d/${LydraSheetRepository.SHEET_ID}/gviz/tq?tqx=out:csv&sheet=Config"
    )

    @Volatile
    var currentWeights: SheetAlgorithmWeights = SheetAlgorithmWeights()
        private set

    private val _currentWeightsState = MutableStateFlow(currentWeights)
    val currentWeightsState: StateFlow<SheetAlgorithmWeights> = _currentWeightsState.asStateFlow()

    @Volatile
    private var cacheInitialized = false

    fun initCache(context: Context) {
        if (cacheInitialized) return
        synchronized(this) {
            if (cacheInitialized) return
            try {
                val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                val defaults = SheetAlgorithmWeights()
                val loaded = SheetAlgorithmWeights(
                    affinityWeight = prefs.getFloat(KEY_AFFINITY, defaults.affinityWeight),
                    freshnessWeight = prefs.getFloat(KEY_FRESHNESS, defaults.freshnessWeight),
                    authorityWeight = prefs.getFloat(KEY_AUTHORITY, defaults.authorityWeight),
                    engagementWeight = prefs.getFloat(KEY_ENGAGEMENT, defaults.engagementWeight),
                    contextualWeight = prefs.getFloat(KEY_CONTEXTUAL, defaults.contextualWeight),
                    fatiguePenalty = prefs.getFloat(KEY_FATIGUE_PENALTY, defaults.fatiguePenalty),
                    fatigueActive = prefs.getBoolean(KEY_FATIGUE_ACTIVE, defaults.fatigueActive),
                    contextualBoostActive = prefs.getBoolean(KEY_CONTEXTUAL_BOOST_ACTIVE, defaults.contextualBoostActive),
                    newsDecayRate = prefs.getFloat(KEY_NEWS_DECAY_RATE, defaults.newsDecayRate),
                    coldStartBoost = prefs.getFloat(KEY_COLD_START_BOOST, defaults.coldStartBoost),
                    maxHistoryDays = prefs.getInt(KEY_MAX_HISTORY_DAYS, defaults.maxHistoryDays)
                )
                updateCurrentWeights(loaded)
            } catch (e: Exception) {
                Log.w(TAG, "Falha ao ler cache local de pesos: ${e.message}")
            } finally {
                cacheInitialized = true
            }
        }
    }

    fun setCustomSheetUrl(context: Context, url: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_CUSTOM_URL, url.trim()).apply()
    }

    private fun saveToCache(context: Context, weights: SheetAlgorithmWeights) {
        try {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putFloat(KEY_AFFINITY, weights.affinityWeight)
                .putFloat(KEY_FRESHNESS, weights.freshnessWeight)
                .putFloat(KEY_AUTHORITY, weights.authorityWeight)
                .putFloat(KEY_ENGAGEMENT, weights.engagementWeight)
                .putFloat(KEY_CONTEXTUAL, weights.contextualWeight)
                .putFloat(KEY_FATIGUE_PENALTY, weights.fatiguePenalty)
                .putBoolean(KEY_FATIGUE_ACTIVE, weights.fatigueActive)
                .putBoolean(KEY_CONTEXTUAL_BOOST_ACTIVE, weights.contextualBoostActive)
                .putFloat(KEY_NEWS_DECAY_RATE, weights.newsDecayRate)
                .putFloat(KEY_COLD_START_BOOST, weights.coldStartBoost)
                .putInt(KEY_MAX_HISTORY_DAYS, weights.maxHistoryDays)
                .putLong(KEY_LAST_SYNC_MS, System.currentTimeMillis())
                .apply()
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao guardar cache de pesos: ${e.message}")
        }
    }

    internal fun updateCurrentWeights(weights: SheetAlgorithmWeights) {
        currentWeights = weights
        _currentWeightsState.value = weights
    }

    /**
     * Faz o download do CSV de configuração da planilha externa.
     * Tenta URLs configuradas e nomes de separadores padrão no Google Sheets, validando
     * que o CSV devolvido contém pelo menos um parâmetro reconhecido antes de substituir os pesos.
     */
    suspend fun fetchWeightsFromSheet(
        context: Context? = null,
        extraUrls: List<String> = emptyList()
    ): Result<SheetAlgorithmWeights> = withContext(Dispatchers.IO) {
        if (context != null) {
            initCache(context)
        }

        val savedCustomUrl = context?.let {
            runCatching {
                it.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(KEY_CUSTOM_URL, "")
                    .orEmpty()
            }.getOrDefault("")
        }.orEmpty()

        val candidateUrls = buildList {
            if (savedCustomUrl.isNotBlank()) add(savedCustomUrl)
            extraUrls.filter { it.isNotBlank() }.forEach { add(it) }
            DEFAULT_CANDIDATE_URLS.forEach { add(it) }
        }.distinct()

        var lastError: Throwable? = null

        for (url in candidateUrls) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("Accept", "text/csv, text/plain, */*")
                    .build()

                val csvText = NetworkClient.executeWithRetry(request).use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("HTTP ${response.code} ao obter pesos em $url")
                    }
                    response.body?.string().orEmpty()
                }

                if (csvText.isBlank()) continue

                val (parsed, matchedKeys) = parseWeightsFromCsvDetailed(csvText, currentWeights)
                if (matchedKeys > 0) {
                    updateCurrentWeights(parsed)
                    if (context != null) {
                        saveToCache(context, parsed)
                    }
                    Log.d(TAG, "Pesos do algoritmo atualizados via Google Sheets ($matchedKeys parâmetros): $parsed")
                    return@withContext Result.success(parsed)
                }
            } catch (e: Exception) {
                lastError = e
                Log.d(TAG, "Tentativa de config em $url sem sucesso: ${e.message}")
            }
        }

        if (lastError != null) {
            Result.failure(lastError)
        } else {
            Result.success(currentWeights)
        }
    }

    /**
     * Faz o parsing de um CSV com colunas (param_key, param_value, tipo, descricao).
     * Suporta decimais com vírgula ou ponto e booleanos em inglês (TRUE/FALSE) ou português (VERDADEIRO/FALSO).
     */
    fun parseWeightsFromCsv(
        csvText: String,
        fallback: SheetAlgorithmWeights = SheetAlgorithmWeights()
    ): SheetAlgorithmWeights = parseWeightsFromCsvDetailed(csvText, fallback).first

    fun parseWeightsFromCsvDetailed(
        csvText: String,
        fallback: SheetAlgorithmWeights = SheetAlgorithmWeights()
    ): Pair<SheetAlgorithmWeights, Int> {
        val rows = parseCsvRows(csvText)
        if (rows.isEmpty()) return fallback to 0

        val firstRow = rows.first()
        val headerMap = firstRow.mapIndexed { idx, col ->
            col.trim().lowercase().replace(" ", "").replace("_", "") to idx
        }.toMap()

        val hasHeader = headerMap.containsKey("paramkey") ||
            headerMap.containsKey("key") ||
            headerMap.containsKey("paramvalue") ||
            headerMap.containsKey("value")

        val keyIndex = headerMap["paramkey"] ?: headerMap["key"] ?: 0
        val valueIndex = headerMap["paramvalue"] ?: headerMap["value"] ?: 1
        val startRow = if (hasHeader) 1 else 0

        val map = mutableMapOf<String, String>()
        for (i in startRow until rows.size) {
            val row = rows[i]
            val key = row.getOrNull(keyIndex)?.trim()?.lowercase().orEmpty()
            val value = row.getOrNull(valueIndex)?.trim().orEmpty()
            if (key.isNotBlank() && value.isNotBlank()) {
                map[key] = value
            }
        }

        val matchedCount = map.keys.count { it in KNOWN_KEYS }
        if (matchedCount == 0) {
            return fallback to 0
        }

        fun parseFloat(key: String, default: Float): Float {
            val raw = map[key]?.replace(",", ".") ?: return default
            return raw.toFloatOrNull() ?: default
        }

        fun parseBoolean(key: String, default: Boolean): Boolean {
            val raw = map[key]?.trim()?.lowercase() ?: return default
            return when (raw) {
                "true", "verdadeiro", "sim", "yes", "1", "on", "ativo" -> true
                "false", "falso", "nao", "não", "no", "0", "off", "inativo" -> false
                else -> default
            }
        }

        fun parseInt(key: String, default: Int): Int {
            val raw = map[key]?.trim()?.replace(",", ".") ?: return default
            return raw.toIntOrNull() ?: raw.toFloatOrNull()?.toInt() ?: default
        }

        val rawPenalty = parseFloat(KEY_FATIGUE_PENALTY, fallback.fatiguePenalty)
        val normalizedPenalty = if (rawPenalty > 0f) -rawPenalty else rawPenalty

        val updated = SheetAlgorithmWeights(
            affinityWeight = parseFloat(KEY_AFFINITY, fallback.affinityWeight).coerceIn(0f, 5f),
            freshnessWeight = parseFloat(KEY_FRESHNESS, fallback.freshnessWeight).coerceIn(0f, 5f),
            authorityWeight = parseFloat(KEY_AUTHORITY, fallback.authorityWeight).coerceIn(0f, 5f),
            engagementWeight = parseFloat(KEY_ENGAGEMENT, fallback.engagementWeight).coerceIn(0f, 5f),
            contextualWeight = parseFloat(KEY_CONTEXTUAL, fallback.contextualWeight).coerceIn(0f, 5f),
            fatiguePenalty = normalizedPenalty.coerceIn(-2f, 0f),
            fatigueActive = parseBoolean(KEY_FATIGUE_ACTIVE, fallback.fatigueActive),
            contextualBoostActive = parseBoolean(KEY_CONTEXTUAL_BOOST_ACTIVE, fallback.contextualBoostActive),
            newsDecayRate = parseFloat(KEY_NEWS_DECAY_RATE, fallback.newsDecayRate).coerceIn(0.001f, 2f),
            coldStartBoost = parseFloat(KEY_COLD_START_BOOST, fallback.coldStartBoost).coerceIn(0.1f, 5f),
            maxHistoryDays = parseInt(KEY_MAX_HISTORY_DAYS, fallback.maxHistoryDays).coerceAtLeast(1)
        )

        return updated to matchedCount
    }

    private fun parseCsvRows(csvText: String): List<List<String>> {
        val firstLine = csvText.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val delimiter = if (!firstLine.contains(',') && firstLine.contains(';')) ';' else ','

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
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                c == delimiter && !inQuotes -> {
                    currentRow.add(currentField.toString())
                    currentField.setLength(0)
                }
                (c == '\r' || c == '\n') && !inQuotes -> {
                    if (c == '\r' && i + 1 < len && csvText[i + 1] == '\n') {
                        i++
                    }
                    currentRow.add(currentField.toString())
                    currentField.setLength(0)
                    if (currentRow.any { it.isNotBlank() }) {
                        rows.add(ArrayList(currentRow))
                    }
                    currentRow.clear()
                }
                else -> currentField.append(c)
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
}
