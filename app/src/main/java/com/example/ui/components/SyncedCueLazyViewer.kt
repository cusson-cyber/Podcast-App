package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.EpisodeTranscript
import com.example.data.database.TranscriptCue
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import kotlinx.coroutines.launch

@Composable
internal fun SyncedCueLazyViewer(
    transcript: EpisodeTranscript,
    positionMs: Long,
    initialFollowPlayback: Boolean,
    onFollowPlaybackChanged: (Boolean) -> Unit,
    onSeekToMs: (Long) -> Unit,
    onShareQuote: ((Int) -> Unit)? = null
) {
    val segments = transcript.segments
    var searchQuery by remember { mutableStateOf("") }
    var followPlayback by remember { mutableStateOf(initialFollowPlayback) }
    var focusedMatchPos by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val activeIndex by remember(transcript, positionMs) {
        derivedStateOf {
            if (positionMs < 0L) -1 else transcript.findActiveCueIndex(positionMs)
        }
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

    LaunchedEffect(activeIndex, followPlayback) {
        if (followPlayback && activeIndex in segments.indices && !listState.isScrollInProgress) {
            listState.animateScrollToItem(activeIndex)
        }
    }

    LaunchedEffect(searchQuery, matchingIndices.size) {
        focusedMatchPos = 0
        if (searchQuery.isNotBlank() && matchingIndices.isNotEmpty()) {
            followPlayback = false
            listState.animateScrollToItem(matchingIndices.first())
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = {
                searchQuery = it
                if (it.isBlank() && transcript.hasExactTimestamps) {
                    followPlayback = true
                    onFollowPlaybackChanged(true)
                }
            },
            placeholder = { Text("Buscar na transcrição...", fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Buscar", tint = CleanPrimary, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.testTag("transcript_search_clear")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Limpar busca", modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                if (matchingIndices.isNotEmpty()) {
                    val next = (focusedMatchPos + 1) % matchingIndices.size
                    focusedMatchPos = next
                    scope.launch { listState.animateScrollToItem(matchingIndices[next]) }
                }
            }),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("transcript_search_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = followPlayback,
                onClick = {
                    val next = !followPlayback
                    followPlayback = next
                    onFollowPlaybackChanged(next)
                    if (next && activeIndex in segments.indices) {
                        scope.launch { listState.animateScrollToItem(activeIndex) }
                    }
                },
                label = {
                    Text(
                        text = "Seguir reprodução",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CleanPrimary.copy(alpha = 0.16f),
                    selectedLabelColor = CleanPrimary,
                    selectedLeadingIconColor = CleanPrimary
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("transcript_follow_toggle")
            )

            if (searchQuery.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (matchingIndices.isEmpty()) "0/0" else "${focusedMatchPos + 1}/${matchingIndices.size}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (matchingIndices.isEmpty()) CleanLiveRed else CleanPrimary,
                        modifier = Modifier.testTag("transcript_match_counter")
                    )
                    if (matchingIndices.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                followPlayback = false
                                val prev = if (focusedMatchPos - 1 < 0) matchingIndices.lastIndex else focusedMatchPos - 1
                                focusedMatchPos = prev
                                scope.launch { listState.animateScrollToItem(matchingIndices[prev]) }
                            },
                            modifier = Modifier.testTag("transcript_prev_match")
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Anterior", tint = CleanTextPrimary)
                        }
                        IconButton(
                            onClick = {
                                followPlayback = false
                                val next = (focusedMatchPos + 1) % matchingIndices.size
                                focusedMatchPos = next
                                scope.launch { listState.animateScrollToItem(matchingIndices[next]) }
                            },
                            modifier = Modifier.testTag("transcript_next_match")
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Seguinte", tint = CleanTextPrimary)
                        }
                    }
                }
            }
        }

        val focusedCueIdx = matchingIndices.getOrNull(focusedMatchPos)
        val matchSet = remember(matchingIndices) { matchingIndices.toHashSet() }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 300.dp)
                .nestedScroll(dragPauseConnection)
                .testTag("transcript_segments_list"),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(
                items = segments,
                key = { _, cue -> cue.index }
            ) { idx, cue ->
                TranscriptCueRow(
                    cue = cue,
                    isActive = idx == activeIndex,
                    isPast = activeIndex >= 0 && idx < activeIndex,
                    isMatch = searchQuery.isNotBlank() && idx in matchSet,
                    isFocusedMatch = searchQuery.isNotBlank() && idx == focusedCueIdx,
                    query = searchQuery,
                    onClick = { onSeekToMs(cue.startMs) },
                    onShareQuote = onShareQuote?.let { cb -> { cb(idx) } }
                )
            }
        }
    }
}

@Composable
private fun TranscriptCueRow(
    cue: TranscriptCue,
    isActive: Boolean,
    isPast: Boolean,
    isMatch: Boolean,
    isFocusedMatch: Boolean,
    query: String,
    onClick: () -> Unit,
    onShareQuote: (() -> Unit)? = null
) {
    val bgColor = when {
        isFocusedMatch -> CleanPrimary.copy(alpha = 0.22f)
        isActive -> CleanPrimary.copy(alpha = 0.13f)
        isMatch -> CleanPrimary.copy(alpha = 0.08f)
        else -> CleanBackground
    }
    val border = when {
        isFocusedMatch -> BorderStroke(1.2.dp, CleanPrimary)
        isActive -> BorderStroke(1.dp, CleanPrimary.copy(alpha = 0.55f))
        isMatch -> BorderStroke(0.75.dp, CleanPrimary.copy(alpha = 0.35f))
        else -> BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.25f))
    }
    val displayText = if (!cue.speaker.isNullOrBlank()) "${cue.speaker}: ${cue.text}" else cue.text
    val highlighted = remember(displayText, query) { buildQueryHighlight(displayText, query, CleanPrimary.copy(alpha = 0.28f)) }
    val textColor = when {
        isActive || isFocusedMatch || isMatch -> CleanTextPrimary
        isPast -> CleanTextPrimary.copy(alpha = 0.48f)
        else -> CleanTextPrimary.copy(alpha = 0.72f)
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bgColor,
        border = border,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag("transcript_segment_${cue.index}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isActive || isFocusedMatch) CleanPrimary else CleanSurface,
                border = if (isActive || isFocusedMatch) null else BorderStroke(0.5.dp, CleanTextSecondary.copy(alpha = 0.25f))
            ) {
                Text(
                    text = cue.timestampLabel,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isActive || isFocusedMatch) Color.White else CleanPrimary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
            Text(
                text = highlighted,
                style = MaterialTheme.typography.bodySmall,
                fontSize = if (isActive || isFocusedMatch) 14.sp else 13.sp,
                lineHeight = if (isActive || isFocusedMatch) 20.sp else 19.sp,
                fontWeight = if (isActive || isFocusedMatch) FontWeight.Bold else FontWeight.Normal,
                color = textColor,
                modifier = Modifier.weight(1f)
            )
            if (onShareQuote != null) {
                IconButton(
                    onClick = onShareQuote,
                    modifier = Modifier.size(48.dp).testTag("transcript_cue_quote_${cue.index}")
                ) {
                    Icon(
                        imageVector = Icons.Default.FormatQuote,
                        contentDescription = "Criar cartão de citação",
                        tint = if (isActive || isFocusedMatch) CleanPrimary else CleanTextSecondary.copy(alpha = 0.65f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private fun buildQueryHighlight(text: String, query: String, color: Color): AnnotatedString {
    val q = query.trim()
    if (q.isBlank()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        val lowerText = text.lowercase()
        val lowerQ = q.lowercase()
        var idx = 0
        while (idx < lowerText.length) {
            val found = lowerText.indexOf(lowerQ, idx)
            if (found < 0) break
            addStyle(SpanStyle(background = color, fontWeight = FontWeight.Bold), found, found + q.length)
            idx = found + q.length
        }
    }
}
