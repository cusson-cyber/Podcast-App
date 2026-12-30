package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.core.player.PlaybackHandoffCandidate
import com.example.data.UserPreferencesRepository
import com.example.data.database.AppDatabase
import com.example.data.database.PodcastChannel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

enum class CloudSyncStatus {
    LOCAL,
    SYNCING,
    SYNCED,
    OFFLINE,
    ERROR
}

class CloudSyncRepository(
    private val context: Context,
    private val db: AppDatabase
) {
    private val TAG = "CloudSync"
    private val syncScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, t -> Log.e(TAG, "Uncaught sync coroutine error", t) }
    )

    private val _handoffCandidate = MutableStateFlow<PlaybackHandoffCandidate?>(null)
    val handoffCandidate: StateFlow<PlaybackHandoffCandidate?> = _handoffCandidate.asStateFlow()

    private val _syncStatus = MutableStateFlow(CloudSyncStatus.LOCAL)
    val syncStatus: StateFlow<CloudSyncStatus> = _syncStatus.asStateFlow()

    private val _lastSyncedAtMs = MutableStateFlow<Long?>(null)
    val lastSyncedAtMs: StateFlow<Long?> = _lastSyncedAtMs.asStateFlow()

    private fun markSynced(timestampMs: Long = System.currentTimeMillis()) {
        _syncStatus.value = CloudSyncStatus.SYNCED
        _lastSyncedAtMs.value = maxOf(_lastSyncedAtMs.value ?: 0L, timestampMs)
    }

    private fun markSyncFailure(error: Throwable) {
        val msg = error.message?.lowercase().orEmpty()
        val isUnavailable = (error as? com.google.firebase.firestore.FirebaseFirestoreException)?.code ==
            com.google.firebase.firestore.FirebaseFirestoreException.Code.UNAVAILABLE
        _syncStatus.value = if (isUnavailable || "offline" in msg || "unavailable" in msg || "network" in msg) {
            CloudSyncStatus.OFFLINE
        } else {
            CloudSyncStatus.ERROR
        }
    }

    fun dismissHandoffBanner() {
        _handoffCandidate.value = null
    }

    private val firestore: FirebaseFirestore? by lazy {
        try {
            val dbId = context.applicationContext.getString(R.string.firestore_database_id)
            if (dbId.isNotBlank()) FirebaseFirestore.getInstance(dbId) else FirebaseFirestore.getInstance()
        } catch (e: Exception) {
            Log.e(TAG, "Firebase Firestore not initialized", e)
            runCatching { FirebaseFirestore.getInstance() }.getOrNull()
        }
    }

    private val auth: FirebaseAuth? by lazy {
        try {
            FirebaseAuth.getInstance()
        } catch (e: Exception) {
            Log.e(TAG, "Firebase Auth not initialized", e)
            null
        }
    }

    suspend fun ratePodcast(podcastId: String, rating: Int) {
        val userId = auth?.currentUser?.uid ?: return
        val safePodcastId = podcastId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120).ifBlank { return }
        val safeRating = rating.coerceIn(1, 5)
        val docPath = "podcasts/$safePodcastId/ratings/$userId"
        Log.d(TAG, "Saving rating for podcast $safePodcastId: $safeRating")
        withContext(Dispatchers.IO) {
            try {
                val ratingData = mapOf(
                    "userId" to userId,
                    "podcastId" to safePodcastId,
                    "rating" to safeRating,
                    "timestamp" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                firestore?.collection("podcasts")
                    ?.document(safePodcastId)
                    ?.collection("ratings")
                    ?.document(userId)
                    ?.set(ratingData)
                    ?.await()
                Log.d(TAG, "Rating saved for podcast $safePodcastId")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docPath)
            }
        }
    }

    suspend fun updateThemePreference(theme: String) {
        val userId = auth?.currentUser?.uid ?: return
        val docPath = "users/$userId"
        Log.d(TAG, "Syncing theme preference to Firestore: $theme")
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            UserPreferencesRepository(context).saveLastUpdated(now)
            try {
                firestore?.collection("users")?.document(userId)
                    ?.update(mapOf("themePreference" to theme, "lastUpdated" to now))
                    ?.await()
                Log.d(TAG, "Theme preference synced to Firestore")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                try {
                    firestore?.collection("users")?.document(userId)
                        ?.set(mapOf("themePreference" to theme, "lastUpdated" to now), SetOptions.merge())
                        ?.await()
                    Log.d(TAG, "Theme preference synced to Firestore (via merge)")
                } catch (e2: CancellationException) {
                    throw e2
                } catch (e2: Exception) {
                    handleFirestoreError(e2, OperationType.UPDATE, docPath)
                }
            }
        }
    }

    suspend fun updateDiscoveryRegion(regionCode: String) {
        val userId = auth?.currentUser?.uid ?: return
        val docPath = "users/$userId"
        val cleanCode = if (regionCode in setOf("ALL", "BR", "PT", "EN", "FR")) regionCode else "ALL"
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            UserPreferencesRepository(context).saveLastUpdated(now)
            try {
                firestore?.collection("users")?.document(userId)
                    ?.update(mapOf("discoveryRegion" to cleanCode, "lastUpdated" to now))
                    ?.await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                try {
                    firestore?.collection("users")?.document(userId)
                        ?.set(mapOf("discoveryRegion" to cleanCode, "lastUpdated" to now), SetOptions.merge())
                        ?.await()
                } catch (e2: CancellationException) {
                    throw e2
                } catch (e2: Exception) {
                    handleFirestoreError(e2, OperationType.UPDATE, docPath)
                }
            }
        }
    }

    suspend fun updateDiscoveryCategoryPrefs(mode: String, keys: Collection<String>) {
        val userId = auth?.currentUser?.uid ?: return
        val docPath = "users/$userId"
        val cleanMode = if (mode in setOf("mixed", "expanded", "multi")) mode else "mixed"
        val cleanKeys = keys.map { it.trim() }.filter { it.isNotBlank() }.distinct().take(50)
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            UserPreferencesRepository(context).saveLastUpdated(now)
            val fields = mapOf("discoveryCategoryMode" to cleanMode, "discoveryCategoryKeys" to cleanKeys, "lastUpdated" to now)
            try {
                firestore?.collection("users")?.document(userId)?.update(fields)?.await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                try {
                    firestore?.collection("users")?.document(userId)?.set(fields, SetOptions.merge())?.await()
                } catch (e2: CancellationException) {
                    throw e2
                } catch (e2: Exception) {
                    handleFirestoreError(e2, OperationType.UPDATE, docPath)
                }
            }
        }
    }

    suspend fun createBackupPayload(): PodcastBackup =
        CloudBackupSyncCoordinator.buildBackupPayload(context, db)

    suspend fun subscribePodcast(channel: PodcastChannel) {
        val userId = auth?.currentUser?.uid
        Log.d(TAG, "Subscribing to podcast: ${channel.feedUrl} for user: $userId")
        withContext(Dispatchers.IO) {
            try {
                val now = System.currentTimeMillis()
                val existing = db.podcastChannelDao().getChannelByUrl(channel.feedUrl)
                val updatedChannel = channel.copy(
                    imageUrl = channel.imageUrl.ifBlank { existing?.imageUrl ?: "" },
                    rssImageUrl = channel.rssImageUrl.ifBlank { existing?.rssImageUrl ?: "" },
                    isSubscribed = true,
                    lastUpdatedTimestamp = now
                )
                db.podcastChannelDao().upsertChannel(updatedChannel)
                UserPreferencesRepository(context).saveLastUpdated(now)
                if (userId != null) uploadBackup()
                Log.d(TAG, "Successfully subscribed locally and synced if logged in")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to subscribe to ${channel.feedUrl}", e)
            }
        }
    }

    suspend fun unsubscribePodcast(channel: PodcastChannel) {
        val userId = auth?.currentUser?.uid
        Log.d(TAG, "Unsubscribing from podcast: ${channel.feedUrl} for user: $userId")
        withContext(Dispatchers.IO) {
            try {
                val now = System.currentTimeMillis()
                db.podcastChannelDao().updateSubscriptionStatus(channel.feedUrl, false)
                UserPreferencesRepository(context).saveLastUpdated(now)
                if (userId != null) uploadBackup()
                Log.d(TAG, "Successfully unsubscribed locally and synced if logged in")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to unsubscribe from ${channel.feedUrl}", e)
            }
        }
    }

    suspend fun syncDownloadedEpisode(episodeId: String, isDownloaded: Boolean) {
        withContext(Dispatchers.IO) {
            val prefs = UserPreferencesRepository(context)
            if (isDownloaded) prefs.markEpisodeDownloaded(episodeId) else prefs.unmarkEpisodeDownloaded(episodeId)

            val userId = auth?.currentUser?.uid ?: return@withContext
            val updatedIds = prefs.downloadedEpisodeIdsFlow.first().toList().take(5000)
            val now = prefs.getLastUpdated() ?: System.currentTimeMillis()
            try {
                firestore?.collection("users")?.document(userId)
                    ?.update(mapOf("downloadedEpisodeIds" to updatedIds, "lastUpdated" to now))
                    ?.await()
                Log.d(TAG, "Download state synced to Firestore ($episodeId -> $isDownloaded)")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Direct download sync failed, falling back to full backup upload", e)
                uploadBackup()
            }
        }
    }

    suspend fun clearDownloadedEpisodesSync() {
        withContext(Dispatchers.IO) {
            val prefs = UserPreferencesRepository(context)
            prefs.clearDownloadedEpisodeIds()

            val userId = auth?.currentUser?.uid ?: return@withContext
            val now = prefs.getLastUpdated() ?: System.currentTimeMillis()
            try {
                firestore?.collection("users")?.document(userId)
                    ?.update(mapOf("downloadedEpisodeIds" to emptyList<String>(), "lastUpdated" to now))
                    ?.await()
                Log.d(TAG, "Cleared downloads synced to Firestore")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Direct clear downloads sync failed, falling back to full backup upload", e)
                uploadBackup()
            }
        }
    }

    suspend fun uploadBackup() {
        val userId = auth?.currentUser?.uid ?: run {
            _syncStatus.value = CloudSyncStatus.LOCAL
            return
        }
        val docPath = "users/$userId"
        _syncStatus.value = CloudSyncStatus.SYNCING
        Log.d(TAG, "Uploading backup for user: $userId")
        withContext(Dispatchers.IO) {
            try {
                val backup = createBackupPayload()
                firestore?.collection("users")?.document(userId)
                    ?.set(backup.toFirestoreDto())
                    ?.await()
                markSynced()
                Log.d(TAG, "Backup uploaded successfully")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                markSyncFailure(e)
                handleFirestoreError(e, OperationType.WRITE, docPath)
            }
        }
    }

    suspend fun downloadBackup() {
        val userId = auth?.currentUser?.uid ?: run {
            _syncStatus.value = CloudSyncStatus.LOCAL
            return
        }
        val docPath = "users/$userId"
        _syncStatus.value = CloudSyncStatus.SYNCING
        Log.d(TAG, "Downloading backup for user: $userId")
        withContext(Dispatchers.IO) {
            try {
                val docRef = firestore?.collection("users")?.document(userId)
                val snapshot = docRef?.get()?.await()

                if (snapshot != null && snapshot.exists()) {
                    val backup = try {
                        snapshot.toObject(PodcastBackupFirestoreDto::class.java)?.toBackup()
                    } catch (e: Exception) {
                        Log.w(TAG, "Type mismatch in Firestore document, creating fresh one", e)
                        null
                    }
                    if (backup != null) {
                        Log.d(TAG, "Backup downloaded successfully, evaluating handoff & restoring...")
                        evaluateHandoffFromBackup(backup)
                        restoreBackup(backup)
                        markSynced()
                    } else {
                        Log.w(TAG, "Backup was null or corrupted, uploading current state")
                        uploadBackup()
                    }
                } else {
                    Log.d(TAG, "No backup found for user. Initializing default document with local state...")
                    uploadBackup()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                markSyncFailure(e)
                handleFirestoreError(e, OperationType.GET, docPath)
            }
        }
    }

    private var snapshotListener: ListenerRegistration? = null

    fun startRealTimeSync() {
        val user = auth?.currentUser ?: return
        if (snapshotListener != null) return
        val docPath = "users/${user.uid}"
        if (_syncStatus.value == CloudSyncStatus.LOCAL) {
            _syncStatus.value = CloudSyncStatus.SYNCING
        }

        snapshotListener = firestore?.collection("users")?.document(user.uid)
            ?.addSnapshotListener { snapshot, e ->
                if (e != null) {
                    if (auth?.currentUser?.uid == user.uid) {
                        markSyncFailure(e)
                        handleFirestoreError(e, OperationType.GET, docPath)
                    }
                    return@addSnapshotListener
                }

                if (snapshot != null && snapshot.exists()) {
                    val backup = try {
                        snapshot.toObject(PodcastBackupFirestoreDto::class.java)?.toBackup()
                    } catch (ex: Exception) {
                        Log.w(TAG, "Failed to deserialize real-time backup snapshot", ex)
                        null
                    }
                    if (backup != null) {
                        if (snapshot.metadata.isFromCache) {
                            if (_syncStatus.value == CloudSyncStatus.SYNCING && backup.lastUpdated > 0L) {
                                _lastSyncedAtMs.value = maxOf(_lastSyncedAtMs.value ?: 0L, backup.lastUpdated)
                            }
                        } else {
                            markSynced()
                        }
                        syncScope.launch {
                            try {
                                evaluateHandoffFromBackup(backup)
                                val localLastUpdated = UserPreferencesRepository(context).getLastUpdated()
                                if (backup.lastUpdated > (localLastUpdated ?: 0L)) {
                                    Log.d(TAG, "Remote backup is newer, restoring...")
                                    restoreBackup(backup)
                                }
                            } catch (ex: Exception) {
                                Log.w(TAG, "Failed to restore real-time backup", ex)
                            }
                        }
                    }
                }
            }
    }

    fun stopRealTimeSync() {
        snapshotListener?.remove()
        snapshotListener = null
        _syncStatus.value = CloudSyncStatus.LOCAL
        _lastSyncedAtMs.value = null
        _handoffCandidate.value = null
    }

    suspend fun evaluateHandoffFromBackup(backup: PodcastBackup) {
        withContext(Dispatchers.IO) {
            try {
                _handoffCandidate.value = CloudBackupSyncCoordinator.evaluateHandoffCandidate(context, db, backup)
            } catch (e: Exception) {
                Log.w(TAG, "Failed to evaluate cross-device handoff", e)
            }
        }
    }

    suspend fun restoreBackup(backup: PodcastBackup) {
        CloudBackupSyncCoordinator.restoreBackupPayload(
            context = context,
            db = db,
            backup = backup,
            onUploadMissingLocalDownloads = ::uploadBackup
        )
    }

    companion object {
        @Volatile
        private var INSTANCE: CloudSyncRepository? = null

        fun getInstance(context: Context): CloudSyncRepository {
            return INSTANCE ?: synchronized(this) {
                val db = AppDatabase.getDatabase(context)
                INSTANCE ?: CloudSyncRepository(context, db).also { INSTANCE = it }
            }
        }
    }
}
