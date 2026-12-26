package com.example.core.navigation

import java.net.URI
import java.net.URLDecoder

object DeepLinkParser {
    private val supportedHosts = setOf("lydracast.app", "www.lydracast.app", "castflow.app", "www.castflow.app")
    private val supportedSchemes = setOf("lydracast", "castflow")

    fun extractEpisodeId(rawUri: String?): String? {
        if (rawUri.isNullOrBlank()) return null
        val uri = try {
            URI(rawUri.trim())
        } catch (_: Exception) {
            return null
        }

        val scheme = uri.scheme?.lowercase() ?: return null
        val host = uri.host?.lowercase() ?: ""
        val pathSegments = (uri.rawPath ?: "")
            .split('/')
            .filter { it.isNotBlank() }

        val queryId = parseQueryParam(uri.rawQuery, "id")
            ?: parseQueryParam(uri.rawQuery, "episodeId")

        val rawId: String? = when {
            scheme in supportedSchemes && host == "episode" -> {
                pathSegments.firstOrNull() ?: queryId
            }
            (scheme == "https" || scheme == "http") && host in supportedHosts -> {
                val epIndex = pathSegments.indexOfFirst { it.equals("episode", ignoreCase = true) }
                if (epIndex != -1 && epIndex + 1 < pathSegments.size) {
                    pathSegments[epIndex + 1]
                } else {
                    queryId
                }
            }
            else -> null
        }

        return rawId
            ?.let {
                try {
                    URLDecoder.decode(it, "UTF-8")
                } catch (_: Exception) {
                    it
                }
            }
            ?.trim()
            ?.takeIf { it.isNotBlank() }
    }

    fun extractStartPositionMs(rawUri: String?): Long? {
        if (rawUri.isNullOrBlank()) return null
        val uri = try {
            URI(rawUri.trim())
        } catch (_: Exception) {
            return null
        }

        val positionMs = parseQueryParam(uri.rawQuery, "positionMs")?.toLongOrNull()
        if (positionMs != null && positionMs >= 0L) return positionMs

        val seconds = parseQueryParam(uri.rawQuery, "t")?.toLongOrNull()
        return if (seconds != null && seconds >= 0L) seconds * 1000L else null
    }

    private fun parseQueryParam(rawQuery: String?, key: String): String? {
        if (rawQuery.isNullOrBlank()) return null
        return rawQuery.split('&')
            .mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx <= 0) null
                else part.substring(0, idx) to part.substring(idx + 1)
            }
            .firstOrNull { (k, _) -> k.equals(key, ignoreCase = true) }
            ?.second
    }
}
