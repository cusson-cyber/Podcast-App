package com.example.core.recording

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.*

class RadioRecordingService : Service() {

    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(
        Dispatchers.IO + serviceJob + CoroutineExceptionHandler { _, t -> Log.e("RadioRecordingService", "Uncaught coroutine error", t) }
    )
    private val isRecording = AtomicBoolean(false)
    private val client = OkHttpClient()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        isServiceActive = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val streamUrl = intent?.getStringExtra(EXTRA_STREAM_URL)
        val radioName = intent?.getStringExtra(EXTRA_RADIO_NAME) ?: "Rádio"
        val fileName = intent?.getStringExtra(EXTRA_FILE_NAME) ?: "recording_${System.currentTimeMillis()}.mp3"

        if (action == ACTION_STOP) {
            stopRecording()
            return START_NOT_STICKY
        }

        if (!streamUrl.isNullOrBlank() && !isRecording.get()) {
            startRecording(radioName, streamUrl, fileName)
        } else if (streamUrl.isNullOrBlank() && !isRecording.get()) {
            stopSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    private fun startRecording(radioName: String, streamUrl: String, fileName: String) {
        isRecording.set(true)
        createNotificationChannel()
        val notification = createNotification(radioName, "Gravando...")
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e("RadioRecordingService", "Failed to enter foreground", e)
            isRecording.set(false)
            stopSelf()
            return
        }

        serviceScope.launch {
            try {
                val request = Request.Builder().url(streamUrl).build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val inputStream = response.body?.byteStream()
                        if (inputStream != null) {
                            val dir = getExternalFilesDir(null)
                            dir?.mkdirs()
                            val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                            val file = File(dir, safeName)
                            inputStream.use { input ->
                                FileOutputStream(file).use { output ->
                                    val buffer = ByteArray(8192)
                                    while (isRecording.get()) {
                                        val bytesRead = input.read(buffer)
                                        if (bytesRead == -1) break
                                        output.write(buffer, 0, bytesRead)
                                    }
                                    output.flush()
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("RadioRecordingService", "Error recording radio stream", e)
            } finally {
                isRecording.set(false)
                stopSelf()
            }
        }
    }

    private fun stopRecording() {
        isRecording.set(false)
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (e: Exception) {
            Log.w("RadioRecordingService", "Error stopping foreground", e)
        }
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Gravação de Rádio",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun createNotification(radioName: String, status: String): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)

        val stopIntent = Intent(this, RadioRecordingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(this, 1, stopIntent, PendingIntent.FLAG_IMMUTABLE)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(radioName)
            .setContentText(status)
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Parar", stopPendingIntent)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        isServiceActive = false
        super.onDestroy()
        isRecording.set(false)
        serviceJob.cancel()
    }

    companion object {
        const val CHANNEL_ID = "recording_channel"
        const val NOTIFICATION_ID = 3001
        const val ACTION_STOP = "com.example.ACTION_STOP_RECORDING"
        const val EXTRA_STREAM_URL = "extra_stream_url"
        const val EXTRA_RADIO_NAME = "extra_radio_name"
        const val EXTRA_FILE_NAME = "extra_file_name"

        @Volatile
        private var isServiceActive = false

        fun start(context: Context, radioName: String, streamUrl: String, fileName: String): Boolean {
            return try {
                val intent = Intent(context, RadioRecordingService::class.java).apply {
                    putExtra(EXTRA_RADIO_NAME, radioName)
                    putExtra(EXTRA_STREAM_URL, streamUrl)
                    putExtra(EXTRA_FILE_NAME, fileName)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (e: Exception) {
                Log.w("RadioRecordingService", "Cannot start recording service", e)
                false
            }
        }

        fun stop(context: Context) {
            if (!isServiceActive) return
            try {
                val intent = Intent(context, RadioRecordingService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
            } catch (e: Exception) {
                Log.w("RadioRecordingService", "Cannot stop recording service", e)
            }
        }
    }
}
