package com.example.core.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.database.AppDatabase
import com.example.data.repository.CloudSyncRepository

class SyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val repository = CloudSyncRepository.getInstance(applicationContext)
        return try {
            // First download and merge cloud subscriptions/state into local Room
            repository.downloadBackup()
            // Then upload updated local state to cloud
            repository.uploadBackup()
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
