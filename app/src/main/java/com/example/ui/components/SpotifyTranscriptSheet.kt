package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.AiLoadStatus
import com.example.data.database.EpisodeChapter
import com.example.data.database.EpisodeTranscript
import com.example.data.database.TranscriptSource
import com.example.data.rss.ChapterHelper
import com.example.data.rss.TranscriptCueParser
import com.example.data.rss.TranscriptProgress
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpotifyTranscriptSheet(
    episodeTitle: String,
    creatorName: String,
    artworkUrl: String?,
    transcript: EpisodeTranscript?,
    rawFallbackTranscript: String?,
    chapters: List<EpisodeChapter> = emptyList(),
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isTranscribing: Boolean,
    progress: TranscriptProgress? = null,
    transcriptError: String? = null,
    transcriptStatus: AiLoadStatus = transcript?.status ?: AiLoadStatus.IDLE,
    hasRssTranscript: Boolean = false,
    hasAiKey: Boolean = false,
    needsDataSaverConfirmation: Boolean = false,
    initialFollowPlayback: Boolean = true,
    onFollowPlaybackChanged: (Boolean) -> Unit = {},
    onSeekToMs: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onGenerateTranscript: () -> Unit,
    onRegenerateTranscript: (() -> Unit)? = null,
    onCancelTranscript: (() -> Unit)? = null,
    onConfirmMeteredTranscript: (() -> Unit)? = null,
    onDismissMeteredTranscript: (() -> Unit)? = null,
    onOpenChapters: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = Color.Transparent,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        SpotifyTranscriptContent(
            episodeTitle = episodeTitle,
            creatorName = creatorName,
            artworkUrl = artworkUrl,
            transcript = transcript,
            rawFallbackTranscript = rawFallbackTranscript,
            chapters = chapters,
            positionMs = positionMs,
            durationMs = durationMs,
            isPlaying = isPlaying,
            isTranscribing = isTranscribing,
            progress = progress,
            transcriptError = transcriptError,
            transcriptStatus = transcriptStatus,
            hasRssTranscript = hasRssTranscript,
            hasAiKey = hasAiKey,
            needsDataSaverConfirmation = needsDataSaverConfirmation,
            initialFollowPlayback = initialFollowPlayback,
            onFollowPlaybackChanged = onFollowPlaybackChanged,
            onSeekToMs = onSeekToMs,
            onTogglePlayPause = onTogglePlayPause,
            onGenerateTranscript = onGenerateTranscript,
            onRegenerateTranscript = onRegenerateTranscript,
            onCancelTranscript = onCancelTranscript,
            onConfirmMeteredTranscript = onConfirmMeteredTranscript,
            onDismissMeteredTranscript = onDismissMeteredTranscript,
            onOpenChapters = onOpenChapters,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun SpotifyTranscriptContent(
    episodeTitle: String,
    creatorName: String,
    artworkUrl: String?,
    transcript: EpisodeTranscript?,
    rawFallbackTranscript: String?,
    chapters: List<EpisodeChapter> = emptyList(),
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isTranscribing: Boolean,
    progress: TranscriptProgress? = null,
    transcriptError: String? = null,
    transcriptStatus: AiLoadStatus = transcript?.status ?: AiLoadStatus.IDLE,
    hasRssTranscript: Boolean = false,
    hasAiKey: Boolean = false,
    needsDataSaverConfirmation: Boolean = false,
    initialFollowPlayback: Boolean = true,
    onFollowPlaybackChanged: (Boolean) -> Unit = {},
    onSeekToMs: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onGenerateTranscript: () -> Unit,
    onRegenerateTranscript: (() -> Unit)? = null,
    onCancelTranscript: (() -> Unit)? = null,
    onConfirmMeteredTranscript: (() -> Unit)? = null,
    onDismissMeteredTranscript: (() -> Unit)? = null,
    onOpenChapters: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val dynamicColors = rememberAnimatedDynamicArtworkColors(
        imageUrl = artworkUrl,
        defaultBg = CleanBackground,
        defaultAccent = CleanPrimary
    )
    val accentColor = dynamicColors.accentColor
    val bgTint = dynamicColors.backgroundColor

    val resolvedTranscript = remember(transcript, rawFallbackTranscript) {
        transcript ?: rawFallbackTranscript?.takeIf { it.isNotBlank() }?.let { raw ->
            TranscriptCueParser.parseToTranscript(episodeId = "", rawText = raw, source = TranscriptSource.CACHED)
        }
    }

    var searchExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var followPlayback by remember(resolvedTranscript?.hasExactTimestamps) {
        mutableStateOf(if (resolvedTranscript?.hasExactTimestamps == false) false else initialFollowPlayback)
    }
    var focusedMatchPos by remember { mutableIntStateOf(0) }
    var quoteCueStartIndex by remember { mutableStateOf<Int?>(null) }
    val listState = rememberLazyListState()

    val segments = resolvedTranscript?.segments.orEmpty()
    val activeIndex by remember(resolvedTranscript, positionMs) {
        derivedStateOf {
            if (resolvedTranscript == null || positionMs < 0L) -1 else resolvedTranscript.findActiveCueIndex(positionMs)
        }
    }
    val activeChapter = remember(chapters, positionMs) {
        chapters.getOrNull(ChapterHelper.findCurrentChapterIndex(chapters, positionMs))
    }
    val matchingIndices = remember(segments, searchQuery) {
        val q = searchQuery.trim()
        if (q.isBlank()) emptyList()
        else segments.mapIndexedNotNull { idx, cue ->
            if (cue.text.contains(q, ignoreCase = true) ||
                cue.speaker?.contains(q, ignoreCase = true) == true ||
                cue.timestampLabel.contains(q, ignoreCase = true)
            ) idx else null
        }
    }
    val dragPauseConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y != 0f && followPlayback) {
                    followPlayback = false
                    onFollowPlaybackChanged(false)
                }
                return Offset.Zero
            }
        }
    }

    val isStreamingOrLoading = isTranscribing ||
        progress != null ||
        transcriptStatus == AiLoadStatus.PARTIAL ||
        resolvedTranscript?.isPartialStreaming == true

    Column(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight(0.95f)
            .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        bgTint.copy(alpha = 0.96f),
                        accentColor.copy(alpha = 0.14f).compositeOverSafe(CleanBackground),
                        CleanBackground
                    )
                )
            )
            .testTag("spotify_transcript_sheet")
    ) {
        Box(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
            Box(modifier = Modifier.width(40.dp).height(4.dp).clip(CircleShape).background(CleanTextSecondary.copy(alpha = 0.4f)))
        }

        SpotifyTranscriptHeader(
            episodeTitle = episodeTitle,
            creatorName = creatorName,
            artworkUrl = artworkUrl,
            transcript = resolvedTranscript,
            accentColor = accentColor,
            searchExpanded = searchExpanded,
            isTranscribing = isStreamingOrLoading,
            onArtworkLoaded = { dynamicColors.onDrawableLoaded(it) },
            onToggleSearch = {
                searchExpanded = !searchExpanded
                if (!searchExpanded) searchQuery = ""
            },
            onRegenerate = onRegenerateTranscript,
            onDismiss = onDismiss
        )

        SpotifyTranscriptSearchBar(
            visible = searchExpanded && resolvedTranscript != null,
            searchQuery = searchQuery,
            matchCount = matchingIndices.size,
            focusedMatchPos = focusedMatchPos,
            accentColor = accentColor,
            onQueryChange = {
                searchQuery = it
                focusedMatchPos = 0
                if (it.isBlank() && resolvedTranscript?.hasExactTimestamps == true) followPlayback = true
            },
            onPrevMatch = {
                followPlayback = false
                val prev = if (focusedMatchPos - 1 < 0) matchingIndices.lastIndex else focusedMatchPos - 1
                focusedMatchPos = prev
                scope.launch { listState.animateScrollToItem(matchingIndices[prev]) }
            },
            onNextMatch = {
                followPlayback = false
                val next = (focusedMatchPos + 1) % matchingIndices.size
                focusedMatchPos = next
                scope.launch { listState.animateScrollToItem(matchingIndices[next]) }
            }
        )

        if (isStreamingOrLoading && resolvedTranscript != null) {
            TranscriptLinearProgressBanner(
                progress = progress,
                hasRssTranscript = hasRssTranscript,
                hasPartialCues = true,
                status = transcriptStatus,
                accentColor = accentColor,
                onCancel = onCancelTranscript
            )
        }

        if (needsDataSaverConfirmation && onConfirmMeteredTranscript != null) {
            TranscriptDataSaverGuardBanner(
                accentColor = accentColor,
                onConfirmMetered = onConfirmMeteredTranscript,
                onDismissMetered = { onDismissMeteredTranscript?.invoke() },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
            val density = LocalDensity.current
            val centerOffsetPx = remember(maxHeight, density) { with(density) { (maxHeight * 0.28f).toPx().toInt() } }

            LaunchedEffect(activeIndex, followPlayback, centerOffsetPx) {
                if (followPlayback && activeIndex in segments.indices && !listState.isScrollInProgress) {
                    listState.animateScrollToItem(index = activeIndex, scrollOffset = -centerOffsetPx)
                }
            }
            LaunchedEffect(searchQuery, matchingIndices.size) {
                if (searchQuery.isNotBlank() && matchingIndices.isNotEmpty()) {
                    followPlayback = false
                    focusedMatchPos = 0
                    listState.animateScrollToItem(matchingIndices.first(), scrollOffset = -centerOffsetPx)
                }
            }

            when {
                resolvedTranscript == null && isStreamingOrLoading -> {
                    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = accentColor,
                                trackColor = CleanTextSecondary.copy(alpha = 0.2f)
                            )
                            Text(
                                text = progress?.let { "A transcrever minutos seguintes... · ${it.statusLabel}" }
                                    ?: if (hasRssTranscript) "A transferir transcrição do criador..."
                                    else "A transcrever minutos seguintes...",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = CleanTextPrimary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag("spotify_transcript_progress_label")
                            )
                            Text(
                                text = "As falas aparecerão aqui em tempo real assim que o primeiro trecho estiver pronto.",
                                fontSize = 13.sp,
                                color = CleanTextSecondary,
                                textAlign = TextAlign.Center
                            )
                            if (onCancelTranscript != null) {
                                TextButton(
                                    onClick = onCancelTranscript,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("spotify_transcript_cancel_btn")
                                ) {
                                    Text("Cancelar", fontWeight = FontWeight.Bold, color = accentColor)
                                }
                            }
                        }
                    }
                }
                resolvedTranscript == null -> {
                    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Icon(Icons.Default.TextFields, contentDescription = null, tint = CleanOutline, modifier = Modifier.size(56.dp))
                            val isNoKeyState = transcriptStatus == AiLoadStatus.NO_KEY || (!hasRssTranscript && !hasAiKey)
                            Text(
                                text = transcriptError ?: when {
                                    hasRssTranscript -> "Transcrição do criador disponível no feed (custo zero)."
                                    hasAiKey -> "Transcreva o episódio completo com a sua chave API pessoal para acompanhar cada frase em sincronia."
                                    else -> "Este episódio não tem transcrição do criador. Adicione a sua chave pessoal (Gemini, OpenAI ou Groq) em Definições para transcrever com IA."
                                },
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = if (!transcriptError.isNullOrBlank() && !isNoKeyState) CleanLiveRed else CleanTextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.testTag(if (isNoKeyState) "spotify_transcript_no_key_msg" else "spotify_transcript_empty_msg")
                            )
                            Button(
                                onClick = onGenerateTranscript,
                                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.White),
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("spotify_transcript_generate_btn")
                            ) {
                                Text(
                                    text = when {
                                        !transcriptError.isNullOrBlank() -> "Tentar Novamente"
                                        hasRssTranscript -> "Carregar Transcrição do Criador"
                                        else -> "Transcrever Episódio Completo"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
                else -> {
                    val matchSet = remember(matchingIndices) { matchingIndices.toHashSet() }
                    val focusedCueIdx = matchingIndices.getOrNull(focusedMatchPos)
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        modifier = Modifier.fillMaxSize().nestedScroll(dragPauseConnection).testTag("spotify_transcript_list")
                    ) {
                        if (!resolvedTranscript.hasExactTimestamps) {
                            item(key = "approx_notice") {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = CleanSurface.copy(alpha = 0.7f),
                                    border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.25f))
                                ) {
                                    Text(
                                        text = "Tempos estimados (texto original sem marcação temporal exata).",
                                        fontSize = 12.sp,
                                        color = CleanTextSecondary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                        itemsIndexed(items = segments, key = { _, cue -> cue.index }) { idx, cue ->
                            SpotifyTranscriptCueLine(
                                cue = cue,
                                isActive = idx == activeIndex,
                                isPast = activeIndex >= 0 && idx < activeIndex,
                                isMatch = searchQuery.isNotBlank() && idx in matchSet,
                                isFocusedMatch = searchQuery.isNotBlank() && idx == focusedCueIdx,
                                accentColor = accentColor,
                                onClick = { onSeekToMs(cue.startMs) },
                                onShareQuote = { quoteCueStartIndex = idx }
                            )
                        }
                        item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(72.dp)) }
                    }

                    SpotifyFollowPlaybackPill(
                        visible = !followPlayback && activeIndex in segments.indices,
                        accentColor = accentColor,
                        onClick = {
                            followPlayback = true
                            onFollowPlaybackChanged(true)
                            scope.launch { listState.animateScrollToItem(activeIndex, scrollOffset = -centerOffsetPx) }
                        },
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp)
                    )
                }
            }
        }

        SpotifyTranscriptBottomBar(
            activeChapter = activeChapter,
            chaptersCount = chapters.size,
            positionMs = positionMs,
            durationMs = durationMs,
            isPlaying = isPlaying,
            accentColor = accentColor,
            onSeekToMs = onSeekToMs,
            onTogglePlayPause = onTogglePlayPause,
            onOpenChapters = onOpenChapters
        )
    }
    quoteCueStartIndex?.let { startIdx ->
        QuoteCardEditorSheet(
            cues = segments,
            initialStartIndex = startIdx,
            episodeTitle = episodeTitle,
            creatorName = creatorName,
            artworkUrl = artworkUrl,
            accentColor = accentColor,
            onDismiss = { quoteCueStartIndex = null }
        )
    }
}
