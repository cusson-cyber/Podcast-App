package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.database.AppDatabase
import com.example.data.database.PodcastEpisode
import com.example.data.database.TopicCount
import com.example.data.database.Bookmark
import com.example.data.database.BookmarkHelper
import com.example.data.database.LiveRoom
import com.example.data.repository.CloudSyncRepository
import com.example.data.repository.CloudSyncStatus
import com.example.core.auth.AuthManager
import com.example.core.player.PlaybackManager
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.tasks.await
import java.util.Calendar

data class UserData(
    val name: String,
    val email: String,
    val avatarUrl: String?
)

data class UserMetrics(
    val totalHoursListened: String,
    val favoriteCount: Int,
    val topTopics: List<TopicCount>,
    val mostListened: String,
    val daysListened: Int,
    val starredCount: Int,
    val bookmarkCount: Int
)

data class ProfileState(
    val user: UserData? = null,
    val metrics: UserMetrics,
    val listenedHistory: List<PodcastEpisode> = emptyList()
)

class ProfileViewModel(
    private val db: AppDatabase, 
    private val authManager: AuthManager,
    private val cloudSyncRepository: CloudSyncRepository,
    private val userPrefs: com.example.data.UserPreferencesRepository,
    private val externalLiveRoomFlow: Flow<LiveRoom?> = emptyFlow()
) : ViewModel() {
    val streakDays: StateFlow<Int> = userPrefs.streakDaysFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val syncStatus: StateFlow<CloudSyncStatus> = cloudSyncRepository.syncStatus
    val lastSyncedAtMs: StateFlow<Long?> = cloudSyncRepository.lastSyncedAtMs

    private val historyFlow = db.episodeDao().getHistoryEpisodes()
        .shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)

    val topPodcastData: StateFlow<Pair<String?, String?>> = historyFlow
        .map { history ->
            val thirtyDaysAgo = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000
            val topFeed = history.filter { it.lastPlayedTimestamp > thirtyDaysAgo }
                .groupBy { it.feedUrl }
                .maxByOrNull { it.value.size }
                ?.value?.firstOrNull()
            
            topFeed?.creatorAvatar to topFeed?.creatorName
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null to null)

    val weeklyStats: StateFlow<Pair<List<Int>, String>> = userPrefs.dailyListeningMinutesFlow
        .map { dailyMap ->
            ListeningStatsCalculator.computeWeeklyStats(dailyMap)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf(0, 0, 0, 0, 0, 0, 0) to "0h 0m")

    val lastPausedEpisode: StateFlow<PodcastEpisode?> = userPrefs.lastPlaybackStateFlow.map { lastState ->
        if (lastState != null) {
            val id = lastState.first
            val pos = lastState.second
            val snap = lastState.third
            if (id.isNotBlank()) {
                val ep = db.episodeDao().getEpisodeById(id) ?: snap?.takeIf { it.id == id }?.toPodcastEpisode(pos)
                if (ep != null && !ep.isListened) {
                    val total = ep.fullDurationMs
                    val progress = if (total > 0) pos.toFloat() / total.toFloat() else 0f
                    if (progress < 0.98f) ep.copy(playbackPositionMs = maxOf(ep.playbackPositionMs, pos)) else null
                } else null
            } else null
        } else null
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activeLiveRoomForUser: StateFlow<LiveRoom?> = combine(
        externalLiveRoomFlow,
        db.radioDao().getSubscribedRadios()
    ) { externalRoom, radios ->
        when {
            externalRoom != null && externalRoom.isStreaming -> externalRoom
            radios.isNotEmpty() -> {
                val radio = radios.first()
                LiveRoom(
                    id = radio.id,
                    hostName = radio.name,
                    title = "${radio.name} · Ao Vivo",
                    category = radio.category,
                    viewerCount = 0,
                    isStreaming = true,
                    currentContentUrl = radio.streamUrl,
                    contentType = "radio"
                )
            }
            else -> externalRoom
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun resumeLastEpisode() {
        viewModelScope.launch {
            val lastState = userPrefs.getLastPlaybackState()
            if (lastState != null) {
                val id = lastState.first
                val pos = lastState.second ?: 0L
                if (!id.isNullOrBlank()) {
                    val ep = db.episodeDao().getEpisodeById(id)
                        ?: userPrefs.getLastActiveEpisodeSnapshot()?.takeIf { it.id == id }?.toPodcastEpisode(pos)
                    if (ep != null) {
                        PlaybackManager.playEpisode(
                            context = userPrefs.context,
                            episode = ep,
                            forceFull = true,
                            initialPosition = pos
                        )
                    }
                }
            }
        }
    }

    private val auth: com.google.firebase.auth.FirebaseAuth? by lazy {
        runCatching { com.google.firebase.auth.FirebaseAuth.getInstance() }.getOrNull()
    }

    private val authUserFlow: Flow<com.google.firebase.auth.FirebaseUser?> = kotlinx.coroutines.flow.callbackFlow {
        val firebaseAuth = auth
        if (firebaseAuth == null) {
            trySend(null)
            awaitClose {}
            return@callbackFlow
        }
        val listener = com.google.firebase.auth.FirebaseAuth.AuthStateListener { firebaseAuthState ->
            trySend(firebaseAuthState.currentUser)
        }
        firebaseAuth.addAuthStateListener(listener)
        awaitClose { firebaseAuth.removeAuthStateListener(listener) }
    }

    private val _isSigningIn = MutableStateFlow(false)
    val isSigningIn: StateFlow<Boolean> = _isSigningIn.asStateFlow()

    private val _loginError = MutableStateFlow<String?>(null)
    val loginError: StateFlow<String?> = _loginError.asStateFlow()

    fun clearLoginError() {
        _loginError.value = null
    }

    private val _state = MutableStateFlow<ProfileState?>(null)
    val state: StateFlow<ProfileState?> = _state.asStateFlow()

    init {
        loadData()
    }

    private fun loadData() {
        viewModelScope.launch {
            val listeningPart = combine(
                userPrefs.totalMinutesListenedFlow,
                userPrefs.dailyListeningMinutesFlow,
                db.episodeDao().getFavoriteCount()
            ) { totalMinutes, dailyMap, favoriteCount ->
                Triple(totalMinutes, dailyMap, favoriteCount)
            }
            val libraryPart = combine(
                db.episodeDao().getTopTopics(),
                userPrefs.bookmarksFlow,
                userPrefs.followedCreatorIdsFlow
            ) { topTopics, bookmarks, followed ->
                Triple(topTopics, bookmarks, followed)
            }
            val metricsFlow = combine(listeningPart, libraryPart) { (totalMinutes, dailyMap, favoriteCount), (topTopics, bookmarks, followed) ->
                val effectiveTotalMinutes = maxOf(totalMinutes, dailyMap.values.sum())
                val hours = (effectiveTotalMinutes / 60).toInt()
                val mins = (effectiveTotalMinutes % 60).toInt()

                UserMetrics(
                    totalHoursListened = "${hours}h ${mins}min",
                    favoriteCount = favoriteCount,
                    topTopics = topTopics,
                    mostListened = if (topTopics.isNotEmpty()) topTopics.first().topic else "Vários",
                    daysListened = 0,
                    starredCount = followed.size,
                    bookmarkCount = bookmarks.size
                ) to dailyMap
            }

            combine(
                metricsFlow,
                historyFlow,
                combine(userPrefs.historyEpisodeIdsFlow, userPrefs.historySnapshotsFlow) { ids, snaps -> ids to snaps },
                authUserFlow
            ) { (metrics, dailyMap), historyEpisodes, (historyIds, historySnapshots), currentUser ->
                val uniqueDays = ListeningStatsCalculator.computeUniqueDaysListened(
                    dailyMinutes = dailyMap,
                    historyTimestampsMs = historyEpisodes.map { it.lastPlayedTimestamp }
                )
                val updatedMetrics = metrics.copy(daysListened = uniqueDays)

                val roomById = historyEpisodes.associateBy { it.id }
                val history = historyIds.take(15)
                    .mapNotNull { id ->
                        roomById[id]
                            ?: db.episodeDao().getEpisodeById(id)
                            ?: historySnapshots[id]?.toPodcastEpisode(0L)
                    }
                    .ifEmpty { historyEpisodes.take(15) }

                val userData = currentUser?.let {
                    UserData(it.displayName ?: "Usuário", it.email ?: "sem e-mail", it.photoUrl?.toString())
                }

                ProfileState(user = userData, metrics = updatedMetrics, listenedHistory = history)
            }.collect { newState ->
                _state.value = newState
            }
        }
    }

    fun signIn(context: android.content.Context) {
        viewModelScope.launch {
            _isSigningIn.value = true
            _loginError.value = null
            try {
                val webClientId = try {
                    context.getString(com.example.R.string.default_web_client_id)
                } catch (_: Exception) {
                    _loginError.value = "Configuração de login Google em falta (default_web_client_id)."
                    return@launch
                }

                val result = authManager.signIn(context, webClientId)
                if (result == "ALREADY_SIGNED_IN") {
                    cloudSyncRepository.downloadBackup()
                    cloudSyncRepository.startRealTimeSync()
                } else if (!result.isNullOrBlank()) {
                    val firebaseAuth = auth ?: throw IllegalStateException("FirebaseAuth indisponível")
                    val credential = com.google.firebase.auth.GoogleAuthProvider.getCredential(result, null)
                    firebaseAuth.signInWithCredential(credential).await()
                    cloudSyncRepository.downloadBackup()
                    cloudSyncRepository.startRealTimeSync()
                }
            } catch (e: androidx.credentials.exceptions.GetCredentialCancellationException) {
                android.util.Log.d("ProfileViewModel", "Sign-in cancelled by user")
            } catch (e: Exception) {
                android.util.Log.e("ProfileViewModel", "Sign-in failed", e)
                _loginError.value = "Não foi possível concluir o início de sessão. Verifique a ligação e tente novamente."
            } finally {
                _isSigningIn.value = false
            }
        }
    }

    fun syncNow(onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = try {
                cloudSyncRepository.uploadBackup()
                cloudSyncRepository.downloadBackup()
                cloudSyncRepository.syncStatus.value == CloudSyncStatus.SYNCED
            } catch (e: Exception) {
                android.util.Log.e("ProfileViewModel", "Manual sync failed", e)
                false
            }
            onResult(ok)
        }
    }

    fun clearListeningHistory() {
        viewModelScope.launch {
            try {
                userPrefs.updateHistory(emptyList())
                cloudSyncRepository.uploadBackup()
            } catch (e: Exception) {
                android.util.Log.e("ProfileViewModel", "Failed to clear listening history", e)
            }
        }
    }

    val bookmarks: StateFlow<List<Bookmark>> = userPrefs.bookmarksFlow
        .map { list ->
            list.sortedWith(compareByDescending<Bookmark> { it.createdAtMs }.thenBy { it.timestampMs })
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun updateBookmarkNote(bookmark: Bookmark, newNote: String) {
        viewModelScope.launch {
            try {
                userPrefs.updateBookmarkNote(bookmark, newNote)
                runCatching { cloudSyncRepository.uploadBackup() }
            } catch (e: Exception) {
                android.util.Log.e("ProfileViewModel", "Failed to update bookmark note", e)
            }
        }
    }

    fun deleteBookmark(bookmark: Bookmark) {
        viewModelScope.launch {
            try {
                userPrefs.removeBookmark(bookmark)
                runCatching { cloudSyncRepository.uploadBackup() }
            } catch (e: Exception) {
                android.util.Log.e("ProfileViewModel", "Failed to delete bookmark", e)
            }
        }
    }

    fun playBookmark(bookmark: Bookmark, onNotFound: () -> Unit = {}) {
        viewModelScope.launch {
            val activeEp = PlaybackManager.activeEpisodeState.value?.takeIf { it.id == bookmark.episodeId }
            val targetEp = activeEp ?: db.episodeDao().getEpisodeById(bookmark.episodeId)
            if (targetEp != null) {
                if (PlaybackManager.getCurrentEpisodeId() == targetEp.id) {
                    PlaybackManager.seekToMs(userPrefs.context, bookmark.timestampMs.toInt())
                    if (!PlaybackManager.isPlaying.value) {
                        PlaybackManager.togglePlayPause(userPrefs.context)
                    }
                } else {
                    PlaybackManager.playEpisode(
                        context = userPrefs.context,
                        episode = targetEp,
                        forceFull = true,
                        initialPosition = bookmark.timestampMs
                    )
                }
            } else {
                onNotFound()
            }
        }
    }

    fun shareBookmark(context: android.content.Context, bookmark: Bookmark) {
        val shareText = BookmarkHelper.buildBookmarkShareText(bookmark)
        val sendIntent = android.content.Intent().apply {
            action = android.content.Intent.ACTION_SEND
            putExtra(android.content.Intent.EXTRA_TEXT, shareText)
            putExtra(android.content.Intent.EXTRA_SUBJECT, bookmark.episodeTitle.ifBlank { "Marcador LydraCast" })
            type = "text/plain"
        }
        val chooser = android.content.Intent.createChooser(sendIntent, "Partilhar Marcador").apply {
            if (context !is android.app.Activity) addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
            .onFailure { android.widget.Toast.makeText(context, "Não foi possível partilhar o marcador", android.widget.Toast.LENGTH_SHORT).show() }
    }

    fun signOut() {
        cloudSyncRepository.stopRealTimeSync()
        runCatching { auth?.signOut() }
    }
}
