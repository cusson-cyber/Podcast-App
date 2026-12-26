package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.example.data.database.Bookmark
import com.example.data.database.BookmarkHelper
import com.example.ui.theme.*

@Composable
fun BookmarkEditorDialog(
    initialTimestampMs: Long,
    maxDurationMs: Long = 0L,
    initialNote: String = "",
    episodeTitle: String,
    isEditing: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (timestampMs: Long, note: String) -> Unit
) {
    var timestampMs by remember(initialTimestampMs) { mutableLongStateOf(initialTimestampMs.coerceAtLeast(0L)) }
    var noteText by remember(initialNote) { mutableStateOf(initialNote) }

    val maxAllowed = if (maxDurationMs > 0L) maxDurationMs else Long.MAX_VALUE

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditing) "Editar Nota do Marcador" else "Guardar Marcador",
                fontWeight = FontWeight.Bold,
                color = CleanTextPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (episodeTitle.isNotBlank()) {
                    Text(
                        text = episodeTitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = CleanTextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CleanPrimary.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, CleanPrimary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (!isEditing) {
                            TextButton(
                                onClick = { timestampMs = (timestampMs - 10_000L).coerceAtLeast(0L) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("bookmark_minus_10s_button")
                            ) {
                                Text("-10s", fontWeight = FontWeight.Bold, color = CleanPrimary)
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bookmark,
                                contentDescription = null,
                                tint = CleanPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = BookmarkHelper.formatTimestamp(timestampMs),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Black,
                                color = CleanPrimary
                            )
                        }

                        if (!isEditing) {
                            TextButton(
                                onClick = { timestampMs = (timestampMs + 10_000L).coerceAtMost(maxAllowed) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("bookmark_plus_10s_button")
                            ) {
                                Text("+10s", fontWeight = FontWeight.Bold, color = CleanPrimary)
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }
                }

                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("Nota pessoal ou citação") },
                    placeholder = { Text("Ex.: Ideia principal, citação ou reflexão...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bookmark_note_input"),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(timestampMs, noteText) },
                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("bookmark_save_button")
            ) {
                Text("Guardar", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancelar", color = CleanTextSecondary)
            }
        },
        containerColor = CleanSurface,
        shape = RoundedCornerShape(20.dp)
    )
}

@Composable
fun BookmarkItemCard(
    bookmark: Bookmark,
    showEpisodeHeader: Boolean,
    onPlayAtBookmark: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val noteDisplay = BookmarkHelper.effectiveNote(bookmark)
    val timeLabel = BookmarkHelper.formatTimestamp(bookmark.timestampMs)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CleanSurface,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.16f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (showEpisodeHeader && (bookmark.episodeTitle.isNotBlank() || bookmark.creatorName.isNotBlank())) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (bookmark.creatorAvatar.isNotBlank()) {
                        PodcastCoverImage(
                            imageUrl = bookmark.creatorAvatar,
                            contentDescription = bookmark.episodeTitle,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp)),
                            contentScale = ContentScale.Crop,
                            fallbackTitle = bookmark.creatorName
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = bookmark.episodeTitle.ifBlank { "Episódio" },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = CleanTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (bookmark.creatorName.isNotBlank()) {
                            Text(
                                text = bookmark.creatorName,
                                fontSize = 11.sp,
                                color = CleanTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CleanPrimary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CleanPrimary.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onPlayAtBookmark() }
                        .testTag("bookmark_play_button_${BookmarkHelper.stableKey(bookmark)}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = "Ouvir a partir de $timeLabel",
                            tint = CleanPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = timeLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Black,
                            color = CleanPrimary
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Editar nota",
                            tint = CleanTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onShare,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Partilhar marcador",
                            tint = CleanPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Eliminar marcador",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (noteDisplay.isNotBlank()) {
                Text(
                    text = noteDisplay,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = CleanTextPrimary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeBookmarksSheet(
    episodeTitle: String,
    bookmarks: List<Bookmark>,
    currentPositionMs: Long,
    onDismiss: () -> Unit,
    onAddCurrentMoment: () -> Unit,
    onPlayAtBookmark: (Bookmark) -> Unit,
    onEditBookmark: (Bookmark) -> Unit,
    onShareBookmark: (Bookmark) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CleanSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Marcadores & Notas",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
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
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Fechar", tint = CleanTextSecondary)
                }
            }

            Button(
                onClick = onAddCurrentMoment,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("bookmark_add_current_moment_button")
            ) {
                Icon(Icons.Filled.BookmarkAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Guardar momento (${BookmarkHelper.formatTimestamp(currentPositionMs)})",
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }

            if (bookmarks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.BookmarkBorder,
                            contentDescription = null,
                            tint = CleanTextSecondary.copy(alpha = 0.5f),
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            text = "Ainda não guardou momentos neste episódio.",
                            fontSize = 13.sp,
                            color = CleanTextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(bookmarks, key = { BookmarkHelper.stableKey(it) }) { bookmark ->
                        BookmarkItemCard(
                            bookmark = bookmark,
                            showEpisodeHeader = false,
                            onPlayAtBookmark = { onPlayAtBookmark(bookmark) },
                            onEdit = { onEditBookmark(bookmark) },
                            onShare = { onShareBookmark(bookmark) },
                            onDelete = { onDeleteBookmark(bookmark) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllBookmarksSheet(
    bookmarks: List<Bookmark>,
    onDismiss: () -> Unit,
    onPlayAtBookmark: (Bookmark) -> Unit,
    onEditBookmark: (Bookmark) -> Unit,
    onShareBookmark: (Bookmark) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CleanSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Todos os Marcadores (${bookmarks.size})",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Fechar", tint = CleanTextSecondary)
                }
            }

            if (bookmarks.isEmpty()) {
                Text(
                    text = "Guarde momentos e notas enquanto ouve os seus episódios favoritos.",
                    fontSize = 13.sp,
                    color = CleanTextSecondary,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(bookmarks, key = { BookmarkHelper.stableKey(it) }) { bookmark ->
                        BookmarkItemCard(
                            bookmark = bookmark,
                            showEpisodeHeader = true,
                            onPlayAtBookmark = { onPlayAtBookmark(bookmark) },
                            onEdit = { onEditBookmark(bookmark) },
                            onShare = { onShareBookmark(bookmark) },
                            onDelete = { onDeleteBookmark(bookmark) }
                        )
                    }
                }
            }
        }
    }
}
