package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.api.EpisodeSmartSummaryHelper
import com.example.data.database.EpisodeChapter
import com.example.data.database.EpisodeSmartSummary
import com.example.data.database.PodcastEpisode
import com.example.data.rss.ChapterHelper
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanPurpleContainer
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialAI

@Composable
fun SmartSummaryCollapsibleCard(
    episode: PodcastEpisode,
    structuredSummary: EpisodeSmartSummary?,
    chapters: List<EpisodeChapter>,
    hasAiKey: Boolean,
    isSummarizing: Boolean,
    onCopy: (String) -> Unit,
    onSeekToMs: (Long) -> Unit,
    onGenerateSummary: (forceRefresh: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val resolvedSummary = remember(structuredSummary, episode.summaryText, chapters) {
        structuredSummary?.takeIf { it.isMeaningful() }
            ?: EpisodeSmartSummaryHelper.parseFromPlainText(episode, episode.summaryText, chapters)
    }
    var expanded by remember(resolvedSummary != null) { mutableStateOf(resolvedSummary != null) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CleanSurface,
        border = BorderStroke(0.5.dp, CleanTextSecondary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("episode_detail_ai_summary_card")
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
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = resolvedSummary != null) { expanded = !expanded }
                    .testTag("episode_detail_summary_toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = IndustrialAI, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Resumo Inteligente",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = CleanTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val isAi = resolvedSummary?.source == "AI"
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (isAi && hasAiKey) CleanPurpleContainer else CleanBackground
                    ) {
                        Text(
                            text = if (isAi && hasAiKey) "IA" else if (hasAiKey) "Pronto" else "Local",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isAi && hasAiKey) IndustrialAI else CleanTextSecondary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (resolvedSummary != null) {
                        IconButton(
                            onClick = { onCopy(resolvedSummary.toClipboardText()) },
                            modifier = Modifier.testTag("episode_detail_copy_summary_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copiar resumo", tint = CleanPrimary, modifier = Modifier.size(18.dp))
                        }
                        Icon(
                            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (expanded) "Recolher resumo" else "Expandir resumo",
                            tint = CleanTextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            when {
                isSummarizing -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = IndustrialAI)
                        Text("A sintetizar o episódio...", fontSize = 12.sp, color = CleanTextSecondary)
                    }
                }
                resolvedSummary != null -> {
                    AnimatedVisibility(visible = expanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (resolvedSummary.executiveSummary.isNotBlank()) {
                                Text(
                                    text = resolvedSummary.executiveSummary,
                                    fontSize = 13.sp,
                                    lineHeight = 20.sp,
                                    color = CleanTextPrimary
                                )
                            }
                            if (resolvedSummary.keyTakeaways.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    resolvedSummary.keyTakeaways.forEach { bullet ->
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Text("•", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = IndustrialAI)
                                            Text(
                                                text = bullet,
                                                fontSize = 12.sp,
                                                lineHeight = 18.sp,
                                                color = CleanTextSecondary,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                            if (resolvedSummary.chapterRefs.isNotEmpty()) {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(vertical = 2.dp),
                                    modifier = Modifier.testTag("episode_detail_summary_chapter_chips")
                                ) {
                                    items(resolvedSummary.chapterRefs, key = { "${it.chapterId}_${it.startMs}" }) { ref ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = CleanBackground,
                                            border = BorderStroke(0.5.dp, CleanPrimary.copy(alpha = 0.4f)),
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 48.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { onSeekToMs(ref.startMs) }
                                                .testTag("summary_chapter_chip_${ref.startMs}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(14.dp))
                                                Text(
                                                    text = ChapterHelper.formatChapterTime(ref.startMs),
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = CleanPrimary
                                                )
                                                Text(
                                                    text = ref.title,
                                                    fontSize = 11.sp,
                                                    color = CleanTextPrimary,
                                                    maxLines = 1,
                                                    modifier = Modifier
                                                        .width(120.dp)
                                                        .basicMarquee()
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            OutlinedButton(
                                onClick = { onGenerateSummary(true) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("episode_detail_refresh_summary_button"),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.5.dp, CleanTextSecondary.copy(alpha = 0.35f))
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = IndustrialAI)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (hasAiKey) "Atualizar Resumo" else "Atualizar Resumo Local",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CleanTextPrimary
                                )
                            }
                        }
                    }
                }
                else -> {
                    Text(
                        text = if (hasAiKey) {
                            "Gere uma síntese estruturada sob demanda com pontos-chave e saltos de capítulo."
                        } else {
                            "Gere um resumo local imediato usando notas e capítulos disponíveis."
                        },
                        fontSize = 12.sp,
                        color = CleanTextSecondary
                    )
                    Button(
                        onClick = { onGenerateSummary(true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("episode_detail_generate_summary_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = IndustrialAI),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (hasAiKey) "Gerar Resumo com IA" else "Gerar Resumo",
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }
    }
}
