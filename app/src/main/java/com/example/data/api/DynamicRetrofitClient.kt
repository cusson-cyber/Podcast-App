package com.example.data.api

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Converter
import retrofit2.Retrofit

/**
 * Gerenciador thread-safe de URL base dinâmico para clientes Retrofit.
 *
 * Resolve dois problemas clássicos de `by lazy` com RemoteConfig:
 * 1. Reconstrói o objeto Retrofit e o serviço sempre que o endpoint mudar.
 * 2. Intercepta chamadas feitas através de referências antigas já guardadas em memória,
 *    reescrevendo o esquema/host/porta/prefixo para o endpoint atualizado.
 */
class DynamicRetrofitClient<T>(
    private val serviceClass: Class<T>,
    private val externalUrlReader: () -> String,
    private val externalUrlWriter: (String) -> Unit,
    fallbackUrl: String,
    baseOkHttpClient: OkHttpClient,
    private val converterFactory: Converter.Factory
) {
    private val lock = Any()
    private val knownHistoricalUrls = linkedSetOf<HttpUrl>()

    @Volatile
    private var lastObservedExternalUrl: String? = normalizeBaseUrl(externalUrlReader())

    @Volatile
    var currentBaseUrl: String = lastObservedExternalUrl
        ?: requireNotNull(normalizeBaseUrl(fallbackUrl)) { "Invalid fallbackUrl: $fallbackUrl" }
        private set

    @Volatile
    private var currentHttpUrl: HttpUrl = requireNotNull(currentBaseUrl.toHttpUrlOrNull()) {
        "Invalid HTTP base URL: $currentBaseUrl"
    }

    @Volatile
    private var cachedRetrofit: Retrofit? = null

    @Volatile
    private var cachedService: T? = null

    @Volatile
    private var cachedUrlForService: String? = null

    init {
        knownHistoricalUrls.add(currentHttpUrl)
    }

    private val client: OkHttpClient = baseOkHttpClient.newBuilder()
        .addInterceptor(DynamicBaseUrlInterceptor())
        .build()

    fun setBaseUrl(url: String): Boolean {
        val normalized = normalizeBaseUrl(url) ?: return false
        val parsed = normalized.toHttpUrlOrNull() ?: return false
        synchronized(lock) {
            knownHistoricalUrls.add(currentHttpUrl)
            knownHistoricalUrls.add(parsed)
            externalUrlWriter(normalized)
            lastObservedExternalUrl = normalized
            if (currentBaseUrl == normalized) {
                return false
            }
            currentBaseUrl = normalized
            currentHttpUrl = parsed
            cachedRetrofit = null
            cachedService = null
            cachedUrlForService = null
            return true
        }
    }

    private fun syncFromExternalIfChanged() {
        val externalNormalized = normalizeBaseUrl(externalUrlReader()) ?: return
        if (externalNormalized != lastObservedExternalUrl) {
            setBaseUrl(externalNormalized)
        }
    }

    fun getRetrofit(): Retrofit {
        syncFromExternalIfChanged()
        val targetUrl = currentBaseUrl
        val existingRetrofit = cachedRetrofit
        if (existingRetrofit != null && cachedUrlForService == targetUrl) {
            return existingRetrofit
        }
        synchronized(lock) {
            syncFromExternalIfChanged()
            val latestUrl = currentBaseUrl
            val doubleCheck = cachedRetrofit
            if (doubleCheck != null && cachedUrlForService == latestUrl) {
                return doubleCheck
            }
            val built = Retrofit.Builder()
                .baseUrl(latestUrl)
                .client(client)
                .addConverterFactory(converterFactory)
                .build()
            cachedRetrofit = built
            cachedService = built.create(serviceClass)
            cachedUrlForService = latestUrl
            return built
        }
    }

    fun getService(): T {
        syncFromExternalIfChanged()
        val targetUrl = currentBaseUrl
        val existingService = cachedService
        if (existingService != null && cachedUrlForService == targetUrl) {
            return existingService
        }
        synchronized(lock) {
            val retrofit = getRetrofit()
            return cachedService ?: retrofit.create(serviceClass).also { cachedService = it }
        }
    }

    private inner class DynamicBaseUrlInterceptor : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            syncFromExternalIfChanged()
            val request = chain.request()
            val requestUrl = request.url
            val targetBase = currentHttpUrl

            val rewrittenUrl = rewriteIfMatchingHistoricalBase(requestUrl, targetBase)
            val finalRequest = if (rewrittenUrl != null && rewrittenUrl != requestUrl) {
                request.newBuilder().url(rewrittenUrl).build()
            } else {
                request
            }
            return chain.proceed(finalRequest)
        }
    }

    private fun rewriteIfMatchingHistoricalBase(requestUrl: HttpUrl, targetBase: HttpUrl): HttpUrl? {
        val historicalSnapshot = synchronized(lock) { knownHistoricalUrls.toList() }
        val matchedOldBase = historicalSnapshot
            .filter { matchesBase(requestUrl, it) }
            .maxByOrNull { it.encodedPath.length }
            ?: return null

        if (matchedOldBase == targetBase) {
            return null
        }

        val oldPath = matchedOldBase.encodedPath
        val reqPath = requestUrl.encodedPath
        val relativePath = if (reqPath.startsWith(oldPath)) {
            reqPath.removePrefix(oldPath)
        } else {
            reqPath.removePrefix("/")
        }

        val combined = "${targetBase}$relativePath".toHttpUrlOrNull() ?: return null
        return combined.newBuilder()
            .encodedQuery(requestUrl.encodedQuery)
            .fragment(requestUrl.fragment)
            .build()
    }

    private fun matchesBase(requestUrl: HttpUrl, base: HttpUrl): Boolean {
        return requestUrl.scheme == base.scheme &&
            requestUrl.host == base.host &&
            requestUrl.port == base.port &&
            requestUrl.encodedPath.startsWith(base.encodedPath)
    }

    companion object {
        fun normalizeBaseUrl(rawUrl: String): String? {
            val trimmed = rawUrl.trim()
            if (trimmed.isBlank()) return null
            val withSlash = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
            val parsed = withSlash.toHttpUrlOrNull() ?: return null
            if (parsed.scheme != "http" && parsed.scheme != "https") return null
            return parsed.toString()
        }
    }
}
