package com.example.data.repository

import android.content.Context
import com.example.data.database.PodcastChannel
import kotlinx.coroutines.flow.Flow

/**
 * CuratedRssRepository - Redireciona e delega exclusivamente para o LydraSheetRepository,
 * garantindo que a planilha do Google Sheets seja a ÚNICA fonte de verdade dos podcasts curados.
 */
class CuratedRssRepository(context: Context) {
    private val sheetRepository = LydraSheetRepository.getInstance(context)

    fun getFeedsByCategory(category: String): Flow<List<PodcastChannel>> {
        return sheetRepository.getFeedsByCategory(category)
    }

    fun getFeedsByZone(zone: String): Flow<List<PodcastChannel>> {
        return sheetRepository.getFeedsBySection(zone)
    }

    fun getAllFeeds(): Flow<List<PodcastChannel>> {
        return sheetRepository.getAllFeeds()
    }

    suspend fun syncCuratedFeedsFromFirestore() {
        sheetRepository.fetchAndSyncSheet(forceRefresh = true)
    }
}
