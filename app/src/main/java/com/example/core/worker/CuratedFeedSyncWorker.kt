package com.example.core.worker

import android.content.Context
import android.util.Log
import androidx.work.*
import com.example.data.repository.LydraSheetRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * Worker responsável por sincronizar os feeds curados do Google Sheets em background.
 */
class CuratedFeedSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        Log.d("CuratedFeedSyncWorker", "Executando sincronização periódica a partir do Google Sheets...")
        val repository = LydraSheetRepository.getInstance(applicationContext)
        
        try {
            val result = repository.fetchAndSyncSheet(forceRefresh = true)
            if (result.isSuccess) {
                Result.success()
            } else {
                if (runAttemptCount < 3) Result.retry() else Result.failure()
            }
        } catch (e: Exception) {
            Log.e("CuratedFeedSyncWorker", "Falha na sincronização em background", e)
            if (runAttemptCount < 3) {
                Result.retry()
            } else {
                Result.failure()
            }
        }
    }

    companion object {
        private const val WORK_NAME = "CuratedFeedSyncWork"

        /**
         * Agenda a sincronização periódica a cada 2 minutos (ou o mínimo permitido pelo sistema).
         * Nota: O Android impõe um mínimo de 15 minutos para PeriodicWorkRequest.
         * Para 2 minutos exatos, usaríamos OneTimeWorkRequest com encadeamento ou AlarmManager,
         * mas seguiremos a recomendação do WorkManager para estabilidade.
         */
        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val syncRequest = PeriodicWorkRequestBuilder<CuratedFeedSyncWorker>(
                6, TimeUnit.HOURS
            ).setConstraints(constraints)
             .build()

            runCatching {
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    syncRequest
                )
            }
        }
        
        /**
         * Execução imediata (On-Demand).
         */
        fun startNow(context: Context) {
            val syncRequest = OneTimeWorkRequestBuilder<CuratedFeedSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            runCatching {
                WorkManager.getInstance(context).enqueue(syncRequest)
            }
        }
    }
}
