package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.AiLoadStatus
import com.example.data.database.EpisodeTranscript
import com.example.data.database.TranscriptSource
import com.example.data.rss.TranscriptCueParser
import com.example.data.rss.TranscriptProgress
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanPurpleContainer
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialAI

@Composable
fun SyncedTranscriptCard(
    transcript: EpisodeTranscript?,
    rawFallbackTranscript: String?,
    positionMs: Long,
    hasAiKey: Boolean,
    hasRssTranscript: Boolean,
    transcriptError: String?,
    transcriptInsight: String?,
    isTranscribing: Boolean,
    isSummarizingTranscript: Boolean,
    transcriptStatus: AiLoadStatus = transcript?.status ?: AiLoadStatus.IDLE,
    needsDataSaverConfirmation: Boolean = false,
    initialFollowPlayback: Boolean = true,
    onFollowPlaybackChanged: (Boolean) -> Unit = {},
    onSeekToMs: (Long) -> Unit,
    onGenerateTranscript: () -> Unit,
    onRegenerateTranscript: (() -> Unit)? = null,
    onCancelTranscript: (() -> Unit)? = null,
    onConfirmMeteredTranscript: (() -> Unit)? = null,
    onDismissMeteredTranscript: (() -> Unit)? = null,
    onSummarizeTranscript: () -> Unit,
    modifier: Modifier = Modifier,
    progress: TranscriptProgress? = null,
    onExpandFullScreen: (() -> Unit)? = null
) {
    val resolvedTranscript = remember(transcript, rawFallbackTranscript) {
        transcript ?: rawFallbackTranscript?.takeIf { it.isNotBlank() }?.let { raw ->
            TranscriptCueParser.parseToTranscript(
                episodeId = "",
                rawText = raw,
                source = TranscriptSource.CACHED
            )
        }
    }
    var expanded by remember(resolvedTranscript != null) { mutableStateOf(resolvedTranscript != null) }
    val isStreamingOrLoading = isTranscribing ||
        progress != null ||
        transcriptStatus == AiLoadStatus.PARTIAL ||
        resolvedTranscript?.isPartialStreaming == true

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CleanSurface,
        border = BorderStroke(0.5.dp, CleanTextSecondary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("episode_detail_transcript_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.TextFields, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(18.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Transcrição",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = CleanTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (resolvedTranscript != null) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = CleanBackground,
                                border = BorderStroke(0.5.dp, CleanTextSecondary.copy(alpha = 0.25f)),
                                modifier = Modifier.testTag("episode_detail_transcript_badge")
                            ) {
                                Text(
                                    text = transcriptSourceBadgeLabel(resolvedTranscript),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CleanTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
                if (resolvedTranscript != null) {
                    if (onRegenerateTranscript != null && !isStreamingOrLoading) {
                        IconButton(
                            onClick = onRegenerateTranscript,
                            modifier = Modifier.size(48.dp).testTag("episode_detail_transcript_regenerate_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Regenerar transcrição",
                                tint = CleanTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (onExpandFullScreen != null) {
                        IconButton(
                            onClick = onExpandFullScreen,
                            modifier = Modifier.size(48.dp).testTag("episode_detail_transcript_expand_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.OpenInFull,
                                contentDescription = "Abrir transcrição em tela cheia",
                                tint = CleanPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.size(48.dp).testTag("episode_detail_transcript_toggle_btn")
                    ) {
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (expanded) "Recolher transcrição" else "Expandir transcrição",
                            tint = CleanTextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            if (isStreamingOrLoading && resolvedTranscript != null) {
                TranscriptLinearProgressBanner(
                    progress = progress,
                    hasRssTranscript = hasRssTranscript,
                    hasPartialCues = true,
                    status = transcriptStatus,
                    accentColor = CleanPrimary,
                    onCancel = onCancelTranscript,
                    labelTestTag = "episode_detail_transcript_progress_label",
                    cancelTestTag = "episode_detail_transcript_cancel_btn",
                    modifier = Modifier.padding(horizontal = 0.dp)
                )
            }

            if (needsDataSaverConfirmation && onConfirmMeteredTranscript != null) {
                TranscriptDataSaverGuardBanner(
                    accentColor = CleanPrimary,
                    onConfirmMetered = onConfirmMeteredTranscript,
                    onDismissMetered = { onDismissMeteredTranscript?.invoke() },
                    confirmTag = "episode_detail_datasaver_confirm_btn",
                    dismissTag = "episode_detail_datasaver_dismiss_btn"
                )
            }

            when {
                isStreamingOrLoading && resolvedTranscript == null -> {
                    TranscriptLinearProgressBanner(
                        progress = progress,
                        hasRssTranscript = hasRssTranscript,
                        hasPartialCues = false,
                        status = transcriptStatus,
                        accentColor = CleanPrimary,
                        onCancel = onCancelTranscript,
                        labelTestTag = "episode_detail_transcript_progress_label",
                        cancelTestTag = "episode_detail_transcript_cancel_btn"
                    )
                }
                resolvedTranscript == null -> {
                    val isNoKey = transcriptStatus == AiLoadStatus.NO_KEY || (!hasRssTranscript && !hasAiKey)
                    val hint = transcriptError ?: when {
                        hasRssTranscript -> "Transcrição do criador disponível no feed (custo zero)."
                        hasAiKey -> "Sem transcrição do criador. Toque para transcrever com a sua chave pessoal."
                        else -> "Sem transcrição do criador. Adicione a sua chave pessoal em Definições para transcrever."
                    }
                    Text(
                        text = hint,
                        fontSize = 12.sp,
                        color = if (!transcriptError.isNullOrBlank() && !isNoKey) CleanLiveRed else CleanTextSecondary
                    )
                    OutlinedButton(
                        onClick = onGenerateTranscript,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("episode_detail_transcript_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.5.dp, CleanTextSecondary.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = if (hasRssTranscript) "Carregar Transcrição do Criador" else "Transcrever Áudio",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = CleanPrimary
                        )
                    }
                }
                else -> {
                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!resolvedTranscript.hasExactTimestamps) {
                                Text(
                                    text = "Tempos aproximados (texto sem marcação temporal original).",
                                    fontSize = 11.sp,
                                    color = CleanTextSecondary,
                                    modifier = Modifier.testTag("transcript_approx_notice")
                                )
                            }
                            SyncedCueLazyViewer(
                                transcript = resolvedTranscript,
                                positionMs = positionMs,
                                initialFollowPlayback = if (resolvedTranscript.hasExactTimestamps) initialFollowPlayback else false,
                                onFollowPlaybackChanged = onFollowPlaybackChanged,
                                onSeekToMs = onSeekToMs
                            )
                        }
                    }

                    if (isSummarizingTranscript) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = IndustrialAI,
                                trackColor = CleanTextSecondary.copy(alpha = 0.18f)
                            )
                            Text("A extrair pontos-chave...", fontSize = 12.sp, color = CleanTextSecondary)
                        }
                    } else if (!transcriptInsight.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CleanPurpleContainer
                        ) {
                            Text(
                                text = transcriptInsight,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = CleanTextPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onSummarizeTranscript,
                        enabled = !isSummarizingTranscript,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("episode_detail_summarize_transcript_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.5.dp, CleanTextSecondary.copy(alpha = 0.35f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CleanTextPrimary)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = IndustrialAI)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (transcriptInsight.isNullOrBlank()) "Extrair Pontos-Chave" else "Atualizar Pontos-Chave",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
