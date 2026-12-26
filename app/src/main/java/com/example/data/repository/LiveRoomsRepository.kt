package com.example.data.repository

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.database.LiveMessage
import com.example.data.database.LiveRoom
import com.example.data.database.Participant
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class LiveRoomDocDto(
    @DocumentId val id: String = "",
    val hostId: String = "",
    val hostName: String = "",
    val title: String = "",
    val category: String = "Geral",
    val status: String = "LIVE",
    val contentType: String = "voice",
    val currentContentUrl: String? = null,
    val viewerCount: Int = 0,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LiveParticipantDocDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val avatarUrl: String? = null,
    val role: String = "LISTENER",
    val handRaised: Boolean = false,
    val muted: Boolean = true,
    val joinedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LiveMessageDocDto(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val message: String = "",
    val systemMsg: Boolean = false,
    val createdAt: Timestamp? = null
)

class LiveRoomsRepository(private val context: Context) {

    private val firestore: FirebaseFirestore? by lazy {
        runCatching {
            FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
        }.getOrNull()
    }

    private val auth: FirebaseAuth? by lazy { runCatching { FirebaseAuth.getInstance() }.getOrNull() }

    fun currentUserId(): String? = auth?.currentUser?.uid?.takeIf { it.isNotBlank() }

    private fun requireUser(): Pair<String, String> {
        val firebaseAuth = auth ?: throw IllegalStateException("Serviço Firebase indisponível.")
        val user = firebaseAuth.currentUser ?: throw IllegalStateException("Inicia sessão com Google para usar Salas ao Vivo.")
        val uid = user.uid.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Sessão inválida.")
        val display = user.displayName?.trim().takeIf { !it.isNullOrBlank() }
            ?: user.email?.substringBefore("@")?.takeIf { it.isNotBlank() }
            ?: "Ouvinte"
        return uid to display.take(80)
    }

    fun observeActiveRooms(): Flow<List<LiveRoom>> = callbackFlow {
        val firebaseAuth = auth
        val db = firestore
        if (firebaseAuth == null || db == null) {
            trySend(emptyList())
            awaitClose {}
            return@callbackFlow
        }
        var registration: com.google.firebase.firestore.ListenerRegistration? = null
        val authListener = FirebaseAuth.AuthStateListener { currentAuth ->
            registration?.remove()
            registration = null
            if (currentAuth.currentUser == null) {
                trySend(emptyList())
            } else {
                registration = db.collection("live_rooms")
                    .whereEqualTo("status", "LIVE")
                    .addSnapshotListener { snap, err ->
                        if (err != null) {
                            handleFirestoreError(err, OperationType.LIST, "live_rooms")
                            return@addSnapshotListener
                        }
                        val rooms = snap?.documents.orEmpty()
                            .mapNotNull { doc ->
                                val dto = runCatching {
                                    doc.toObject(LiveRoomDocDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                }.getOrNull() ?: return@mapNotNull null
                                LiveRoom(
                                    id = doc.id,
                                    hostId = dto.hostId,
                                    hostName = dto.hostName,
                                    title = dto.title,
                                    category = dto.category,
                                    viewerCount = dto.viewerCount.coerceAtLeast(1),
                                    isStreaming = dto.status == "LIVE",
                                    currentContentUrl = dto.currentContentUrl,
                                    contentType = dto.contentType
                                )
                            }
                        trySend(rooms)
                    }
            }
        }
        firebaseAuth.addAuthStateListener(authListener)
        awaitClose {
            firebaseAuth.removeAuthStateListener(authListener)
            registration?.remove()
        }
    }

    fun observeRoomSession(roomId: String): Flow<LiveRoom?> {
        val safeId = sanitizeFirestoreId(roomId)
        val db = firestore
        val roomDocFlow = callbackFlow<LiveRoomDocDto?> {
            if (auth?.currentUser == null || db == null || safeId.isBlank()) {
                trySend(null)
                awaitClose {}
                return@callbackFlow
            }
            val reg = db.collection("live_rooms").document(safeId)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        handleFirestoreError(err, OperationType.GET, "live_rooms/$safeId")
                        return@addSnapshotListener
                    }
                    val dto = snap?.takeIf { it.exists() }?.let {
                        runCatching {
                            it.toObject(LiveRoomDocDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }.getOrNull()
                    }
                    trySend(dto)
                }
            awaitClose { reg.remove() }
        }

        val participantsFlow = callbackFlow<List<Participant>> {
            if (auth?.currentUser == null || db == null || safeId.isBlank()) {
                trySend(emptyList())
                awaitClose {}
                return@callbackFlow
            }
            val reg = db.collection("live_rooms").document(safeId)
                .collection("participants")
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        handleFirestoreError(err, OperationType.LIST, "live_rooms/$safeId/participants")
                        return@addSnapshotListener
                    }
                    val list = snap?.documents.orEmpty().mapNotNull { doc ->
                        val dto = runCatching {
                            doc.toObject(LiveParticipantDocDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }.getOrNull() ?: return@mapNotNull null
                        Participant(
                            id = dto.userId.ifBlank { doc.id },
                            name = dto.displayName.ifBlank { "Ouvinte" },
                            avatarUrl = dto.avatarUrl.orEmpty(),
                            isSpeaking = !dto.muted && (dto.role == "HOST" || dto.role == "SPEAKER"),
                            isHost = dto.role == "HOST",
                            isMuted = dto.muted,
                            handRaised = dto.handRaised,
                            role = dto.role
                        )
                    }
                    trySend(list)
                }
            awaitClose { reg.remove() }
        }

        val messagesFlow = callbackFlow<List<LiveMessage>> {
            if (auth?.currentUser == null || db == null || safeId.isBlank()) {
                trySend(emptyList())
                awaitClose {}
                return@callbackFlow
            }
            val reg = db.collection("live_rooms").document(safeId)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limitToLast(60)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        handleFirestoreError(err, OperationType.LIST, "live_rooms/$safeId/messages")
                        return@addSnapshotListener
                    }
                    val msgs = snap?.documents.orEmpty().mapNotNull { doc ->
                        val dto = runCatching {
                            doc.toObject(LiveMessageDocDto::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }.getOrNull() ?: return@mapNotNull null
                        LiveMessage(
                            id = doc.id,
                            senderId = dto.senderId,
                            sender = dto.senderName,
                            message = dto.message,
                            isSystem = dto.systemMsg,
                            timestamp = dto.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    }
                    trySend(msgs)
                }
            awaitClose { reg.remove() }
        }

        return combine(roomDocFlow, participantsFlow, messagesFlow) { roomDto, participants, msgs ->
            if (roomDto == null) return@combine null
            val uid = currentUserId().orEmpty()
            val speakers = participants.filter { it.role == "HOST" || it.role == "SPEAKER" }
            val listeners = participants.filter { it.role == "LISTENER" }
            val me = participants.firstOrNull { it.id == uid }
            LiveRoom(
                id = roomDto.id.ifBlank { safeId },
                hostId = roomDto.hostId,
                hostName = roomDto.hostName,
                title = roomDto.title,
                category = roomDto.category,
                viewerCount = maxOf(participants.size, if (roomDto.status == "LIVE") 1 else 0),
                isStreaming = roomDto.status == "LIVE",
                isUserSpeaking = me != null && !me.isMuted && (me.role == "HOST" || me.role == "SPEAKER"),
                userHandRaised = me?.handRaised == true,
                chatMessages = msgs,
                speakers = speakers,
                listeners = listeners,
                currentContentUrl = roomDto.currentContentUrl,
                contentType = roomDto.contentType
            )
        }
    }

    suspend fun createRoom(
        title: String,
        category: String,
        contentType: String,
        currentContentUrl: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val (uid, displayName) = requireUser()
            val roomId = "room_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val cleanTitle = title.trim().ifBlank { "Sala ao Vivo" }.take(140)
            val cleanCategory = category.trim().ifBlank { "Geral" }.take(60)
            val cleanType = if (contentType in listOf("radio", "podcast", "voice")) contentType else "voice"
            val payload = mapOf(
                "hostId" to uid,
                "hostName" to displayName,
                "title" to cleanTitle,
                "category" to cleanCategory,
                "status" to "LIVE",
                "contentType" to cleanType,
                "currentContentUrl" to currentContentUrl?.trim()?.takeIf { it.isNotBlank() }?.take(600),
                "viewerCount" to 1,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val db = firestore ?: return@withContext Result.failure(IllegalStateException("Serviço Firebase indisponível."))
            db.collection("live_rooms").document(roomId).set(payload).await()
            joinRoomAsRole(roomId, role = "HOST", muted = false).getOrThrow()
            Result.success(roomId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.CREATE, "live_rooms")
            Result.failure(Exception(e.localizedMessage ?: msg))
        }
    }

    suspend fun joinRoom(roomId: String): Result<Unit> = joinRoomAsRole(roomId, role = null, muted = true)

    private suspend fun joinRoomAsRole(roomId: String, role: String?, muted: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val safeId = sanitizeFirestoreId(roomId)
        if (safeId.isBlank()) return@withContext Result.failure(IllegalArgumentException("ID de sala inválido"))
        try {
            val db = firestore ?: return@withContext Result.failure(IllegalStateException("Serviço Firebase indisponível."))
            val (uid, displayName) = requireUser()
            val userPhoto = auth?.currentUser?.photoUrl?.toString()?.take(500)
            val roomSnap = db.collection("live_rooms").document(safeId).get().await()
            if (!roomSnap.exists()) return@withContext Result.failure(IllegalStateException("Esta sala já não existe."))
            val hostId = roomSnap.getString("hostId").orEmpty()
            val effectiveRole = role ?: if (hostId == uid) "HOST" else "LISTENER"
            val pRef = db.collection("live_rooms").document(safeId).collection("participants").document(uid)
            val existing = runCatching { pRef.get().await() }.getOrNull()
            if (existing != null && existing.exists()) {
                pRef.update(
                    mapOf("displayName" to displayName, "avatarUrl" to userPhoto).filterValues { it != null }
                ).await()
            } else {
                val pPayload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "avatarUrl" to userPhoto,
                    "role" to effectiveRole,
                    "handRaised" to false,
                    "muted" to (if (effectiveRole == "HOST") false else muted),
                    "joinedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                pRef.set(pPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = handleFirestoreError(e, OperationType.WRITE, "live_rooms/$safeId/participants")
            Result.failure(Exception(e.localizedMessage ?: msg))
        }
    }

    suspend fun leaveRoom(roomId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val safeId = sanitizeFirestoreId(roomId)
        val uid = currentUserId() ?: return@withContext Result.success(Unit)
        if (safeId.isBlank()) return@withContext Result.success(Unit)
        val db = firestore ?: return@withContext Result.success(Unit)
        try {
            db.collection("live_rooms").document(safeId)
                .collection("participants").document(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "live_rooms/$safeId/participants/$uid")
            Result.failure(e)
        }
    }

    suspend fun toggleHandRaise(roomId: String, handRaised: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val safeId = sanitizeFirestoreId(roomId)
        try {
            val db = firestore ?: return@withContext Result.failure(IllegalStateException("Serviço Firebase indisponível."))
            val (uid, _) = requireUser()
            db.collection("live_rooms").document(safeId)
                .collection("participants").document(uid)
                .update("handRaised", handRaised).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "live_rooms/$safeId/participants")
            Result.failure(e)
        }
    }

    suspend fun toggleMicMute(roomId: String, muted: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val safeId = sanitizeFirestoreId(roomId)
        try {
            val db = firestore ?: return@withContext Result.failure(IllegalStateException("Serviço Firebase indisponível."))
            val (uid, _) = requireUser()
            db.collection("live_rooms").document(safeId)
                .collection("participants").document(uid)
                .update("muted", muted).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "live_rooms/$safeId/participants")
            Result.failure(e)
        }
    }

    suspend fun promoteParticipant(roomId: String, targetUserId: String, makeSpeaker: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        val safeId = sanitizeFirestoreId(roomId)
        val safeTarget = sanitizeFirestoreId(targetUserId)
        try {
            val db = firestore ?: return@withContext Result.failure(IllegalStateException("Serviço Firebase indisponível."))
            requireUser()
            db.collection("live_rooms").document(safeId)
                .collection("participants").document(safeTarget)
                .update(
                    mapOf(
                        "role" to if (makeSpeaker) "SPEAKER" else "LISTENER",
                        "muted" to !makeSpeaker,
                        "handRaised" to false
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "live_rooms/$safeId/participants/$safeTarget")
            Result.failure(e)
        }
    }

    suspend fun endRoom(roomId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val safeId = sanitizeFirestoreId(roomId)
        try {
            val db = firestore ?: return@withContext Result.failure(IllegalStateException("Serviço Firebase indisponível."))
            requireUser()
            db.collection("live_rooms").document(safeId)
                .update(mapOf("status" to "ENDED", "updatedAt" to FieldValue.serverTimestamp())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "live_rooms/$safeId")
            Result.failure(e)
        }
    }

    suspend fun sendMessage(roomId: String, text: String): Result<Unit> = withContext(Dispatchers.IO) {
        val safeId = sanitizeFirestoreId(roomId)
        val cleanText = text.trim()
        if (cleanText.isBlank()) return@withContext Result.failure(IllegalArgumentException("Mensagem vazia"))
        try {
            val db = firestore ?: return@withContext Result.failure(IllegalStateException("Serviço Firebase indisponível."))
            val (uid, displayName) = requireUser()
            val msgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val payload = mapOf(
                "senderId" to uid,
                "senderName" to displayName,
                "message" to cleanText.take(400),
                "systemMsg" to false,
                "createdAt" to FieldValue.serverTimestamp()
            )
            db.collection("live_rooms").document(safeId)
                .collection("messages").document(msgId)
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "live_rooms/$safeId/messages")
            Result.failure(e)
        }
    }

    private fun sanitizeFirestoreId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(120)
}
