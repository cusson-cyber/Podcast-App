package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.database.EpisodeChapter
import com.example.data.database.EpisodeTranscript
import com.example.data.database.TranscriptCue
import com.example.data.database.TranscriptSource
import com.example.data.rss.TranscriptProgress
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import java.util.Locale

@Composable
internal fun SpotifyTranscriptHeader(
    episodeTitle: String,
    creatorName: String,
    artworkUrl: String?,
    transcript: EpisodeTranscript?,
    accentColor: Color,
    searchExpanded: Boolean,
    isTranscribing: Boolean = false,
    onArtworkLoaded: (android.graphics.drawable.Drawable) -> Unit,
    onToggleSearch: () -> Unit,
    onRegenerate: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Surface(shape = RoundedCornerShape(10.dp), color = CleanSurface, modifier = Modifier.size(40.dp)) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = episodeTitle,
                onSuccess = { onArtworkLoaded(it.result.drawable) },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
            Text(
                text = episodeTitle,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = CleanTextPrimary,
                maxLines = 1,
                modifier = Modifier.basicMarquee()
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = creatorName.ifBlank { "Transcrição" },
                    fontSize = 12.sp,
                    color = CleanTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (transcript != null) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accentColor.copy(alpha = 0.16f),
                        modifier = Modifier.testTag("spotify_transcript_source_badge")
                    ) {
                        Text(
                            text = transcriptSourceBadgeLabel(transcript),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
        if (transcript != null) {
            IconButton(
                onClick = onToggleSearch,
                modifier = Modifier.size(48.dp).testTag("spotify_transcript_search_toggle")
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Buscar na transcrição",
                    tint = if (searchExpanded) accentColor else CleanTextPrimary
                )
            }
            if (onRegenerate != null && !isTranscribing) {
                IconButton(
                    onClick = onRegenerate,
                    modifier = Modifier.size(48.dp).testTag("spotify_transcript_regenerate_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Regenerar transcrição",
                        tint = CleanTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            IconButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Transcrição", transcript.toDisplayText()))
                    Toast.makeText(context, "Transcrição copiada!", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.size(48.dp).testTag("spotify_transcript_copy_btn")
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copiar transcrição", tint = CleanTextPrimary, modifier = Modifier.size(20.dp))
            }
        }
        IconButton(
            onClick = onDismiss,
            modifier = Modifier.size(48.dp).testTag("spotify_transcript_close_btn")
        ) {
            Icon(Icons.Default.Close, contentDescription = "Fechar transcrição", tint = CleanTextPrimary)
        }
    }
}

@Composable
internal fun SpotifyTranscriptSearchBar(
    visible: Boolean,
    searchQuery: String,
    matchCount: Int,
    focusedMatchPos: Int,
    accentColor: Color,
    onQueryChange: (String) -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit
) {
    AnimatedVisibility(visible = visible) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onQueryChange,
                placeholder = { Text("Buscar palavra ou locutor...", fontSize = 13.sp) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { if (matchCount > 0) onNextMatch() }),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).testTag("spotify_transcript_search_input")
            )
            if (searchQuery.isNotBlank()) {
                Text(
                    text = if (matchCount == 0) "0/0" else "${focusedMatchPos + 1}/$matchCount",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (matchCount == 0) CleanLiveRed else accentColor
                )
                if (matchCount > 0) {
                    IconButton(onClick = onPrevMatch, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Anterior", tint = CleanTextPrimary)
                    }
                    IconButton(onClick = onNextMatch, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Seguinte", tint = CleanTextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SpotifyTranscriptCueLine(
    cue: TranscriptCue,
    isActive: Boolean,
    isPast: Boolean,
    isMatch: Boolean,
    isFocusedMatch: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    onShareQuote: (() -> Unit)? = null
) {
    val textColor = when {
        isActive || isFocusedMatch -> CleanTextPrimary
        isMatch -> CleanTextPrimary.copy(alpha = 0.90f)
        isPast -> CleanTextPrimary.copy(alpha = 0.42f)
        else -> CleanTextPrimary.copy(alpha = 0.62f)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    isFocusedMatch -> accentColor.copy(alpha = 0.18f)
                    isActive -> accentColor.copy(alpha = 0.10f)
                    else -> Color.Transparent
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = if (isActive || isFocusedMatch) 12.dp else 4.dp, vertical = 8.dp)
            .testTag("spotify_cue_${cue.index}"),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (isActive || isFocusedMatch) {
            Box(
                modifier = Modifier
                    .padding(top = 4.dp)
                    .width(3.5.dp)
                    .height(24.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = cue.timestampLabel,
                    fontSize = 11.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    color = if (isActive || isFocusedMatch) accentColor else CleanTextSecondary.copy(alpha = 0.7f)
                )
                if (!cue.speaker.isNullOrBlank()) {
                    Text(
                        text = cue.speaker,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isActive) accentColor else CleanTextSecondary.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = cue.text,
                fontSize = if (isActive || isFocusedMatch) 21.sp else 18.sp,
                lineHeight = if (isActive || isFocusedMatch) 29.sp else 25.sp,
                fontWeight = if (isActive || isFocusedMatch) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = textColor
            )
        }
        if (onShareQuote != null) {
            IconButton(
                onClick = onShareQuote,
                modifier = Modifier.size(48.dp).testTag("spotify_cue_quote_${cue.index}")
            ) {
                Icon(
                    imageVector = Icons.Default.FormatQuote,
                    contentDescription = "Criar cartão de citação",
                    tint = if (isActive || isFocusedMatch) accentColor else CleanTextSecondary.copy(alpha = 0.6f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
internal fun SpotifyFollowPlaybackPill(
    visible: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(visible = visible, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(24.dp),
            color = accentColor,
            shadowElevation = 6.dp,
            modifier = Modifier
                .defaultMinSize(minHeight = 48.dp)
                .testTag("spotify_transcript_follow_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                Text("Seguir reprodução", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
internal fun SpotifyTranscriptBottomBar(
    activeChapter: EpisodeChapter?,
    chaptersCount: Int,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    accentColor: Color,
    onSeekToMs: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenChapters: (() -> Unit)?
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    val displayFraction = if (isDragging) dragFraction else (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Surface(
        color = CleanSurface.copy(alpha = 0.92f),
        border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.18f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (onOpenChapters != null && chaptersCount > 0) {
                Surface(
                    onClick = onOpenChapters,
                    shape = RoundedCornerShape(16.dp),
                    color = accentColor.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("spotify_transcript_chapter_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ListAlt, contentDescription = null, tint = accentColor, modifier = Modifier.size(16.dp))
                        Text(
                            text = activeChapter?.title ?: "Ver capítulos ($chaptersCount)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = CleanTextPrimary,
                            maxLines = 1,
                            modifier = Modifier.weight(1f).basicMarquee()
                        )
                        Text("$chaptersCount cap.", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = accentColor)
                    }
                }
            }

            Slider(
                value = displayFraction,
                onValueChange = { isDragging = true; dragFraction = it },
                onValueChangeFinished = { isDragging = false; onSeekToMs((dragFraction * safeDuration).toLong()) },
                colors = SliderDefaults.colors(
                    thumbColor = accentColor,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = CleanTextSecondary.copy(alpha = 0.25f)
                ),
                modifier = Modifier.fillMaxWidth().testTag("spotify_transcript_slider")
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatSpotifyDuration((displayFraction * safeDuration).toLong()), fontSize = 11.sp, color = CleanTextSecondary)
                Text(formatSpotifyDuration(durationMs.coerceAtLeast(0L)), fontSize = 11.sp, color = CleanTextSecondary)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onSeekToMs((positionMs - 10_000L).coerceAtLeast(0L)) },
                    modifier = Modifier.size(48.dp).testTag("spotify_transcript_rewind_10")
                ) {
                    Icon(Icons.Default.Replay10, contentDescription = "Voltar 10 segundos", tint = CleanTextPrimary, modifier = Modifier.size(28.dp))
                }
                Spacer(modifier = Modifier.width(20.dp))
                Surface(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    color = accentColor,
                    modifier = Modifier.size(56.dp).testTag("spotify_transcript_play_pause")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pausar" else "Reproduzir",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(20.dp))
                IconButton(
                    onClick = { onSeekToMs((positionMs + 30_000L).coerceAtMost(safeDuration)) },
                    modifier = Modifier.size(48.dp).testTag("spotify_transcript_forward_30")
                ) {
                    Icon(Icons.Default.Forward30, contentDescription = "Avançar 30 segundos", tint = CleanTextPrimary, modifier = Modifier.size(28.dp))
                }
            }
        }
    }
}

internal fun Color.compositeOverSafe(background: Color): Color {
    val invA = 1f - alpha
    return Color(
        red = red * alpha + background.red * invA,
        green = green * alpha + background.green * invA,
        blue = blue * alpha + background.blue * invA,
        alpha = 1f
    )
}

private fun formatSpotifyDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}
