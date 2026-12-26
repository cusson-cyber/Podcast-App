package com.example

import com.example.core.config.AppConfig
import com.example.data.api.ApplePodcastClient
import com.example.data.api.DynamicRetrofitClient
import com.example.data.api.GeminiClient
import com.example.data.api.GeminiContent
import com.example.data.api.GeminiPart
import com.example.data.api.GeminiRequest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.concurrent.Executors

class DynamicRetrofitClientTest {

    private lateinit var originalAppleUrl: String
    private lateinit var originalGeminiUrl: String

    @Before
    fun saveDefaults() {
        originalAppleUrl = AppConfig.appleItunesBaseUrl
        originalGeminiUrl = AppConfig.geminiBaseUrl
    }

    @After
    fun restoreDefaults() {
        ApplePodcastClient.setBaseUrl(originalAppleUrl)
        GeminiClient.setBaseUrl(originalGeminiUrl)
    }

    @Test
    fun `ApplePodcastClient rebuilds Retrofit and routes both new and retained references after setBaseUrl`() = runBlocking {
        LoopbackHttpServer("""{"results":[]}""").use { server1 ->
            LoopbackHttpServer("""{"results":[]}""").use { server2 ->
                val url1 = server1.baseUrl(trailingSlash = false)
                val url2 = server2.baseUrl(pathPrefix = "/v2/itunes", trailingSlash = false)

                assertTrue(ApplePodcastClient.setBaseUrl(url1))
                val initialService = ApplePodcastClient.apiService
                assertEquals("${url1}/", ApplePodcastClient.currentRetrofitBaseUrl())

                initialService.searchPodcasts(term = "first")
                assertEquals(1, server1.recordedRequestTargets.size)
                assertTrue(server1.recordedRequestTargets[0].startsWith("/search?"))

                // Simulate RemoteConfig updating endpoint AFTER first apiService usage
                assertTrue(ApplePodcastClient.setBaseUrl(url2))
                val updatedService = ApplePodcastClient.apiService
                assertNotSame(initialService, updatedService)
                assertEquals("${url2}/", ApplePodcastClient.currentRetrofitBaseUrl())
                assertEquals("${url2}/", AppConfig.appleItunesBaseUrl)

                // New service hits server2 with updated prefix
                updatedService.searchPodcasts(term = "second")
                assertEquals(1, server1.recordedRequestTargets.size)
                assertEquals(1, server2.recordedRequestTargets.size)
                assertTrue(server2.recordedRequestTargets[0].startsWith("/v2/itunes/search?"))

                // Even an old reference retained before RemoteConfig update routes to server2
                initialService.searchPodcasts(term = "retained")
                assertEquals(1, server1.recordedRequestTargets.size)
                assertEquals(2, server2.recordedRequestTargets.size)
                assertTrue(server2.recordedRequestTargets[1].startsWith("/v2/itunes/search?"))
            }
        }
    }

    @Test
    fun `GeminiClient rebuilds Retrofit and routes both new and retained references after setBaseUrl`() = runBlocking {
        val geminiJson = """{"candidates":[{"content":{"parts":[{"text":"ok"}]}}]}"""
        LoopbackHttpServer(geminiJson).use { server1 ->
            LoopbackHttpServer(geminiJson).use { server2 ->
                val url1 = server1.baseUrl()
                val url2 = server2.baseUrl(pathPrefix = "/proxy/gemini", trailingSlash = true)

                assertTrue(GeminiClient.setBaseUrl(url1))
                val initialService = GeminiClient.apiService
                assertEquals(url1, GeminiClient.currentRetrofitBaseUrl())

                val req = GeminiRequest(
                    contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = "hi"))))
                )
                val resp1 = initialService.generateContent("gemini-3.5-flash", "test-key", req)
                assertEquals("ok", resp1.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text)
                assertEquals(listOf("/v1beta/models/gemini-3.5-flash:generateContent"), server1.recordedRequestTargets)

                // RemoteConfig updates Gemini endpoint after initial call
                assertTrue(GeminiClient.setBaseUrl(url2))
                val updatedService = GeminiClient.apiService
                assertNotSame(initialService, updatedService)
                assertEquals(url2, GeminiClient.currentRetrofitBaseUrl())
                assertEquals(url2, AppConfig.geminiBaseUrl)

                updatedService.generateContent("gemini-3.5-flash", "test-key", req)
                assertEquals(1, server1.recordedRequestTargets.size)
                assertEquals(
                    listOf("/proxy/gemini/v1beta/models/gemini-3.5-flash:generateContent"),
                    server2.recordedRequestTargets
                )

                // Retained reference also honors new endpoint
                initialService.generateContent("gemini-3.5-flash", "test-key", req)
                assertEquals(1, server1.recordedRequestTargets.size)
                assertEquals(2, server2.recordedRequestTargets.size)
                assertEquals(
                    "/proxy/gemini/v1beta/models/gemini-3.5-flash:generateContent",
                    server2.recordedRequestTargets[1]
                )
            }
        }
    }

    @Test
    fun `direct AppConfig mutation synchronizes Retrofit baseUrl`() {
        AppConfig.appleItunesBaseUrl = "https://mirror-one.example.org/itunes"
        assertEquals("https://mirror-one.example.org/itunes/", ApplePodcastClient.currentRetrofitBaseUrl())

        AppConfig.geminiBaseUrl = "https://mirror-gemini.example.org/ai"
        assertEquals("https://mirror-gemini.example.org/ai/", GeminiClient.currentRetrofitBaseUrl())
    }

    @Test
    fun `blank or malformed URLs are safely ignored`() {
        val validUrl = "https://valid-endpoint.example.org/"
        assertTrue(ApplePodcastClient.setBaseUrl(validUrl))
        assertTrue(GeminiClient.setBaseUrl(validUrl))

        assertFalse(ApplePodcastClient.setBaseUrl(""))
        assertFalse(ApplePodcastClient.setBaseUrl("   "))
        assertFalse(ApplePodcastClient.setBaseUrl("ftp://invalid-scheme.example.org/"))
        assertFalse(ApplePodcastClient.setBaseUrl("not a url"))
        assertEquals(validUrl, ApplePodcastClient.currentBaseUrl)

        assertFalse(GeminiClient.setBaseUrl(""))
        assertFalse(GeminiClient.setBaseUrl("not-valid"))
        assertEquals(validUrl, GeminiClient.currentBaseUrl)

        assertEquals("https://example.com/api/", DynamicRetrofitClient.normalizeBaseUrl("  https://example.com/api  "))
    }

    private class LoopbackHttpServer(private val jsonBody: String) : AutoCloseable {
        private val serverSocket = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        private val executor = Executors.newSingleThreadExecutor()
        val recordedRequestTargets: MutableList<String> = Collections.synchronizedList(mutableListOf())

        @Volatile
        private var running = true

        init {
            executor.submit {
                while (running) {
                    val socket = try {
                        serverSocket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    try {
                        socket.use { s ->
                            val input = BufferedInputStream(s.getInputStream())
                            val headerLines = mutableListOf<String>()
                            while (true) {
                                val line = readLine(input) ?: break
                                if (line.isEmpty()) break
                                headerLines.add(line)
                            }
                            val requestLine = headerLines.firstOrNull().orEmpty()
                            val target = requestLine.split(" ").getOrNull(1).orEmpty()
                            if (target.isNotEmpty()) {
                                recordedRequestTargets.add(target)
                            }
                            val contentLength = headerLines
                                .firstOrNull { it.lowercase().startsWith("content-length:") }
                                ?.substringAfter(":")
                                ?.trim()
                                ?.toIntOrNull() ?: 0
                            if (contentLength > 0) {
                                val buf = ByteArray(contentLength)
                                var readTotal = 0
                                while (readTotal < contentLength) {
                                    val n = input.read(buf, readTotal, contentLength - readTotal)
                                    if (n <= 0) break
                                    readTotal += n
                                }
                            }

                            val bodyBytes = jsonBody.toByteArray(StandardCharsets.UTF_8)
                            val responseHeaders = (
                                "HTTP/1.1 200 OK\r\n" +
                                    "Content-Type: application/json; charset=utf-8\r\n" +
                                    "Content-Length: ${bodyBytes.size}\r\n" +
                                    "Connection: close\r\n\r\n"
                                ).toByteArray(StandardCharsets.US_ASCII)

                            val out = s.getOutputStream()
                            out.write(responseHeaders)
                            out.write(bodyBytes)
                            out.flush()
                        }
                    } catch (_: Exception) {
                    }
                }
            }
        }

        private fun readLine(input: BufferedInputStream): String? {
            val sb = StringBuilder()
            var prev = -1
            while (true) {
                val b = input.read()
                if (b == -1) {
                    return if (sb.isEmpty()) null else sb.toString()
                }
                if (b == '\n'.code) {
                    if (prev == '\r'.code && sb.isNotEmpty()) {
                        sb.deleteCharAt(sb.length - 1)
                    }
                    return sb.toString()
                }
                sb.append(b.toChar())
                prev = b
            }
        }

        fun baseUrl(pathPrefix: String = "", trailingSlash: Boolean = true): String {
            val cleanPrefix = pathPrefix.trimEnd('/')
            val base = "http://127.0.0.1:${serverSocket.localPort}$cleanPrefix"
            return if (trailingSlash) "$base/" else base
        }

        override fun close() {
            running = false
            runCatching { serverSocket.close() }
            executor.shutdownNow()
        }
    }
}
