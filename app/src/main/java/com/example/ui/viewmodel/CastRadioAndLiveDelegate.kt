package com.example.ui.viewmodel

import android.app.Application
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.core.player.PlaybackManager
import com.example.core.recording.RadioRecordingService
import com.example.core.recording.RecordingWorker
import com.example.data.database.GlobalRadios
import com.example.data.database.LiveRoom
import com.example.data.database.PodcastEpisode
import com.example.data.database.RadioStationEntity
import com.example.data.database.ScheduledRecordingEntity
import com.example.data.repository.CastRepository
import com.example.data.repository.LiveRoomsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
internal class CastRadioAndLiveDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository
) {
    private val liveRoomsRepo by lazy { LiveRoomsRepository(application.applicationContext) }

    private val _selectedRoomId = MutableStateFlow<String?>(null)
    private val _liveRoomError = MutableStateFlow<String?>(null)
    val liveRoomError: StateFlow<String?> = _liveRoomError.asStateFlow()

    val activeRooms: StateFlow<List<LiveRoom>> = liveRoomsRepo.observeActiveRooms()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val liveRoom: StateFlow<LiveRoom> = _selectedRoomId
        .flatMapLatest { roomId ->
            if (roomId.isNullOrBlank()) flowOf(LiveRoom())
            else liveRoomsRepo.observeRoomSession(roomId).map { it ?: LiveRoom(id = roomId) }
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), LiveRoom())

    val activeLiveRoom: StateFlow<LiveRoom?> = activeRooms
        .map { it.firstOrNull { room -> room.isStreaming } }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), null)

    val subscribedRadios = repository.getSubscribedRadios().stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
    val allRadios = repository.getAllRadios().stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())
    val pendingRecordings = repository.getPendingRecordings().stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeLiveRoomForUser: StateFlow<LiveRoom?> = combine(
        liveRoom,
        activeRooms,
        subscribedRadios
    ) { userRoom, rooms, radios ->
        when {
            userRoom.id.isNotBlank() && userRoom.isStreaming -> userRoom
            rooms.isNotEmpty() -> rooms.firstOrNull { it.isStreaming }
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
            else -> null
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5000), null)

    private val _isLiveScreenVisible = MutableStateFlow(false)
    val isLiveScreenVisible: StateFlow<Boolean> = _isLiveScreenVisible.asStateFlow()

    private val _radioSearchQuery = MutableStateFlow("")
    val radioSearchQuery: StateFlow<String> = _radioSearchQuery.asStateFlow()

    private val _selectedRadioRegion = MutableStateFlow<String?>(null)
    val selectedRadioRegion: StateFlow<String?> = _selectedRadioRegion.asStateFlow()

    private val _selectedRadioCategory = MutableStateFlow<String?>(null)
    val selectedRadioCategory: StateFlow<String?> = _selectedRadioCategory.asStateFlow()

    private val _isRecordingNow = MutableStateFlow<String?>(null)
    val isRecordingNow: StateFlow<String?> = _isRecordingNow.asStateFlow()

    fun initLiveAndRadios() {
        syncCuratedRadios()
    }

    private fun syncCuratedRadios() {
        scope.launch(Dispatchers.IO) {
            val allDbRadios = repository.getAllRadios().first()
            GlobalRadios.forEach { radio ->
                val existing = allDbRadios.find { it.id == radio.id }
                repository.insertRadio(
                    RadioStationEntity(
                        id = radio.id,
                        name = radio.name,
                        imageUrl = radio.imageUrl,
                        region = radio.region,
                        category = radio.category,
                        streamUrl = radio.streamUrl,
                        isSubscribed = existing?.isSubscribed ?: false,
                        isCurated = true,
                        websiteUrl = radio.websiteUrl,
                        description = radio.description
                    )
                )
            }
        }
    }

    fun playRadio(name: String, streamUrl: String) {
        val radioEpisode = PodcastEpisode(
            id = "radio_${name.hashCode()}",
            title = name,
            description = "Emissão em direto",
            creatorName = "Rádio ao Vivo",
            creatorAvatar = "",
            topic = "Rádio",
            audioUrl = streamUrl,
            cutStartMs = 0,
            cutEndMs = 0,
            fullDuration = "LIVE",
            fullDurationMs = 0,
            cutDuration = "LIVE",
            youtubeUrl = "",
            likesCount = 0,
            sharesCount = 0,
            tipsCount = 0,
            summaryText = "Sintonizado em direto via LydraCast."
        )
        scope.launch { PlaybackManager.playEpisode(application, radioEpisode) }
    }

    fun setLiveScreenVisible(visible: Boolean) { _isLiveScreenVisible.value = visible }
    fun clearLiveRoomError() { _liveRoomError.value = null }
    fun updateRadioSearchQuery(query: String) { _radioSearchQuery.value = query }
    fun setRadioRegionFilter(region: String?) { _selectedRadioRegion.value = region }
    fun setRadioCategoryFilter(category: String?) { _selectedRadioCategory.value = category }

    fun addCustomRadio(name: String, streamUrl: String) {
        scope.launch(Dispatchers.IO) {
            repository.insertRadio(
                RadioStationEntity(
                    id = "custom_${UUID.randomUUID()}",
                    name = name,
                    streamUrl = streamUrl,
                    isSubscribed = true,
                    isCurated = false,
                    imageUrl = "https://picsum.photos/id/100/400/400",
                    region = "Personalizado",
                    category = "Geral"
                )
            )
        }
    }

    fun toggleRadioSubscription(radioId: String, subscribed: Boolean) {
        scope.launch(Dispatchers.IO) { repository.updateRadioSubscription(radioId, subscribed) }
    }

    fun removeRadio(radio: RadioStationEntity) {
        scope.launch(Dispatchers.IO) {
            if (radio.isCurated) repository.updateRadioSubscription(radio.id, false) else repository.deleteRadio(radio)
        }
    }

    fun startInstantRecording(radioName: String, streamUrl: String) {
        _isRecordingNow.value = streamUrl
        RadioRecordingService.start(application, radioName, streamUrl, "recording_${System.currentTimeMillis()}.mp3")
    }

    fun stopInstantRecording() {
        _isRecordingNow.value = null
        RadioRecordingService.stop(application)
    }

    fun scheduleRecording(radioName: String, streamUrl: String, programTitle: String, startTimeMs: Long, durationMs: Long) {
        scope.launch(Dispatchers.IO) {
            val recording = ScheduledRecordingEntity(radioName = radioName, streamUrl = streamUrl, programTitle = programTitle, startTimeMs = startTimeMs, durationMs = durationMs)
            repository.insertScheduledRecording(recording)
            val delayMs = startTimeMs - System.currentTimeMillis()
            if (delayMs > 0) {
                val data = workDataOf(
                    RadioRecordingService.EXTRA_RADIO_NAME to radioName,
                    RadioRecordingService.EXTRA_STREAM_URL to streamUrl,
                    "extra_duration_ms" to durationMs
                )
                val request = OneTimeWorkRequestBuilder<RecordingWorker>()
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .setInputData(data)
                    .addTag("recording_${recording.id}")
                    .build()
                runCatching {
                    WorkManager.getInstance(application).enqueueUniqueWork("recording_${recording.id}", ExistingWorkPolicy.REPLACE, request)
                }
            }
        }
    }

    fun cancelRecording(recording: ScheduledRecordingEntity) {
        scope.launch(Dispatchers.IO) { repository.deleteScheduledRecording(recording) }
    }

    fun createLiveRoom(
        title: String,
        category: String = "Geral",
        contentType: String = "voice",
        onResult: (Result<String>) -> Unit = {}
    ) {
        scope.launch {
            val activeUrl = PlaybackManager.mainActiveEpisode.value?.audioUrl
            val res = liveRoomsRepo.createRoom(
                title = title,
                category = category,
                contentType = contentType,
                currentContentUrl = activeUrl
            )
            res.onSuccess { newId ->
                _liveRoomError.value = null
                _selectedRoomId.value = newId
            }.onFailure { err ->
                _liveRoomError.value = err.message ?: "Não foi possível criar a sala."
            }
            onResult(res)
        }
    }

    fun enterLiveRoom(roomId: String) {
        if (roomId.isBlank()) return
        _selectedRoomId.value = roomId
        _liveRoomError.value = null
        scope.launch {
            liveRoomsRepo.joinRoom(roomId).onFailure { err ->
                _liveRoomError.value = err.message ?: "Não foi possível entrar na sala."
            }
        }
    }

    fun leaveLiveRoom() {
        val roomId = _selectedRoomId.value ?: return
        _selectedRoomId.value = null
        scope.launch { liveRoomsRepo.leaveRoom(roomId) }
    }

    fun endActiveLiveRoom(onDone: (Boolean) -> Unit = {}) {
        val roomId = _selectedRoomId.value ?: return
        scope.launch {
            val res = liveRoomsRepo.endRoom(roomId)
            res.onSuccess { _selectedRoomId.value = null }
                .onFailure { _liveRoomError.value = it.message }
            onDone(res.isSuccess)
        }
    }

    fun toggleLiveStream() {
        val current = liveRoom.value
        if (current.id.isNotBlank() && current.isStreaming) {
            if (current.hostId == liveRoomsRepo.currentUserId()) {
                endActiveLiveRoom()
            } else {
                leaveLiveRoom()
            }
        } else {
            createLiveRoom(
                title = PlaybackManager.mainActiveEpisode.value?.title ?: "Sala ao Vivo",
                category = PlaybackManager.mainActiveEpisode.value?.topic ?: "Geral",
                contentType = if (PlaybackManager.mainActiveEpisode.value != null) "podcast" else "voice"
            )
        }
    }

    fun sendLiveChatMessage(text: String) {
        val roomId = _selectedRoomId.value ?: return
        if (text.isBlank()) return
        scope.launch {
            liveRoomsRepo.sendMessage(roomId, text).onFailure { err ->
                _liveRoomError.value = err.message ?: "Erro ao enviar mensagem."
            }
        }
    }

    fun requestToSpeak() {
        val room = liveRoom.value
        val roomId = room.id.takeIf { it.isNotBlank() } ?: return
        val uid = liveRoomsRepo.currentUserId() ?: return
        val me = (room.speakers + room.listeners).firstOrNull { it.id == uid }
        scope.launch {
            if (me != null && (me.role == "HOST" || me.role == "SPEAKER")) {
                liveRoomsRepo.toggleMicMute(roomId, muted = !me.isMuted)
            } else {
                liveRoomsRepo.toggleHandRaise(roomId, handRaised = !room.userHandRaised)
            }
        }
    }

    fun promoteOrDemoteParticipant(targetUserId: String, makeSpeaker: Boolean) {
        val roomId = _selectedRoomId.value ?: return
        scope.launch {
            liveRoomsRepo.promoteParticipant(roomId, targetUserId, makeSpeaker).onFailure { err ->
                _liveRoomError.value = err.message
            }
        }
    }
}
