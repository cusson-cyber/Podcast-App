package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.data.database.EpisodeChapter
import com.example.data.database.PodcastEpisode
import com.example.data.rss.ChapterHelper
import com.example.ui.components.PodcastCoverImage

internal val CarBgTop = Color(0xFF0B0E14)
internal val CarBgBottom = Color(0xFF131822)
internal val CarSurface = Color(0xFF1D2432)
internal val CarBorder = Color(0xFF334155)
internal val CarTextPrimary = Color(0xFFF8FAFC)
internal val CarTextSecondary = Color(0xFFCBD5E1)

@Composable
internal fun CarModeTopBar(
    accent: Color,
    onExit: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = CarSurface,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.6f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DirectionsCar,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "MODO CARRO",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    color = CarTextPrimary
                )
            }
        }

        Button(
            onClick = onExit,
            colors = ButtonDefaults.buttonColors(
                containerColor = CarSurface,
                contentColor = CarTextPrimary
            ),
            border = BorderStroke(1.dp, CarBorder),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .heightIn(min = 52.dp)
                .testTag("car_mode_exit_button")
        ) {
            Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Sair", fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
internal fun ColumnScope.CarModeEpisodeAndProgressSection(
    effectiveEpisode: PodcastEpisode,
    activeChapter: EpisodeChapter?,
    activeChapterIdx: Int,
    chaptersCount: Int,
    isWide: Boolean,
    accent: Color,
    displayProgress: Float,
    effectivePosMs: Long,
    effectiveDurMs: Long,
    onOpenChapters: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f),
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(
                modifier = Modifier.size(if (isWide) 108.dp else 88.dp),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.5.dp, CarBorder)
            ) {
                PodcastCoverImage(
                    imageUrl = effectiveEpisode.creatorAvatar,
                    contentDescription = effectiveEpisode.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    fallbackTitle = effectiveEpisode.title
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = effectiveEpisode.title,
                    fontSize = if (isWide) 24.sp else 21.sp,
                    fontWeight = FontWeight.Black,
                    color = CarTextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 27.sp
                )
                Text(
                    text = effectiveEpisode.creatorName.ifBlank { "LydraCast" },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (activeChapter != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenChapters)
                    ) {
                        Text(
                            text = "Cap. ${activeChapterIdx + 1}/$chaptersCount: ${activeChapter.title}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = CarTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(if (isWide) 18.dp else 26.dp))

        LinearProgressIndicator(
            progress = { displayProgress.coerceIn(0f, 1f) },
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(CircleShape),
            color = accent,
            trackColor = CarSurface
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = ChapterHelper.formatChapterTime(effectivePosMs),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = CarTextPrimary
            )
            Text(
                text = ChapterHelper.formatChapterTime(effectiveDurMs),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = CarTextSecondary
            )
        }
    }
}

@Composable
internal fun CarModePrimaryControls(
    isWide: Boolean,
    isLoadingAudio: Boolean,
    isCurrentActive: Boolean,
    isPlayingNow: Boolean,
    isReplay: Boolean,
    accent: Color,
    onAccent: Color,
    onSkipBack: () -> Unit,
    onPlayPause: () -> Unit,
    onSkipForward: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilledTonalButton(
            onClick = onSkipBack,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = CarSurface,
                contentColor = CarTextPrimary
            ),
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .weight(1f)
                .height(if (isWide) 84.dp else 94.dp)
                .testTag("car_mode_back_btn")
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Replay10, contentDescription = "Recuar 10 segundos", modifier = Modifier.size(36.dp))
                Text("-10s", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        Button(
            onClick = onPlayPause,
            colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = onAccent
            ),
            shape = RoundedCornerShape(36.dp),
            modifier = Modifier
                .weight(1.35f)
                .height(if (isWide) 92.dp else 108.dp)
                .testTag("car_mode_play_pause_btn")
        ) {
            if (isLoadingAudio && isCurrentActive) {
                CircularProgressIndicator(
                    color = onAccent,
                    strokeWidth = 4.dp,
                    modifier = Modifier.size(38.dp)
                )
            } else {
                Icon(
                    imageVector = when {
                        isPlayingNow -> Icons.Default.Pause
                        isReplay -> Icons.Default.Replay
                        else -> Icons.Default.PlayArrow
                    },
                    contentDescription = when {
                        isPlayingNow -> "Pausar"
                        isReplay -> "Repetir"
                        else -> "Reproduzir"
                    },
                    modifier = Modifier.size(54.dp)
                )
            }
        }

        FilledTonalButton(
            onClick = onSkipForward,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = CarSurface,
                contentColor = CarTextPrimary
            ),
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier
                .weight(1f)
                .height(if (isWide) 84.dp else 94.dp)
                .testTag("car_mode_forward_btn")
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.Forward30, contentDescription = "Avançar 30 segundos", modifier = Modifier.size(36.dp))
                Text("+30s", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
internal fun CarModeSecondaryControls(
    hasChapters: Boolean,
    hasPreviousEpisodes: Boolean,
    waitingListCount: Int,
    playbackSpeed: Float,
    isSpeakingSummary: Boolean,
    hasReadableSummary: Boolean,
    accent: Color,
    onPrevChapter: () -> Unit,
    onOpenChapters: () -> Unit,
    onNextChapter: () -> Unit,
    onPlayPrevious: () -> Unit,
    onOpenQueue: () -> Unit,
    onSkipNextQueue: () -> Unit,
    onCycleSpeed: () -> Unit,
    onQuickBookmark: () -> Unit,
    onToggleTtsSummary: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onQuickBookmark,
                colors = ButtonDefaults.outlinedButtonColors(containerColor = CarSurface, contentColor = CarTextPrimary),
                border = BorderStroke(1.dp, CarBorder),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.weight(1f).height(56.dp).testTag("car_mode_bookmark_btn")
            ) {
                Icon(Icons.Default.BookmarkAdd, contentDescription = "Guardar marcador", modifier = Modifier.size(22.dp), tint = accent)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Marcador", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            OutlinedButton(
                onClick = onToggleTtsSummary,
                enabled = hasReadableSummary || isSpeakingSummary,
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = if (isSpeakingSummary) accent.copy(alpha = 0.22f) else CarSurface,
                    contentColor = CarTextPrimary
                ),
                border = BorderStroke(1.dp, if (isSpeakingSummary) accent else CarBorder),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.weight(1f).height(56.dp).testTag("car_mode_tts_btn")
            ) {
                Icon(
                    imageVector = if (isSpeakingSummary) Icons.Default.Stop else Icons.Default.RecordVoiceOver,
                    contentDescription = if (isSpeakingSummary) "Parar leitura" else "Ler resumo",
                    modifier = Modifier.size(22.dp),
                    tint = accent
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isSpeakingSummary) "Parar Voz" else "Ler Resumo",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (hasChapters) {
                OutlinedButton(
                    onClick = onPrevChapter,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = CarSurface, contentColor = CarTextPrimary),
                    border = BorderStroke(1.dp, CarBorder),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1f).height(64.dp).testTag("car_mode_prev_chapter_btn")
                ) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "Capítulo anterior", modifier = Modifier.size(26.dp))
                }

                OutlinedButton(
                    onClick = onOpenChapters,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = CarSurface, contentColor = CarTextPrimary),
                    border = BorderStroke(1.dp, CarBorder),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1.4f).height(64.dp).testTag("car_mode_chapters_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ListAlt, contentDescription = null, modifier = Modifier.size(22.dp), tint = accent)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Capítulos", fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = onNextChapter,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = CarSurface, contentColor = CarTextPrimary),
                    border = BorderStroke(1.dp, CarBorder),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1f).height(64.dp).testTag("car_mode_next_chapter_btn")
                ) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Próximo capítulo", modifier = Modifier.size(26.dp))
                }
            } else {
                if (hasPreviousEpisodes) {
                    OutlinedButton(
                        onClick = onPlayPrevious,
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = CarSurface, contentColor = CarTextPrimary),
                        border = BorderStroke(1.dp, CarBorder),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.weight(1f).height(64.dp).testTag("car_mode_prev_episode_btn")
                    ) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Episódio anterior", modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Ant.", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                }

                OutlinedButton(
                    onClick = onOpenQueue,
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = CarSurface, contentColor = CarTextPrimary),
                    border = BorderStroke(1.dp, CarBorder),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.weight(1.2f).height(64.dp).testTag("car_mode_queue_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, modifier = Modifier.size(24.dp), tint = accent)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Fila ($waitingListCount)", fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }

                if (waitingListCount > 0) {
                    OutlinedButton(
                        onClick = onSkipNextQueue,
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = CarSurface, contentColor = CarTextPrimary),
                        border = BorderStroke(1.dp, CarBorder),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.weight(1f).height(64.dp).testTag("car_mode_next_queue_btn")
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Próximo na fila", modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Próx.", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            OutlinedButton(
                onClick = onCycleSpeed,
                colors = ButtonDefaults.outlinedButtonColors(containerColor = CarSurface, contentColor = CarTextPrimary),
                border = BorderStroke(1.dp, CarBorder),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f).height(64.dp).testTag("car_mode_speed_btn")
            ) {
                Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(22.dp), tint = accent)
                Spacer(modifier = Modifier.width(6.dp))
                Text("${playbackSpeed}x", fontSize = 15.sp, fontWeight = FontWeight.Black)
            }
        }
    }
}
