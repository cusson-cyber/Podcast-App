package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import kotlinx.coroutines.launch

data class TranscriptSegment(
    val timestampLabel: String,
    val timeMs: Int,
    val text: String
)

internal object TranscriptParser {
    private val lineTimestampRegex = Regex("""^\[(?:(\d{1,2}):)?(\d{1,2}):(\d{2})]\s*(.*)$""")

    fun parseSegments(rawTranscript: String): List<TranscriptSegment> {
        val segments = mutableListOf<TranscriptSegment>()
        val lines = rawTranscript.lines()
        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) continue
            val match = lineTimestampRegex.matchEntire(trimmed)
            if (match != null) {
                val hours = match.groupValues[1].toIntOrNull() ?: 0
                val minutes = match.groupValues[2].toIntOrNull() ?: 0
                val seconds = match.groupValues[3].toIntOrNull() ?: 0
                val body = match.groupValues[4].trim()
                if (body.isNotEmpty()) {
                    val totalSeconds = hours * 3600 + minutes * 60 + seconds
                    val label = if (hours > 0) {
                        "%02d:%02d:%02d".format(hours, minutes, seconds)
                    } else {
                        "%02d:%02d".format(minutes, seconds)
                    }
                    segments.add(
                        TranscriptSegment(
                            timestampLabel = label,
                            timeMs = totalSeconds * 1000,
                            text = body
                        )
                    )
                }
            } else if (segments.isNotEmpty()) {
                val last = segments.removeAt(segments.lastIndex)
                segments.add(last.copy(text = "${last.text} $trimmed"))
            }
        }
        return segments
    }

    fun findMatchingSegmentIndices(
        segments: List<TranscriptSegment>,
        query: String
    ): List<Int> {
        val q = query.trim()
        if (q.isBlank()) return emptyList()
        return segments.mapIndexedNotNull { idx, seg ->
            if (seg.text.contains(q, ignoreCase = true) ||
                seg.timestampLabel.contains(q, ignoreCase = true)
            ) {
                idx
            } else {
                null
            }
        }
    }
}

private fun buildHighlightedTranscriptText(
    text: String,
    query: String,
    highlightColor: Color
): AnnotatedString {
    val cleanQuery = query.trim()
    if (cleanQuery.isBlank()) return AnnotatedString(text)

    return buildAnnotatedString {
        append(text)
        val lowerText = text.lowercase()
        val lowerQuery = cleanQuery.lowercase()
        var startIndex = 0
        while (startIndex < lowerText.length) {
            val matchIdx = lowerText.indexOf(lowerQuery, startIndex)
            if (matchIdx == -1) break
            addStyle(
                style = SpanStyle(
                    background = highlightColor,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary
                ),
                start = matchIdx,
                end = matchIdx + cleanQuery.length
            )
            startIndex = matchIdx + cleanQuery.length
        }
    }
}

@Composable
fun LiveApplePodcastTranscriptView(
    rawTranscript: String,
    playbackProgress: Float,
    onSeekToMs: (Int) -> Unit,
    modifier: Modifier = Modifier,
    episodeDurationMs: Long = 0L
) {
    val segments = remember(rawTranscript) { TranscriptParser.parseSegments(rawTranscript) }
    var searchQuery by remember { mutableStateOf("") }
    var followPlayback by remember { mutableStateOf(true) }
    var focusedMatchPosition by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    val matchingIndices = remember(segments, searchQuery) {
        TranscriptParser.findMatchingSegmentIndices(segments, searchQuery)
    }

    LaunchedEffect(searchQuery, matchingIndices.size) {
        focusedMatchPosition = 0
        if (searchQuery.isNotBlank() && matchingIndices.isNotEmpty()) {
            followPlayback = false
            listState.animateScrollToItem(matchingIndices.first())
        }
    }

    if (segments.isEmpty()) {
        val paragraphs = remember(rawTranscript, searchQuery) {
            val all = rawTranscript.split("\n\n").map { it.trim() }.filter { it.isNotBlank() }
            if (searchQuery.isBlank()) all
            else all.filter { it.contains(searchQuery.trim(), ignoreCase = true) }
        }
        Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Pesquisar na transcrição...", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Limpar pesquisa", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("transcript_search_input")
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 280.dp)
                    .testTag("transcript_plain_view"),
                color = CleanBackground,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.25f))
            ) {
                if (paragraphs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Nenhum trecho encontrado para \"$searchQuery\".",
                            style = MaterialTheme.typography.bodySmall,
                            color = CleanTextSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(paragraphs) { _, paragraph ->
                            Text(
                                text = buildHighlightedTranscriptText(
                                    text = paragraph,
                                    query = searchQuery,
                                    highlightColor = CleanPrimary.copy(alpha = 0.28f)
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = CleanTextPrimary,
                                lineHeight = 20.sp
                            )
                        }
                    }
                }
            }
        }
        return
    }

    val currentPosMs = remember(playbackProgress, episodeDurationMs) {
        if (episodeDurationMs > 0L) (playbackProgress * episodeDurationMs).toLong() else -1L
    }
    val activeIndex = remember(segments, currentPosMs) {
        if (currentPosMs < 0L) -1
        else segments.indexOfLast { it.timeMs <= currentPosMs }
    }

    LaunchedEffect(activeIndex, followPlayback) {
        if (followPlayback && activeIndex >= 0 && activeIndex < segments.size) {
            listState.animateScrollToItem(activeIndex)
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Search Bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = {
                searchQuery = it
                if (it.isBlank()) followPlayback = true
            },
            placeholder = { Text("Pesquisar palavra ou frase...", fontSize = 12.sp) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = "Pesquisar",
                    tint = CleanPrimary,
                    modifier = Modifier.size(18.dp)
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            searchQuery = ""
                            followPlayback = true
                        },
                        modifier = Modifier.testTag("transcript_search_clear")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Limpar pesquisa",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    if (matchingIndices.isNotEmpty()) {
                        val nextPos = (focusedMatchPosition + 1) % matchingIndices.size
                        focusedMatchPosition = nextPos
                        scope.launch { listState.animateScrollToItem(matchingIndices[nextPos]) }
                    }
                }
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("transcript_search_input")
        )

        // Match navigation & live-sync toolbar
        if (searchQuery.isNotBlank() || !followPlayback) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (searchQuery.isNotBlank()) {
                    val matchSummary = if (matchingIndices.isEmpty()) {
                        "0 resultados"
                    } else {
                        "${focusedMatchPosition + 1} de ${matchingIndices.size}"
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = matchSummary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (matchingIndices.isEmpty()) CleanLiveRed else CleanPrimary,
                            modifier = Modifier.testTag("transcript_match_counter")
                        )
                        if (matchingIndices.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    followPlayback = false
                                    val prev = if (focusedMatchPosition - 1 < 0) matchingIndices.lastIndex else focusedMatchPosition - 1
                                    focusedMatchPosition = prev
                                    scope.launch { listState.animateScrollToItem(matchingIndices[prev]) }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("transcript_prev_match")
                            ) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Anterior", tint = CleanTextPrimary)
                            }
                            IconButton(
                                onClick = {
                                    followPlayback = false
                                    val next = (focusedMatchPosition + 1) % matchingIndices.size
                                    focusedMatchPosition = next
                                    scope.launch { listState.animateScrollToItem(matchingIndices[next]) }
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("transcript_next_match")
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Seguinte", tint = CleanTextPrimary)
                            }
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.width(4.dp))
                }

                if (activeIndex >= 0) {
                    TextButton(
                        onClick = {
                            followPlayback = true
                            scope.launch { listState.animateScrollToItem(activeIndex) }
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Atual", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        val focusedSegmentIndex = matchingIndices.getOrNull(focusedMatchPosition)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 280.dp)
                .testTag("transcript_segments_list"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(segments) { index, segment ->
                val isActive = index == activeIndex
                val isMatch = searchQuery.isNotBlank() && index in matchingIndices
                val isFocusedMatch = searchQuery.isNotBlank() && index == focusedSegmentIndex

                val containerColor = when {
                    isFocusedMatch -> CleanPrimary.copy(alpha = 0.22f)
                    isActive -> CleanPrimary.copy(alpha = 0.14f)
                    isMatch -> CleanPrimary.copy(alpha = 0.08f)
                    else -> CleanBackground
                }
                val borderStroke = when {
                    isFocusedMatch -> BorderStroke(1.5.dp, CleanPrimary)
                    isActive -> BorderStroke(1.dp, CleanPrimary.copy(alpha = 0.55f))
                    isMatch -> BorderStroke(0.75.dp, CleanPrimary.copy(alpha = 0.35f))
                    else -> BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.2f))
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSeekToMs(segment.timeMs) }
                        .testTag("transcript_segment_$index"),
                    color = containerColor,
                    shape = RoundedCornerShape(12.dp),
                    border = borderStroke
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = if (isActive || isFocusedMatch) CleanPrimary else CleanSurface,
                            shape = RoundedCornerShape(8.dp),
                            border = if (isActive || isFocusedMatch) null else BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.3f))
                        ) {
                            Text(
                                text = segment.timestampLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isActive || isFocusedMatch) Color.White else CleanPrimary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = buildHighlightedTranscriptText(
                                text = segment.text,
                                query = searchQuery,
                                highlightColor = CleanPrimary.copy(alpha = 0.30f)
                            ),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            fontWeight = if (isActive || isFocusedMatch) FontWeight.SemiBold else FontWeight.Normal,
                            color = CleanTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
