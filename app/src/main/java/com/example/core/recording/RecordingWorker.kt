package com.example.core.recording

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.delay

class RecordingWorker(
    context: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(context, workerParams) {

    override suspend fun doWork(): Result {
        val radioName = inputData.getString(RadioRecordingService.EXTRA_RADIO_NAME) ?: "Rádio"
        val streamUrl = inputData.getString(RadioRecordingService.EXTRA_STREAM_URL) ?: return Result.failure()
        val durationMs = inputData.getLong("extra_duration_ms", 3600000L) // Default 1 hour
        val fileName = "scheduled_${System.currentTimeMillis()}.mp3"

        val started = RadioRecordingService.start(applicationContext, radioName, streamUrl, fileName)
        if (!started) {
            return Result.failure()
        }

        // The worker waits for the duration then stops the service
        // (This is a simplified approach; in a robust app, the service might manage its own duration)
        return try {
            // We use a delay to keep the worker alive while the service records
            // Note: WorkManager has a timeout, so for very long recordings, 
            // the service should be the one to stop itself based on an alarm or similar.
            delay(durationMs)
            RadioRecordingService.stop(applicationContext)
            Result.success()
        } catch (e: Exception) {
            RadioRecordingService.stop(applicationContext)
            Result.failure()
        }
    }
}
