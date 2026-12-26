package com.example.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.config.AppConfig
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel
import java.net.URLEncoder

@Composable
internal fun PlayerQueueDialog(
    waitingList: List<PodcastEpisode>,
    viewModel: CastViewModel,
    onDismiss: () -> Unit
) {
    val activeEpisode by viewModel.activeEpisode.collectAsStateWithLifecycle()
    val previousEpisodes by viewModel.previousEpisodes.collectAsStateWithLifecycle()
    val interruptedEpisode by viewModel.interruptedEpisode.collectAsStateWithLifecycle()
    var showSmartQueueBuilder by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    com.example.ui.components.UpNextQueueModalSheet(
        currentEpisode = activeEpisode,
        waitingList = waitingList,
        previousEpisodes = previousEpisodes,
        interruptedEpisode = interruptedEpisode,
        onPlayFromQueue = { ep -> viewModel.playFromQueue(ep) },
        onMoveItem = { from, to -> viewModel.moveWaitingListItem(from, to) },
        onRemoveFromQueue = { ep -> viewModel.removeFromWaitingList(ep) },
        onShuffleQueue = { viewModel.shuffleWaitingList() },
        onClearQueue = { viewModel.clearWaitingList() },
        onPlayPrevious = { ep -> viewModel.playPreviousEpisode(ep) },
        onReturnToInterrupted = { viewModel.returnToInterruptedEpisode() },
        onPlayNext = { ep -> viewModel.playNextInQueue(ep) },
        onAddToQueue = { ep -> viewModel.addToWaitingList(ep) },
        onDismiss = onDismiss,
        onMovePreviousItem = { from, to -> viewModel.movePreviousEpisodeItem(from, to) },
        onRemovePrevious = { ep -> viewModel.removeFromPreviousEpisodes(ep) },
        onOpenSmartQueueBuilder = { showSmartQueueBuilder = true }
    )

    com.example.ui.components.SmartQueueBuilderHost(
        viewModel = viewModel,
        visible = showSmartQueueBuilder,
        onDismiss = { showSmartQueueBuilder = false }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerAboutEpisodeSheet(
    episode: PodcastEpisode,
    sheetState: SheetState,
    context: Context,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CleanSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = CleanOutline.copy(alpha = 0.3f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Card(
                    modifier = Modifier.size(64.dp),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    AsyncImage(
                        model = episode.creatorAvatar,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = episode.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = CleanTextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = episode.creatorName,
                        style = MaterialTheme.typography.bodySmall,
                        color = CleanTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(color = CleanOutline.copy(alpha = 0.1f))

            val stopwords = setOf(
                "que", "para", "com", "uma", "este", "essa", "mais", "como", "dos", "das", "são", "não",
                "por", "sobre", "seu", "the", "and", "for", "with", "this", "that", "from", "have", "has"
            )
            val keywords = episode.description
                .lowercase()
                .replace(Regex("[^a-záàâãéèêíóôõúçñ\\s]"), " ")
                .split("\\s+".toRegex())
                .filter { it.length > 4 && it !in stopwords }
                .groupingBy { it }
                .eachCount()
                .entries.sortedByDescending { it.value }
                .take(4)
                .map { it.key.replaceFirstChar { c -> c.uppercase() } }

            if (keywords.isNotEmpty()) {
                Row(modifier = Modifier.padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    keywords.forEach { keyword ->
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = CleanPrimary.copy(0.1f),
                            border = BorderStroke(0.5.dp, CleanPrimary.copy(0.25f))
                        ) {
                            Text(
                                text = keyword,
                                fontSize = 9.sp,
                                color = CleanPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Text(
                text = "Sobre este episódio",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = CleanTextPrimary
            )
            Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = episode.description.ifBlank { "Sem descrição disponível para este episódio." },
                    style = MaterialTheme.typography.bodyMedium,
                    color = CleanTextSecondary,
                    lineHeight = 20.sp
                )

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = {
                        try {
                            val cleanTitle = episode.title
                                .replace(Regex("(?i)podcast|episódio|ep\\.?\\s*\\d*|#\\d*|\\bno\\b|\\bdo\\b|\\bda\\b|\\bde\\b|\\bcom\\b"), " ")
                                .replace(Regex("[|\\-\\[\\](){}:]"), " ")
                                .replace(Regex("\\s+"), " ")
                                .trim()

                            val finalQuery = "${episode.creatorName} $cleanTitle"
                                .replace(Regex("[^a-zA-Z0-9áàâãéèêíïóôõöúçñÁÀÂÃÉÈÊÍÏÓÔÕÖÚÇÑ\\s]"), " ")
                                .split("\\s+".toRegex())
                                .filter { it.isNotBlank() }
                                .joinToString("+") { URLEncoder.encode(it, "UTF-8") }

                            val url = "${AppConfig.youtubeSearchUrl}$finalQuery"
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        } catch (_: Exception) {
                            Toast.makeText(context, "Não foi possível abrir o link do YouTube.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE24B4A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Ver no YouTube", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }

                Text(
                    text = "O LydraCast utiliza um algoritmo de busca profunda por metadados para encontrar o vídeo correspondente no YouTube.",
                    color = CleanTextSecondary.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                    lineHeight = 14.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )

                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}
