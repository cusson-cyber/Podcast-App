package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.FrontHand
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.RadioStation
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.viewmodel.CastViewModel
import com.google.firebase.auth.FirebaseAuth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveRoomScreen(
    roomId: String,
    viewModel: CastViewModel,
    onBack: () -> Unit,
    onMinimize: () -> Unit
) {
    val liveRoom by viewModel.liveRoom.collectAsStateWithLifecycle()
    val roomError by viewModel.liveRoomError.collectAsStateWithLifecycle()
    val activeEpisode by viewModel.activeEpisode.collectAsStateWithLifecycle()
    val playbackProgress by viewModel.playbackProgress.collectAsStateWithLifecycle()
    val allRadios by viewModel.allRadios.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val currentUid = remember { runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull().orEmpty() }
    val isHost = currentUid.isNotBlank() && liveRoom.hostId == currentUid
    var showChatSheet by remember { mutableStateOf(false) }

    LaunchedEffect(roomId) {
        viewModel.enterLiveRoom(roomId)
    }

    val currentRadio = remember(liveRoom.currentContentUrl, allRadios) {
        allRadios.find { it.streamUrl == liveRoom.currentContentUrl }?.let { entity ->
            RadioStation(
                id = entity.id,
                name = entity.name,
                region = entity.region,
                streamUrl = entity.streamUrl,
                imageUrl = entity.imageUrl,
                category = entity.category,
                isCustom = !entity.isCurated,
                description = entity.description,
                websiteUrl = entity.websiteUrl
            )
        }
    }

    DisposableEffect(Unit) {
        viewModel.setLiveScreenVisible(true)
        onDispose { viewModel.setLiveScreenVisible(false) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .height(64.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onMinimize,
                modifier = Modifier
                    .size(48.dp)
                    .background(CleanSurface, CircleShape)
            ) {
                Icon(Icons.Default.KeyboardArrowDown, "Minimizar", tint = CleanTextPrimary)
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(6.dp).background(if (liveRoom.isStreaming) CleanLiveRed else CleanTextSecondary, CircleShape))
                    Text(
                        text = if (liveRoom.isStreaming) "NO AR" else "SALA",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        color = if (liveRoom.isStreaming) CleanLiveRed else CleanTextSecondary,
                        letterSpacing = 1.sp
                    )
                }
                Text(
                    text = liveRoom.title.ifBlank { "Sala de Audição Partilhada" },
                    style = MaterialTheme.typography.bodySmall,
                    color = CleanTextPrimary,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(
                    onClick = { showChatSheet = true },
                    modifier = Modifier
                        .size(48.dp)
                        .background(CleanSurface, CircleShape)
                        .testTag("live_room_chat_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (liveRoom.chatMessages.isNotEmpty()) {
                                Badge(containerColor = CleanPrimary) {
                                    Text("${liveRoom.chatMessages.size.coerceAtMost(99)}")
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Default.ChatBubbleOutline, "Abrir Chat", tint = CleanTextPrimary, modifier = Modifier.size(20.dp))
                    }
                }
                IconButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Entra na sala no LydraCast: ${liveRoom.title}")
                        }
                        val chooser = Intent.createChooser(intent, "Partilhar").apply {
                            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(chooser) }
                            .onFailure { Toast.makeText(context, "Não foi possível partilhar", Toast.LENGTH_SHORT).show() }
                    },
                    modifier = Modifier.size(48.dp).background(CleanSurface, CircleShape)
                ) {
                    Icon(Icons.Default.Share, "Convidar", tint = CleanTextPrimary, modifier = Modifier.size(20.dp))
                }
            }
        }

        val uniqueSpeakers = remember(liveRoom.speakers) { liveRoom.speakers.distinctBy { it.id } }
        val uniqueListeners = remember(liveRoom.listeners) { liveRoom.listeners.distinctBy { it.id } }

        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 74.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            if (!roomError.isNullOrBlank()) {
                item(span = { GridItemSpan(3) }) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CleanLiveRed.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, CleanLiveRed.copy(alpha = 0.3f))
                    ) {
                        Text(
                            text = roomError.orEmpty(),
                            color = CleanLiveRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            item(span = { GridItemSpan(3) }) {
                DetailedCoListeningModule(
                    viewerCount = liveRoom.viewerCount,
                    currentRadio = currentRadio,
                    activeEpisode = activeEpisode,
                    progress = playbackProgress
                )
            }

            item(span = { GridItemSpan(3) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "O PALCO (${uniqueSpeakers.size})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        color = CleanPrimary,
                        letterSpacing = 1.5.sp
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.height(1.dp).weight(1f).background(CleanPrimary.copy(0.2f)))
                }
            }

            items(uniqueSpeakers, key = { "sp_${it.id}" }) { speaker ->
                SpeakerAvatar(speaker)
            }

            item(span = { GridItemSpan(3) }) {
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "OUVINTES NA SALA (${uniqueListeners.size})",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        color = CleanTextSecondary,
                        letterSpacing = 1.5.sp
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.height(1.dp).weight(1f).background(CleanOutline.copy(0.2f)))
                }
            }

            items(uniqueListeners, key = { "ls_${it.id}" }) { listener ->
                ListenerAvatar(listener)
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
                .fillMaxWidth()
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().height(76.dp),
                shape = RoundedCornerShape(38.dp),
                color = CleanSurface,
                tonalElevation = 6.dp,
                border = BorderStroke(1.dp, CleanOutline.copy(0.2f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Button(
                        onClick = {
                            if (isHost) {
                                viewModel.endActiveLiveRoom { onBack() }
                            } else {
                                viewModel.leaveLiveRoom()
                                onBack()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CleanLiveRed.copy(alpha = 0.12f),
                            contentColor = CleanLiveRed
                        ),
                        shape = RoundedCornerShape(99.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        if (isHost) {
                            Icon(Icons.Default.StopCircle, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = if (isHost) "Encerrar Sala" else "Sair da Sala",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        val onStage = liveRoom.speakers.any { it.id == currentUid }
                        FloatingActionButton(
                            onClick = { viewModel.requestToSpeak() },
                            containerColor = if (liveRoom.isUserSpeaking || liveRoom.userHandRaised) CleanPrimary else CleanOutline.copy(0.18f),
                            contentColor = if (liveRoom.isUserSpeaking || liveRoom.userHandRaised) MaterialTheme.colorScheme.onPrimary else CleanTextPrimary,
                            shape = CircleShape,
                            elevation = FloatingActionButtonDefaults.elevation(0.dp),
                            modifier = Modifier.size(50.dp)
                        ) {
                            val icon = when {
                                onStage && liveRoom.isUserSpeaking -> Icons.Default.Mic
                                onStage -> Icons.Default.MicOff
                                else -> Icons.Default.FrontHand
                            }
                            Icon(icon, contentDescription = if (onStage) "Microfone" else "Pedir a palavra")
                        }

                        IconButton(
                            onClick = onMinimize,
                            modifier = Modifier.size(48.dp).background(CleanOutline.copy(0.14f), CircleShape)
                        ) {
                            Icon(Icons.Default.OpenInFull, "Minimizar", tint = CleanTextPrimary)
                        }
                    }
                }
            }
        }
    }

    if (showChatSheet) {
        LiveRoomChatSheet(
            messages = liveRoom.chatMessages,
            raisedHandListeners = liveRoom.listeners.filter { it.handRaised },
            isHost = isHost,
            onSendMessage = { viewModel.sendLiveChatMessage(it) },
            onPromoteListener = { uid -> viewModel.promoteParticipant(uid, makeSpeaker = true) },
            onDismiss = { showChatSheet = false }
        )
    }
}
