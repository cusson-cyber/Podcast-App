package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.data.database.PodcastEpisode
import java.io.File

/**
 * Evaluates whether streaming remote audio chunks for on-demand AI transcription
 * should pause for explicit user confirmation under Data Saver or metered cellular networks.
 */
object DataSaverNetworkGuard {
    private const val MIN_LOCAL_AUDIO_BYTES = 8_192L

    fun hasValidLocalAudio(episode: PodcastEpisode): Boolean {
        val path = episode.localFilePath ?: return false
        if (path.isBlank()) return false
        val file = File(path)
        return file.exists() && file.length() > MIN_LOCAL_AUDIO_BYTES
    }

    fun isMeteredCellularNetwork(context: Context): Boolean {
        return try {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val activeNetwork = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return cm.isActiveNetworkMetered
            val hasWifiOrEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            if (hasWifiOrEthernet) return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) || cm.isActiveNetworkMetered
        } catch (_: Throwable) {
            false
        }
    }

    fun requiresRemoteAudioConfirmation(
        context: Context,
        episode: PodcastEpisode,
        dataSaverEnabled: Boolean
    ): Boolean {
        if (hasValidLocalAudio(episode)) return false
        return dataSaverEnabled || isMeteredCellularNetwork(context)
    }
}
