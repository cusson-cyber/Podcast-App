package com.example.data.api

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.BufferedInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.Collections
import java.util.concurrent.Executors

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [34], application = android.app.Application::class)
class AppleDirectorySearchDataSourceTest {

    @Test
    fun `parseSearchResponse discards invalid or missing feedUrls and handles artwork fallback`() {
        val json = """
            {
              "resultCount": 5,
              "results": [
                {
                  "collectionName": "Tech Podcast PT",
                  "artistName": "Ana Silva",
                  "feedUrl": "https://example.com/tech/rss.xml",
                  "artworkUrl600": "https://cdn.example.com/600.jpg",
                  "artworkUrl100": "https://cdn.example.com/100.jpg",
                  "primaryGenreName": "Technology",
                  "trackCount": 42
                },
                {
                  "collectionName": "No Feed Show",
                  "artistName": "Someone",
                  "artworkUrl600": "https://cdn.example.com/nofeed.jpg"
                },
                {
                  "collectionName": "Invalid Scheme Show",
                  "artistName": "FTP Host",
                  "feedUrl": "ftp://example.com/feed.xml"
                },
                {
                  "collectionName": "Fallback Artwork Show",
                  "artistName": "Pedro Costa",
                  "feedUrl": "http://feeds.example.org/hist/",
                  "artworkUrl600": "",
                  "artworkUrl100": "https://cdn.example.com/fallback100.jpg",
                  "primaryGenreName": "",
                  "trackCount": 12
                },
                {
                  "collectionName": "Duplicate HTTP vs HTTPS",
                  "artistName": "Pedro Costa",
                  "feedUrl": "https://feeds.example.org/hist",
                  "artworkUrl600": "https://cdn.example.com/dup.jpg"
                }
              ]
            }
        """.trimIndent()

        val parsed = AppleDirectorySearchDataSource.parseSearchResponse(json)
        assertEquals(2, parsed.size)

        val first = parsed[0]
        assertEquals("Tech Podcast PT", first.title)
        assertEquals("Ana Silva", first.author)
        assertEquals("https://example.com/tech/rss.xml", first.feedUrl)
        assertEquals("https://cdn.example.com/600.jpg", first.artworkUrl)
        assertEquals("Technology", first.category)
        assertEquals(42, first.episodeCount)

        val second = parsed[1]
        assertEquals("Fallback Artwork Show", second.title)
        assertEquals("https://cdn.example.com/fallback100.jpg", second.artworkUrl)
        assertEquals("Podcast", second.category)
        assertEquals(12, second.episodeCount)
    }

    @Test
    fun `parseSearchResponse handles malformed json safely without throwing`() {
        assertTrue(AppleDirectorySearchDataSource.parseSearchResponse("").isEmpty())
        assertTrue(AppleDirectorySearchDataSource.parseSearchResponse("{not valid json").isEmpty())
        assertTrue(AppleDirectorySearchDataSource.parseSearchResponse("""{"results":"not-an-array"}""").isEmpty())
    }

    @Test
    fun `search encodes query, caches successful results, and ignores short queries`() = runBlocking {
        val sampleJson = """
            {
              "results": [
                {
                  "collectionName": "Histórias Infantis",
                  "artistName": "Rádio Contos",
                  "feedUrl": "https://contos.example.com/feed.xml",
                  "artworkUrl600": "https://contos.example.com/cover.png",
                  "primaryGenreName": "Kids & Family",
                  "trackCount": 15
                }
              ]
            }
        """.trimIndent()

        LoopbackHttpServer(statusLine = "HTTP/1.1 200 OK", body = sampleJson).use { server ->
            val dataSource = AppleDirectorySearchDataSource(baseUrl = server.baseUrl())

            val tooShort = dataSource.search("ab")
            assertTrue(tooShort is AppleSearchOutcome.Success)
            assertTrue((tooShort as AppleSearchOutcome.Success).results.isEmpty())
            assertEquals(0, server.recordedTargets.size)

            val firstOutcome = dataSource.search("histórias infantis")
            assertTrue(firstOutcome is AppleSearchOutcome.Success)
            val success1 = firstOutcome as AppleSearchOutcome.Success
            assertEquals(1, success1.results.size)
            assertEquals(1, server.recordedTargets.size)
            assertTrue(server.recordedTargets[0].contains("media=podcast"))
            assertTrue(server.recordedTargets[0].contains("entity=podcast"))
            assertTrue(server.recordedTargets[0].contains("limit=25"))
            assertTrue(server.recordedTargets[0].contains("term=hist%C3%B3rias+infantis"))
            assertNotNull(dataSource.getCached("HISTÓRIAS INFANTIS"))

            val cachedOutcome = dataSource.search("  Histórias   Infantis ")
            assertTrue(cachedOutcome is AppleSearchOutcome.Success)
            assertTrue((cachedOutcome as AppleSearchOutcome.Success).fromCache)
            assertEquals(1, server.recordedTargets.size)
        }
    }

    @Test
    fun `search maps HTTP 429 rate limit to non-fatal Error without caching`() = runBlocking {
        LoopbackHttpServer(statusLine = "HTTP/1.1 429 Too Many Requests", body = "{}").use { server ->
            val dataSource = AppleDirectorySearchDataSource(baseUrl = server.baseUrl())
            val outcome = dataSource.search("tecnologia")
            assertTrue(outcome is AppleSearchOutcome.Error)
            assertTrue((outcome as AppleSearchOutcome.Error).isRateLimited)
            assertNull(dataSource.getCached("tecnologia"))
        }
    }

    private class LoopbackHttpServer(
        private val statusLine: String,
        private val body: String
    ) : AutoCloseable {
        private val serverSocket = ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))
        private val executor = Executors.newSingleThreadExecutor()
        val recordedTargets: MutableList<String> = Collections.synchronizedList(mutableListOf())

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
                            val headers = mutableListOf<String>()
                            while (true) {
                                val line = readLine(input) ?: break
                                if (line.isEmpty()) break
                                headers.add(line)
                            }
                            val target = headers.firstOrNull().orEmpty().split(" ").getOrNull(1).orEmpty()
                            if (target.isNotEmpty()) {
                                recordedTargets.add(target)
                            }
                            val bytes = body.toByteArray(StandardCharsets.UTF_8)
                            val response = (
                                "$statusLine\r\n" +
                                    "Content-Type: application/json; charset=utf-8\r\n" +
                                    "Content-Length: ${bytes.size}\r\n" +
                                    "Connection: close\r\n\r\n"
                                ).toByteArray(StandardCharsets.US_ASCII)
                            val out = s.getOutputStream()
                            out.write(response)
                            out.write(bytes)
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
                if (b == -1) return if (sb.isEmpty()) null else sb.toString()
                if (b == '\n'.code) {
                    if (prev == '\r'.code && sb.isNotEmpty()) sb.deleteCharAt(sb.length - 1)
                    return sb.toString()
                }
                sb.append(b.toChar())
                prev = b
            }
        }

        fun baseUrl(): String = "http://127.0.0.1:${serverSocket.localPort}"

        override fun close() {
            running = false
            runCatching { serverSocket.close() }
            executor.shutdownNow()
        }
    }
}
