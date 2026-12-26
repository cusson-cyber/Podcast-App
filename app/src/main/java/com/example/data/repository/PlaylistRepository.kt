package com.example.data.repository

import android.app.Application
import com.example.data.database.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.*

class PlaylistRepository(application: Application) {
    private val db = AppDatabase.getDatabase(application)
    private val manualDao = db.manualPlaylistDao()
    private val magicDao = db.magicMixDao()
    private val episodeDao = db.episodeDao()

    val manualPlaylists: Flow<List<ManualPlaylistWithEpisodes>> = manualDao.getAllManualPlaylists().map { playlists ->
        playlists.map { playlist ->
            ManualPlaylistWithEpisodes(playlist, manualDao.getEpisodesForPlaylistSync(playlist.id))
        }
    }

    val magicMixes: Flow<List<MagicMixWithEpisodes>> = magicDao.getAllMagicMixes().map { mixes ->
        mixes.map { mix ->
            MagicMixWithEpisodes(mix, magicDao.getEpisodesForMixSync(mix.id))
        }
    }

    val continueListening: Flow<List<PodcastEpisode>> = episodeDao.getContinueListeningEpisodes()

    fun getRecentSubscribedEpisodes(): Flow<List<PodcastEpisode>> {
        val sevenDaysAgo = System.currentTimeMillis() - (7 * 24 * 60 * 60 * 1000L)
        return episodeDao.getRecentSubscribedEpisodes(sevenDaysAgo)
    }

    fun getHeardYesterdayFlow(): Flow<List<PodcastEpisode>> {
        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val todayStart = calendar.timeInMillis
        val yesterdayStart = todayStart - 86_400_000L
        val yesterdayEnd = todayStart - 1L
        return episodeDao.getEpisodesPlayedInRange(yesterdayStart, yesterdayEnd)
    }

    suspend fun createManualPlaylist(title: String): String {
        val id = UUID.randomUUID().toString()
        manualDao.insertPlaylist(ManualPlaylist(id = id, title = title))
        return id
    }

    suspend fun deletePlaylist(playlistId: String) {
        val playlist = manualDao.getPlaylistById(playlistId)
        if (playlist != null) {
            manualDao.deletePlaylist(playlist)
        }
    }

    suspend fun addEpisodeToManualPlaylist(playlistId: String, episodeId: String) {
        manualDao.insertEpisodeToPlaylist(PlaylistEpisodeCrossRef(playlistId, episodeId))
    }

    suspend fun removeEpisodeFromManualPlaylist(playlistId: String, episodeId: String) {
        manualDao.removeEpisodeFromPlaylist(playlistId, episodeId)
    }

    fun getEpisodesForManualPlaylist(playlistId: String): Flow<List<PodcastEpisode>> =
        manualDao.getEpisodesForPlaylist(playlistId)

    suspend fun saveMagicMix(mix: MagicMixPlaylist, episodes: List<PodcastEpisode>) {
        magicDao.insertMagicMix(mix)
        episodes.forEachIndexed { index, ep ->
            magicDao.insertEpisodeToMix(MagicMixEpisodeCrossRef(mix.id, ep.id, index))
        }
    }

    suspend fun deleteMagicMix(mixId: String) {
        magicDao.deleteMagicMixById(mixId)
    }

    suspend fun removeEpisodeFromMagicMix(mixId: String, episodeId: String) {
        magicDao.removeEpisodeFromMix(mixId, episodeId)
    }

    fun getEpisodesForMagicMix(mixId: String): Flow<List<PodcastEpisode>> =
        magicDao.getEpisodesForMix(mixId)
}
