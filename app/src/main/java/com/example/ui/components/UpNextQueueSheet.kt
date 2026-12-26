package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.core.player.InterruptedEpisodeState
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpNextQueueModalSheet(
    currentEpisode: PodcastEpisode?,
    waitingList: List<PodcastEpisode>,
    previousEpisodes: List<PodcastEpisode>,
    interruptedEpisode: InterruptedEpisodeState?,
    onPlayFromQueue: (PodcastEpisode) -> Unit,
    onMoveItem: (fromIndex: Int, toIndex: Int) -> Unit,
    onRemoveFromQueue: (PodcastEpisode) -> Unit,
    onShuffleQueue: () -> Unit,
    onClearQueue: () -> Unit,
    onPlayPrevious: (PodcastEpisode) -> Unit,
    onReturnToInterrupted: () -> Unit,
    onPlayNext: (PodcastEpisode) -> Unit,
    onAddToQueue: (PodcastEpisode) -> Unit,
    onDismiss: () -> Unit,
    initialTab: Int = 0,
    onMovePreviousItem: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
    onRemovePrevious: (PodcastEpisode) -> Unit = {},
    onOpenSmartQueueBuilder: (() -> Unit)? = null
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CleanSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = CleanOutline.copy(alpha = 0.3f)) }
    ) {
        UpNextQueueContent(
            currentEpisode = currentEpisode,
            waitingList = waitingList,
            previousEpisodes = previousEpisodes,
            interruptedEpisode = interruptedEpisode,
            onPlayFromQueue = {
                onPlayFromQueue(it)
                onDismiss()
            },
            onMoveItem = onMoveItem,
            onRemoveFromQueue = onRemoveFromQueue,
            onShuffleQueue = onShuffleQueue,
            onClearQueue = onClearQueue,
            onPlayPrevious = {
                onPlayPrevious(it)
                onDismiss()
            },
            onReturnToInterrupted = {
                onReturnToInterrupted()
                onDismiss()
            },
            onPlayNext = onPlayNext,
            onAddToQueue = onAddToQueue,
            onClose = onDismiss,
            initialTab = initialTab,
            onMovePreviousItem = onMovePreviousItem,
            onRemovePrevious = onRemovePrevious,
            onOpenSmartQueueBuilder = onOpenSmartQueueBuilder,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .navigationBarsPadding()
        )
    }
}

@Composable
fun UpNextQueueContent(
    currentEpisode: PodcastEpisode?,
    waitingList: List<PodcastEpisode>,
    previousEpisodes: List<PodcastEpisode>,
    interruptedEpisode: InterruptedEpisodeState?,
    onPlayFromQueue: (PodcastEpisode) -> Unit,
    onMoveItem: (fromIndex: Int, toIndex: Int) -> Unit,
    onRemoveFromQueue: (PodcastEpisode) -> Unit,
    onShuffleQueue: () -> Unit,
    onClearQueue: () -> Unit,
    onPlayPrevious: (PodcastEpisode) -> Unit,
    onReturnToInterrupted: () -> Unit,
    onPlayNext: (PodcastEpisode) -> Unit,
    onAddToQueue: (PodcastEpisode) -> Unit,
    onClose: (() -> Unit)? = null,
    initialTab: Int = 0,
    modifier: Modifier = Modifier,
    onMovePreviousItem: (fromIndex: Int, toIndex: Int) -> Unit = { _, _ -> },
    onRemovePrevious: (PodcastEpisode) -> Unit = {},
    onOpenSmartQueueBuilder: (() -> Unit)? = null
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var showClearConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("up_next_queue_sheet")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = null,
                    tint = CleanPrimary,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "Lista de Reprodução",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black,
                    color = CleanTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onOpenSmartQueueBuilder != null && selectedTab == 0) {
                    IconButton(
                        onClick = onOpenSmartQueueBuilder,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("queue_smart_builder_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Criar Fila IA",
                            tint = IndustrialAI
                        )
                    }
                }
                if (waitingList.size > 1 && selectedTab == 0) {
                    IconButton(
                        onClick = onShuffleQueue,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("queue_shuffle_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shuffle,
                            contentDescription = "Embaralhar lista",
                            tint = CleanPrimary
                        )
                    }
                }
                if (waitingList.isNotEmpty() && selectedTab == 0) {
                    IconButton(
                        onClick = { showClearConfirm = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("queue_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Limpar lista de reprodução",
                            tint = CleanLiveRed
                        )
                    }
                }
                if (onClose != null) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("queue_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fechar fila",
                            tint = CleanTextSecondary
                        )
                    }
                }
            }
        }

        if (interruptedEpisode != null) {
            Spacer(modifier = Modifier.height(6.dp))
            ReturnToCurrentEpisodeBanner(
                interrupted = interruptedEpisode,
                onReturn = onReturnToInterrupted
            )
        }

        if (currentEpisode != null) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CleanBackground,
                border = BorderStroke(1.dp, CleanPrimary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AsyncImage(
                        model = currentEpisode.creatorAvatar,
                        contentDescription = null,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "A REPRODUZIR AGORA",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = CleanPrimary,
                            letterSpacing = 0.6.sp
                        )
                        Text(
                            text = currentEpisode.title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = CleanTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentEpisode.creatorName.ifBlank { "Podcast" },
                            fontSize = 11.sp,
                            color = CleanTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = CleanBackground,
            contentColor = CleanPrimary,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("queue_tab_up_next"),
                text = {
                    Text(
                        text = "A Seguir (${waitingList.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("queue_tab_previous"),
                text = {
                    Text(
                        text = "Anterior (${previousEpisodes.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (selectedTab == 0) {
            UpNextListPane(
                waitingList = waitingList,
                onPlayFromQueue = onPlayFromQueue,
                onMoveItem = onMoveItem,
                onRemoveFromQueue = onRemoveFromQueue,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        } else {
            PreviousEpisodesPane(
                previousEpisodes = previousEpisodes,
                onPlayPrevious = onPlayPrevious,
                onPlayNext = onPlayNext,
                onAddToQueue = onAddToQueue,
                onMovePreviousItem = onMovePreviousItem,
                onRemovePrevious = onRemovePrevious,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = {
                Text(
                    text = "Limpar lista de reprodução?",
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary
                )
            },
            text = {
                Text(
                    text = "Os ${waitingList.size} episódios planeados em \"A Seguir\" serão removidos da fila. O episódio atual continuará a reproduzir normalmente.",
                    color = CleanTextSecondary,
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirm = false
                        onClearQueue()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CleanLiveRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.testTag("queue_clear_confirm_button")
                ) {
                    Text("Limpar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirm = false },
                    modifier = Modifier.testTag("queue_clear_cancel_button")
                ) {
                    Text("Cancelar", color = CleanTextSecondary)
                }
            },
            containerColor = CleanSurface,
            shape = RoundedCornerShape(18.dp)
        )
    }
}
