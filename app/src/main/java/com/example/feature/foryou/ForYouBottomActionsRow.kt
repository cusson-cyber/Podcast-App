package com.example.feature.foryou

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialAI
import com.example.ui.theme.IndustrialPlaylist
import com.example.ui.theme.IndustrialYouTube

data class ForYouMediaActionsUi(
    val chaptersCount: Int = 0,
    val isLoadingChapters: Boolean = false,
    val hasTranscript: Boolean = false,
    val isTranscribing: Boolean = false,
    val onOpenTranscript: (() -> Unit)? = null,
    val onOpenChapters: (() -> Unit)? = null
)

@Composable
internal fun ForYouBottomActionsRow(
    currentRec: PodcastRecommendation?,
    savedEpisodeIds: Set<String>,
    isQueued: Boolean,
    mediaActions: ForYouMediaActionsUi = ForYouMediaActionsUi(),
    haptic: HapticFeedback = LocalHapticFeedback.current,
    onShowQueue: () -> Unit,
    onAddToQueue: (PodcastRecommendation) -> Unit,
    onNavigateToYouTube: (PodcastRecommendation) -> Unit,
    onShowSummary: (PodcastEpisode) -> Unit,
    onToggleSave: (PodcastRecommendation) -> Unit,
    onOpenFullPlayer: (PodcastEpisode) -> Unit,
    onShare: (PodcastRecommendation) -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val fitsAllButtonsEvenly = maxWidth >= 432.dp
        Row(
            modifier = if (fitsAllButtonsEvenly) {
                Modifier.fillMaxWidth()
            } else {
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 4.dp)
            },
            horizontalArrangement = if (fitsAllButtonsEvenly) {
                Arrangement.SpaceEvenly
            } else {
                Arrangement.spacedBy(2.dp, Alignment.Start)
            },
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onShowQueue()
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.QueueMusic,
                    contentDescription = "Fila",
                    tint = IndustrialPlaylist,
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentRec?.let { onAddToQueue(it) }
                },
                enabled = currentRec != null,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("foryou_add_to_queue_btn")
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (isQueued) CleanPrimary.copy(alpha = 0.14f) else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isQueued) {
                            Icons.AutoMirrored.Filled.PlaylistAddCheck
                        } else {
                            Icons.AutoMirrored.Filled.PlaylistAdd
                        },
                        contentDescription = if (isQueued) {
                            "Na lista de reprodução"
                        } else {
                            "Adicionar à lista de reprodução"
                        },
                        tint = when {
                            currentRec == null -> CleanTextSecondary.copy(alpha = 0.4f)
                            isQueued -> CleanPrimary
                            else -> CleanTextSecondary
                        },
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            IconButton(
                onClick = { currentRec?.let { onNavigateToYouTube(it) } },
                enabled = currentRec != null,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    Icons.Default.SmartDisplay,
                    contentDescription = "YouTube",
                    tint = IndustrialYouTube,
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentRec?.let { onShowSummary(it.toPodcastEpisode()) }
                },
                enabled = currentRec != null,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("foryou_ai_summary_btn")
            ) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = "Resumo Inteligente por IA",
                    tint = IndustrialAI,
                    modifier = Modifier.size(24.dp)
                )
            }

            val isSaved = currentRec != null && savedEpisodeIds.contains(currentRec.id)
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentRec?.let { onToggleSave(it) }
                },
                enabled = currentRec != null,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    if (isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                    contentDescription = "Salvar",
                    tint = if (isSaved) CleanPrimary else CleanTextSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentRec?.let { onOpenFullPlayer(it.toPodcastEpisode()) }
                },
                enabled = currentRec != null,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("foryou_open_full_player_btn")
            ) {
                Surface(
                    modifier = Modifier.size(36.dp),
                    shape = RoundedCornerShape(10.dp),
                    color = CleanSurface,
                    border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.2f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.OpenInFull,
                            contentDescription = "Expandir",
                            tint = CleanTextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Transcript icon (right before Chapters & Share)
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    mediaActions.onOpenTranscript?.invoke()
                },
                enabled = currentRec != null && mediaActions.onOpenTranscript != null,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("foryou_transcript_btn")
            ) {
                val active = mediaActions.hasTranscript || mediaActions.isTranscribing
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (active) CleanPrimary.copy(alpha = 0.14f) else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.TextFields,
                        contentDescription = if (mediaActions.isTranscribing) "Transcrição em progresso" else "Transcrição",
                        tint = when {
                            currentRec == null -> CleanTextSecondary.copy(alpha = 0.4f)
                            mediaActions.isTranscribing || mediaActions.hasTranscript -> CleanPrimary
                            else -> CleanTextSecondary
                        },
                        modifier = Modifier.size(22.dp)
                    )
                    if (mediaActions.isTranscribing) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 3.dp, end = 3.dp)
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(CleanPrimary)
                        )
                    }
                }
            }

            // Chapters icon (right before Share)
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    mediaActions.onOpenChapters?.invoke()
                },
                enabled = currentRec != null && mediaActions.onOpenChapters != null,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("foryou_chapters_btn")
            ) {
                val hasChapters = mediaActions.chaptersCount > 0
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(if (hasChapters) CleanPrimary.copy(alpha = 0.14f) else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    if (mediaActions.isLoadingChapters && !hasChapters) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = CleanPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ListAlt,
                            contentDescription = "Capítulos",
                            tint = when {
                                currentRec == null -> CleanTextSecondary.copy(alpha = 0.4f)
                                hasChapters -> CleanPrimary
                                else -> CleanTextSecondary
                            },
                            modifier = Modifier.size(22.dp)
                        )
                        if (hasChapters) {
                            Surface(
                                shape = CircleShape,
                                color = CleanPrimary,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 1.dp, end = 1.dp)
                            ) {
                                Text(
                                    text = mediaActions.chaptersCount.coerceAtMost(99).toString(),
                                    color = Color.White,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 3.dp)
                                )
                            }
                        }
                    }
                }
            }

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    currentRec?.let { onShare(it) }
                },
                enabled = currentRec != null,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("foryou_share_btn")
            ) {
                Icon(
                    Icons.Default.Share,
                    contentDescription = "Partilhar",
                    tint = CleanTextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
