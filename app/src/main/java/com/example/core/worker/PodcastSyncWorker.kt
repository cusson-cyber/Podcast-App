package com.example.core.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.database.AppDatabase
import com.example.data.repository.CastRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext

class PodcastSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val db = AppDatabase.getDatabase(applicationContext)
        val repository = CastRepository(
            applicationContext,
            com.example.data.repository.RemoteConfigRepository(applicationContext),
            com.example.data.rss.RssParser()
        )
        
        try {
            val channels = repository.allSubscribedChannels.firstOrNull() ?: emptyList()
            channels.forEach { channel ->
                repository.syncChannel(channel)
            }
            Result.success()
        } catch (e: Exception) {
            android.util.Log.e("PodcastSyncWorker", "Sync failed", e)
            Result.retry()
        }
    }
}
