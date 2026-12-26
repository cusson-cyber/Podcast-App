package com.example.data.repository

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Environment
import android.util.Log
import com.example.data.database.AppDatabase
import com.example.data.database.PodcastEpisode
import com.example.data.network.NetworkClient
import com.example.data.rss.PodcastUrlResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

class DownloadManager(private val context: Context) {
    private val appContext = context.applicationContext
    private val db = AppDatabase.getDatabase(appContext)
    private val episodeDao = db.episodeDao()

    fun isWifiConnected(): Boolean {
        return try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val activeNetwork = cm.activeNetwork ?: return false
            val capabilities = cm.getNetworkCapabilities(activeNetwork) ?: return false
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        } catch (_: Exception) {
            false
        }
    }

    fun getPodcastsDirectory(): File {
        val dir = appContext.getExternalFilesDir(Environment.DIRECTORY_PODCASTS)
            ?: File(appContext.filesDir, "podcasts")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun getLocalFileForEpisode(episodeId: String): File {
        return File(getPodcastsDirectory(), buildSafeFileName(episodeId))
    }

    data class DownloadStorageStats(
        val episodeCount: Int = 0,
        val totalBytes: Long = 0L,
        val fileSizeByEpisodeId: Map<String, Long> = emptyMap(),
        val channelBreakdowns: List<ChannelStorageBreakdown> = emptyList(),
        val completedDownloadedCount: Int = 0
    )

    fun getEpisodeFileSizeBytes(episode: PodcastEpisode): Long {
        val savedFile = episode.localFilePath?.takeIf { it.isNotBlank() }?.let { File(it) }
        if (savedFile != null && savedFile.isFile && savedFile.length() > 0L) {
            return savedFile.length()
        }
        val canonicalFile = getLocalFileForEpisode(episode.id)
        return if (canonicalFile.isFile && canonicalFile.length() > 0L) canonicalFile.length() else 0L
    }

    fun getStorageStats(
        episodes: List<PodcastEpisode> = emptyList(),
        completedIds: Set<String> = emptySet()
    ): DownloadStorageStats {
        val seenPaths = mutableSetOf<String>()
        var totalBytes = 0L
        var fileCount = 0
        val sizeByEpisodeId = mutableMapOf<String, Long>()
        val validDownloadedEpisodes = mutableListOf<PodcastEpisode>()

        episodes.forEach { ep ->
            val savedFile = ep.localFilePath?.takeIf { it.isNotBlank() }?.let { File(it) }
            val canonicalFile = getLocalFileForEpisode(ep.id)
            val resolvedFile = when {
                savedFile != null && savedFile.isFile && savedFile.length() > 0L -> savedFile
                canonicalFile.isFile && canonicalFile.length() > 0L -> canonicalFile
                else -> null
            }
            if (resolvedFile != null) {
                val len = resolvedFile.length()
                sizeByEpisodeId[ep.id] = len
                validDownloadedEpisodes.add(ep)
                val canonicalPath = runCatching { resolvedFile.canonicalPath }.getOrDefault(resolvedFile.absolutePath)
                if (seenPaths.add(canonicalPath)) {
                    totalBytes += len
                    fileCount++
                }
            } else if (ep.isDownloaded) {
                sizeByEpisodeId[ep.id] = 0L
                validDownloadedEpisodes.add(ep)
            }
        }

        val dir = getPodcastsDirectory()
        dir.listFiles()?.forEach { file ->
            if (file.isFile && !file.name.endsWith(".tmp") && file.length() > 0L) {
                val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
                if (seenPaths.add(canonical)) {
                    totalBytes += file.length()
                    fileCount++
                }
            }
        }

        val breakdowns = StorageRetentionPlanner.buildChannelBreakdowns(validDownloadedEpisodes) { ep ->
            sizeByEpisodeId[ep.id] ?: 0L
        }
        val completedCount = validDownloadedEpisodes.count { it.isListened || it.id in completedIds }
        val count = maxOf(fileCount, validDownloadedEpisodes.size)
        return DownloadStorageStats(
            episodeCount = count,
            totalBytes = totalBytes,
            fileSizeByEpisodeId = sizeByEpisodeId,
            channelBreakdowns = breakdowns,
            completedDownloadedCount = completedCount
        )
    }

    suspend fun enforceStorageAndRetentionPolicies(
        completedIds: Set<String>,
        autoDeleteCompleted: Boolean,
        maxPerChannel: Int,
        storageLimitMb: Int,
        activeEpisodeId: String? = null
    ): StorageCleanupPlan = withContext(Dispatchers.IO) {
        val currentDownloads = episodeDao.getDownloadedEpisodes().first()
        val plan = StorageRetentionPlanner.planCleanup(
            downloadedEpisodes = currentDownloads,
            episodeSizeBytes = { ep -> getEpisodeFileSizeBytes(ep) },
            completedIds = completedIds,
            autoDeleteCompleted = autoDeleteCompleted,
            maxPerChannel = maxPerChannel,
            storageLimitMb = storageLimitMb,
            activeEpisodeId = activeEpisodeId
        )
        plan.episodesToDelete.forEach { ep ->
            deleteDownload(ep)
        }
        plan
    }

    companion object {
        private const val TAG = "DownloadManager"

        fun buildSafeFileName(episodeId: String): String {
            val prefix = episodeId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(40).ifBlank { "ep" }
            val hash = episodeId.hashCode().toUInt().toString(16)
            return "episode_${prefix}_${hash}.mp3"
        }

        fun formatStorageSize(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            return when {
                gb >= 1.0 -> String.format(java.util.Locale.US, "%.2f GB", gb)
                mb >= 0.1 -> String.format(java.util.Locale.US, "%.1f MB", mb)
                else -> String.format(java.util.Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
            }
        }
    }

    suspend fun downloadEpisode(episode: PodcastEpisode, wifiOnly: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            if (wifiOnly && !isWifiConnected()) {
                Log.d(TAG, "Download bloqueado por preferência Wi-Fi: ${episode.id}")
                return@withContext false
            }

            val rawUrl = episode.audioUrl.trim()
            if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) {
                Log.w(TAG, "URL de áudio inválida para download: $rawUrl")
                return@withContext false
            }

            val dir = getPodcastsDirectory()
            val targetFile = File(dir, buildSafeFileName(episode.id))

            // Garante que o episódio existe na base local antes de atualizar o estado
            if (episodeDao.getEpisodeById(episode.id) == null) {
                episodeDao.insertEpisode(episode)
            }

            // Se o ficheiro local já existe e é válido, apenas garante consistência no Room
            if (targetFile.exists() && targetFile.length() > 0L) {
                episodeDao.updateDownloadState(episode.id, true, targetFile.absolutePath)
                return@withContext true
            }

            val resolvedUrl = if (!rawUrl.endsWith(".mp3", true) &&
                !rawUrl.endsWith(".m4a", true) &&
                !rawUrl.endsWith(".aac", true)
            ) {
                runCatching { PodcastUrlResolver.resolveAudioUrl(rawUrl) }.getOrDefault(rawUrl)
            } else {
                rawUrl
            }

            tempFile = File(dir, "${targetFile.name}.tmp")
            if (tempFile.exists()) {
                tempFile.delete()
            }

            val request = Request.Builder()
                .url(resolvedUrl)
                .header("Accept", "audio/*, application/octet-stream, */*")
                .build()

            var bytesWritten = 0L
            NetworkClient.executeWithRetry(request).use { response ->
                val contentType = response.body?.contentType()?.toString()?.lowercase().orEmpty()
                if (!response.isSuccessful || contentType.contains("text/html")) {
                    Log.w(TAG, "Falha HTTP ${response.code} / contentType=$contentType ao baixar ${episode.id}")
                    return@withContext false
                }

                val body = response.body ?: return@withContext false
                body.byteStream().use { input ->
                    tempFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            bytesWritten += read
                        }
                        output.flush()
                    }
                }
            }

            if (bytesWritten <= 0L || !tempFile.exists() || tempFile.length() <= 0L) {
                tempFile.delete()
                return@withContext false
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            val moved = tempFile.renameTo(targetFile) || run {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
                targetFile.exists() && targetFile.length() > 0L
            }

            if (!moved) {
                tempFile.delete()
                return@withContext false
            }

            episodeDao.updateDownloadState(episode.id, true, targetFile.absolutePath)
            Log.d(TAG, "Download concluído localmente (${targetFile.length()} bytes): ${targetFile.absolutePath}")
            true
        } catch (e: CancellationException) {
            try { tempFile?.delete() } catch (_: Exception) {}
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao baixar episódio ${episode.id}: ${e.message}", e)
            try { tempFile?.delete() } catch (_: Exception) {}
            false
        }
    }

    suspend fun deleteDownload(episode: PodcastEpisode) = withContext(Dispatchers.IO) {
        try {
            episode.localFilePath?.let { path ->
                val file = File(path)
                if (file.exists()) {
                    file.delete()
                }
            }
            val canonicalFile = getLocalFileForEpisode(episode.id)
            if (canonicalFile.exists()) {
                canonicalFile.delete()
            }
            val tmpFile = File(getPodcastsDirectory(), "${canonicalFile.name}.tmp")
            if (tmpFile.exists()) {
                tmpFile.delete()
            }
            episodeDao.updateDownloadState(episode.id, false, null)
            Log.d(TAG, "Download local removido para episódio: ${episode.id}")
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao remover download local ${episode.id}: ${e.message}", e)
        }
    }

    suspend fun deleteAllDownloads() = withContext(Dispatchers.IO) {
        try {
            val dir = getPodcastsDirectory()
            dir.listFiles()?.forEach { file ->
                if (file.isFile) {
                    file.delete()
                }
            }
            episodeDao.clearAllOfflineEpisodes()
        } catch (e: Exception) {
            Log.e(TAG, "Erro ao limpar todos os downloads locais: ${e.message}", e)
        }
    }

    /**
     * Verifica consistência entre o estado gravado no Room e os ficheiros reais no dispositivo.
     * - Se o ficheiro canónico existe mas o caminho no Room estava nulo/desatualizado, corrige.
     * - Se o ficheiro físico já não existe no dispositivo, limpa a flag local (para poder ser re-sincronizado).
     */
    suspend fun reconcileLocalDownloads() = withContext(Dispatchers.IO) {
        try {
            val markedDownloaded = episodeDao.getDownloadedEpisodes().first()
            markedDownloaded.forEach { ep ->
                val savedFile = ep.localFilePath?.takeIf { it.isNotBlank() }?.let { File(it) }
                val canonicalFile = getLocalFileForEpisode(ep.id)
                when {
                    savedFile != null && savedFile.exists() && savedFile.length() > 0L -> Unit
                    canonicalFile.exists() && canonicalFile.length() > 0L -> {
                        episodeDao.updateDownloadState(ep.id, true, canonicalFile.absolutePath)
                    }
                    else -> {
                        episodeDao.updateDownloadState(ep.id, false, null)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Falha ao reconciliar downloads locais: ${e.message}")
        }
    }

    fun isDownloaded(episode: PodcastEpisode): Boolean {
        val savedValid = episode.localFilePath?.takeIf { it.isNotBlank() }?.let { path ->
            val f = File(path)
            f.exists() && f.length() > 0L
        } ?: false
        if (episode.isDownloaded && savedValid) return true

        val canonical = getLocalFileForEpisode(episode.id)
        return episode.isDownloaded && canonical.exists() && canonical.length() > 0L
    }
}
