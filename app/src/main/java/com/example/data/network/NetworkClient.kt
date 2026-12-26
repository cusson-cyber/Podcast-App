package com.example.data.network

import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Cliente OkHttp centralizado com suporte HTTP/1.1 estável (evitando timeouts de Http2Stream
 * em servidores de podcast como RTP/WordPress/Cloudflare), retry automático com socket limpo
 * em caso de Software caused connection abort, redirecionamentos HTTP/HTTPS e timeouts seguros.
 */
object NetworkClient {
    private const val DEFAULT_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectionPool(ConnectionPool(5, 30, TimeUnit.SECONDS))
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val builder = original.newBuilder()
                if (original.header("User-Agent") == null) {
                    builder.header("User-Agent", DEFAULT_USER_AGENT)
                }
                if (original.header("Accept") == null) {
                    builder.header("Accept", "application/rss+xml, application/xml, text/xml;q=0.9, text/html;q=0.8, */*;q=0.5")
                }
                if (original.header("Accept-Language") == null) {
                    builder.header("Accept-Language", "pt-PT,pt;q=0.9,en;q=0.8")
                }
                chain.proceed(builder.build())
            }
            .build()
    }

    private val freshSocketClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .connectionPool(ConnectionPool(0, 1, TimeUnit.MILLISECONDS))
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    val imageOkHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectionPool(ConnectionPool(8, 30, TimeUnit.SECONDS))
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val builder = original.newBuilder()
                if (original.header("User-Agent") == null) {
                    builder.header("User-Agent", DEFAULT_USER_AGENT)
                }
                if (original.header("Accept") == null) {
                    builder.header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
                }
                chain.proceed(builder.build())
            }
            .build()
    }

    /**
     * Executa uma chamada HTTP e, em caso de queda de ligação, timeout ou erro 5xx/429,
     * repete uma vez usando uma ligação HTTP/1.1 limpa (Connection: close).
     */
    @Throws(IOException::class)
    fun executeWithRetry(request: Request): Response {
        var firstResponse: Response? = null
        try {
            firstResponse = okHttpClient.newCall(request).execute()
            if (firstResponse.isSuccessful || firstResponse.code in 400..404) {
                return firstResponse
            }
            if (firstResponse.code >= 500 || firstResponse.code == 429) {
                firstResponse.close()
                firstResponse = null
            } else {
                return firstResponse
            }
        } catch (e: IOException) {
            firstResponse?.close()
            firstResponse = null
            // Retry with a clean non-pooled HTTP/1.1 socket
            try {
                Thread.sleep(250)
            } catch (_: InterruptedException) {
            }
            val freshRequest = request.newBuilder()
                .header("Connection", "close")
                .header("Cache-Control", "no-cache")
                .build()
            return freshSocketClient.newCall(freshRequest).execute()
        }

        val retryRequest = request.newBuilder()
            .header("Connection", "close")
            .header("Cache-Control", "no-cache")
            .build()
        return freshSocketClient.newCall(retryRequest).execute()
    }
}
