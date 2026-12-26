package com.example.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastEpisode
import com.example.feature.foryou.ForYouAiHook
import com.example.ui.components.formatDuration
import com.example.ui.theme.*
import android.widget.Toast

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryOverlay(
    episode: PodcastEpisode,
    isSummarizing: Boolean,
    onDismiss: () -> Unit,
    onSaveOffline: () -> Unit,
    onGenerateSummary: () -> Unit,
    aiHook: ForYouAiHook? = null,
    isLoadingAiHook: Boolean = false,
    defaultKeyMomentMs: Long? = null,
    onRequestAiHook: (() -> Unit)? = null,
    onJumpToKeyMoment: ((Long) -> Unit)? = null,
    onMoreLikeThis: (() -> Unit)? = null
) {
    val context = LocalContext.current
    LaunchedEffect(episode.id, onRequestAiHook) {
        if (onRequestAiHook != null && aiHook == null && !isLoadingAiHook) {
            onRequestAiHook()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CleanBackground,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
        ) {
            // Header Title
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(CleanPurpleContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = CleanPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Resumo Inteligente por IA",
                            color = CleanTextPrimary,
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp
                        )
                        Text(
                            text = episode.title,
                            color = CleanTextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row {
                    val copySummary = episode.summaryText?.takeIf { it.isNotBlank() }
                    if (copySummary != null) {
                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                if (clipboard != null) {
                                    runCatching {
                                        val clip = android.content.ClipData.newPlainText("Resumo IA", copySummary)
                                        clipboard.setPrimaryClip(clip)
                                    }
                                    Toast.makeText(context, "Resumo copiado!", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar", tint = CleanPrimary)
                        }
                    }
                    IconButton(
                        onClick = onSaveOffline,
                        modifier = Modifier.testTag("save_offline_btn")
                    ) {
                        Icon(
                            if (episode.isSavedForOffline) Icons.Filled.FileDownloadDone else Icons.Outlined.FileDownload,
                            contentDescription = "Salvar Offline",
                            tint = CleanPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (onRequestAiHook != null || aiHook != null || onMoreLikeThis != null || onJumpToKeyMoment != null) {
                SummaryEmbeddedAiHookCard(
                    episode = episode,
                    aiHook = aiHook,
                    isLoadingAiHook = isLoadingAiHook,
                    defaultKeyMomentMs = defaultKeyMomentMs,
                    onJumpToKeyMoment = onJumpToKeyMoment,
                    onMoreLikeThis = onMoreLikeThis
                )
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (isSummarizing) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    colors = CardDefaults.cardColors(containerColor = CleanSurface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = CleanPrimary)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "O Gemini está a sintetizar os tópicos do áudio...",
                            color = CleanTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "A extrair os momentos decisivos para uma leitura agradável",
                            color = CleanTextSecondary,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                val summary = episode.summaryText?.takeIf { it.isNotBlank() }
                if (summary != null) {
                    val rawLines = summary.split("\n").filter { it.isNotBlank() }

                    // Card 1: Visão Geral / Síntese
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CleanSurface),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.15f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("📌", fontSize = 16.sp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "SÍNTESE EXECUTIVA",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = CleanPrimary,
                                    letterSpacing = 1.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = rawLines.firstOrNull() ?: summary,
                                color = CleanTextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Card 2: Pontos Chave & Destaques
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CleanSurface),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.15f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("💡", fontSize = 16.sp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "PONTOS-CHAVE & INSIGHTS",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = CleanPrimary,
                                    letterSpacing = 1.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))

                            val keyPoints = if (rawLines.size > 1) rawLines.drop(1) else listOf(summary)
                            keyPoints.forEachIndexed { idx, line ->
                                Row(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Surface(
                                        color = CleanPurpleContainer,
                                        shape = CircleShape,
                                        modifier = Modifier.size(20.dp).padding(top = 2.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${idx + 1}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = CleanPrimary
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = line.removePrefix("-").removePrefix("•").trim(),
                                        color = CleanTextPrimary,
                                        fontSize = 13.sp,
                                        lineHeight = 20.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    val isLocalOrPlaceholder = com.example.data.api.GeminiEpisodeInsightsHelper.isLocalOrPlaceholderSummary(summary)
                    OutlinedButton(
                        onClick = onGenerateSummary,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("summary_overlay_refresh_button")
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isLocalOrPlaceholder) "Atualizar com Gemini IA" else "Regenerar com Gemini",
                            color = CleanPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Ainda não gerou o resumo inteligente deste episódio.",
                            color = CleanTextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )
                        Button(
                            onClick = onGenerateSummary,
                            colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(0.9f).height(48.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = "Gerar", tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Gerar Resumo por IA com Gemini", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryEmbeddedAiHookCard(
    episode: PodcastEpisode,
    aiHook: ForYouAiHook?,
    isLoadingAiHook: Boolean,
    defaultKeyMomentMs: Long?,
    onJumpToKeyMoment: ((Long) -> Unit)?,
    onMoreLikeThis: (() -> Unit)?
) {
    val keyMomentMs = (aiHook?.suggestedStartMs ?: defaultKeyMomentMs ?: 0L).coerceAtLeast(0L)
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("foryou_ai_hook_card"),
        colors = CardDefaults.cardColors(containerColor = CleanSurface),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, IndustrialAI.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = IndustrialAI,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "POR QUE OUVIR? (IA)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Black,
                    color = IndustrialAI,
                    letterSpacing = 0.8.sp
                )
            }

            if (isLoadingAiHook) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = IndustrialAI)
                    Text(
                        text = "A gerar gancho e destaques rápidos...",
                        fontSize = 12.sp,
                        color = CleanTextSecondary
                    )
                }
            } else {
                val hookText = aiHook?.hookLine?.takeIf { it.isNotBlank() }
                    ?: episode.description.replace(Regex("<[^>]*>"), " ").replace(Regex("\\s+"), " ").trim().take(180)
                        .ifBlank { "Episódio selecionado em ${episode.topic.ifBlank { "Podcast" }}." }
                Text(
                    text = hookText,
                    color = CleanTextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Medium
                )
                aiHook?.keyPoints?.forEach { point ->
                    Text(
                        text = "• $point",
                        color = CleanTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }

            if (onJumpToKeyMoment != null || onMoreLikeThis != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onJumpToKeyMoment != null && keyMomentMs > 0L) {
                        OutlinedButton(
                            onClick = { onJumpToKeyMoment(keyMomentMs) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("foryou_key_moment_btn"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Filled.FastForward, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Ir para ${formatDuration(keyMomentMs)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (onMoreLikeThis != null) {
                        OutlinedButton(
                            onClick = onMoreLikeThis,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("foryou_more_like_this_btn"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Filled.ThumbUp, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Mais como este",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanTextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
