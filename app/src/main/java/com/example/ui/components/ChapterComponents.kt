package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.ListAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.*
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
import coil.compose.AsyncImage
import com.example.data.database.EpisodeChapter
import com.example.data.rss.ChapterHelper
import com.example.ui.theme.*

@Composable
fun InlineChapterPill(
    chapters: List<EpisodeChapter>,
    currentPositionMs: Long,
    accentColor: Color,
    textPrimaryColor: Color,
    surfaceColor: Color,
    onOpenChaptersSheet: () -> Unit,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (chapters.isEmpty()) return
    val currentIdx = ChapterHelper.findCurrentChapterIndex(chapters, currentPositionMs).coerceAtLeast(0)
    val currentChapter = chapters[currentIdx]

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("player_active_chapter_pill"),
        shape = RoundedCornerShape(14.dp),
        color = surfaceColor,
        border = BorderStroke(0.5.dp, accentColor.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onPreviousChapter,
                enabled = currentIdx > 0 || currentPositionMs - currentChapter.startTimeMs > 4000L,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_prev_chapter_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.SkipPrevious,
                    contentDescription = "Capítulo anterior",
                    tint = textPrimaryColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenChaptersSheet)
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ListAlt,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Cap. ${currentIdx + 1}/${chapters.size} · ${ChapterHelper.formatChapterTime(currentChapter.startTimeMs)}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = currentChapter.title,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = textPrimaryColor,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                }
            }

            IconButton(
                onClick = onNextChapter,
                enabled = currentIdx < chapters.lastIndex,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_next_chapter_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = "Próximo capítulo",
                    tint = if (currentIdx < chapters.lastIndex) textPrimaryColor else textPrimaryColor.copy(alpha = 0.35f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeChaptersSheet(
    episodeTitle: String,
    chapters: List<EpisodeChapter>,
    currentPositionMs: Long,
    isLoading: Boolean,
    hasRemoteChaptersUrl: Boolean,
    onRefresh: () -> Unit,
    onSelectChapter: (EpisodeChapter) -> Unit,
    onDismiss: () -> Unit,
    canGenerateAiChapters: Boolean = false,
    onGenerateAiChapters: (() -> Unit)? = null
) {
    val activeIdx = ChapterHelper.findCurrentChapterIndex(chapters, currentPositionMs)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CleanSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (chapters.isEmpty()) "Capítulos" else "Capítulos (${chapters.size})",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        color = CleanTextPrimary
                    )
                    Text(
                        text = episodeTitle,
                        fontSize = 12.sp,
                        color = CleanTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (hasRemoteChaptersUrl) {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Atualizar capítulos", tint = CleanPrimary)
                    }
                }
                if (canGenerateAiChapters && onGenerateAiChapters != null && !isLoading) {
                    TextButton(
                        onClick = onGenerateAiChapters,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("chapters_generate_ai_header_btn")
                    ) {
                        Text("IA", fontWeight = FontWeight.Bold, color = IndustrialAI)
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar", tint = CleanTextSecondary)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when {
                isLoading && chapters.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator(color = CleanPrimary)
                            Text("A preparar capítulos do episódio...", color = CleanTextSecondary, fontSize = 13.sp)
                        }
                    }
                }
                chapters.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ListAlt, contentDescription = null, tint = CleanOutline, modifier = Modifier.size(48.dp))
                            Text(
                                text = "Este episódio não disponibilizou capítulos em RSS (podcast:chapters / Podlove) nem marcadores ID3 no áudio.",
                                color = CleanTextSecondary,
                                fontSize = 13.sp
                            )
                            if (canGenerateAiChapters && onGenerateAiChapters != null) {
                                Button(
                                    onClick = onGenerateAiChapters,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("chapters_generate_ai_empty_btn"),
                                    colors = ButtonDefaults.buttonColors(containerColor = IndustrialAI),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Gerar Capítulos com IA", fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("episode_chapters_list"),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        itemsIndexed(chapters) { index, chapter ->
                            ChapterRowItem(
                                index = index,
                                chapter = chapter,
                                isActive = index == activeIdx,
                                currentPositionMs = currentPositionMs,
                                onClick = { onSelectChapter(chapter) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ChapterRowItem(
    index: Int,
    chapter: EpisodeChapter,
    isActive: Boolean,
    currentPositionMs: Long,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag("chapter_item_$index"),
        color = if (isActive) CleanPrimary.copy(alpha = 0.13f) else CleanBackground,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (isActive) 1.dp else 0.5.dp,
            color = if (isActive) CleanPrimary.copy(alpha = 0.55f) else CleanOutline.copy(alpha = 0.2f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (chapter.imageUrl.isNotBlank()) {
                    AsyncImage(
                        model = chapter.imageUrl,
                        contentDescription = chapter.title,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(if (isActive) CleanPrimary else CleanSurface),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isActive) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        } else {
                            Text(
                                text = "${index + 1}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanTextSecondary
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = chapter.title,
                            fontSize = 14.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                            color = CleanTextPrimary,
                            maxLines = 1,
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .basicMarquee()
                        )
                        val sourceLabel = when (chapter.source) {
                            "SHOW_NOTES_REGEX" -> "Notas"
                            "AI_GENERATED" -> "IA"
                            else -> ""
                        }
                        if (sourceLabel.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = CleanSurface,
                                border = BorderStroke(0.5.dp, CleanTextSecondary.copy(alpha = 0.25f))
                            ) {
                                Text(
                                    text = sourceLabel,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CleanTextSecondary,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                    if (chapter.shortSummary.isNotBlank()) {
                        Text(
                            text = chapter.shortSummary,
                            fontSize = 11.sp,
                            color = CleanTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (chapter.endTimeMs > chapter.startTimeMs) {
                        val durMin = ((chapter.endTimeMs - chapter.startTimeMs) / 1000L)
                        Text(
                            text = "${ChapterHelper.formatChapterTime(chapter.startTimeMs)} · Duração ${ChapterHelper.formatChapterTime(durMin * 1000L)}",
                            fontSize = 11.sp,
                            color = if (isActive) CleanPrimary else CleanTextSecondary
                        )
                    } else {
                        Text(
                            text = ChapterHelper.formatChapterTime(chapter.startTimeMs),
                            fontSize = 11.sp,
                            color = if (isActive) CleanPrimary else CleanTextSecondary
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (isActive) CleanPrimary else CleanSurface,
                    border = if (isActive) null else BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.25f))
                ) {
                    Text(
                        text = ChapterHelper.formatChapterTime(chapter.startTimeMs),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isActive) Color.White else CleanPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            if (isActive && chapter.endTimeMs > chapter.startTimeMs) {
                val chapterSpan = (chapter.endTimeMs - chapter.startTimeMs).coerceAtLeast(1L)
                val chapterProgress = ((currentPositionMs - chapter.startTimeMs).toFloat() / chapterSpan.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { chapterProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape),
                    color = CleanPrimary,
                    trackColor = CleanOutline.copy(alpha = 0.2f)
                )
            }
        }
    }
}

@Composable
fun ChaptersCompactStrip(
    chapters: List<EpisodeChapter>,
    currentPositionMs: Long,
    isCurrentActive: Boolean,
    onSelectChapter: (EpisodeChapter) -> Unit,
    modifier: Modifier = Modifier
) {
    if (chapters.isEmpty()) return
    val activeIdx = ChapterHelper.findCurrentChapterIndex(chapters, currentPositionMs)
    LazyRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("episode_chapters_compact_strip"),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(
            items = chapters,
            key = { idx, ch -> ch.id.ifBlank { "${ch.startTimeMs}_$idx" } }
        ) { idx, chapter ->
            val active = isCurrentActive && idx == activeIdx
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (active) CleanPrimary.copy(alpha = 0.14f) else CleanSurface,
                border = BorderStroke(
                    width = if (active) 1.dp else 0.5.dp,
                    color = if (active) CleanPrimary else CleanTextSecondary.copy(alpha = 0.30f)
                ),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelectChapter(chapter) }
                    .testTag("chapter_chip_$idx")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = ChapterHelper.formatChapterTime(chapter.startTimeMs),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = CleanPrimary
                    )
                    Text(
                        text = chapter.title,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = CleanTextPrimary,
                        maxLines = 1,
                        modifier = Modifier
                            .widthIn(max = 150.dp)
                            .basicMarquee()
                    )
                }
            }
        }
    }
}

