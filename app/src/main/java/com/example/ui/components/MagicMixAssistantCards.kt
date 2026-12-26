package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanPurpleContainer
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialAI
import com.example.ui.theme.IndustrialPlay

@Composable
internal fun AssistantStructuredAnswerCard(
    answer: String,
    onCopyAnswer: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CleanBackground,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.16f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("assistant_structured_answer_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CleanPurpleContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = IndustrialAI, modifier = Modifier.size(14.dp))
                        Text("Curadoria Gemini + Apple", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = IndustrialAI)
                    }
                }
                IconButton(onClick = onCopyAnswer, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copiar resposta", tint = CleanPrimary, modifier = Modifier.size(18.dp))
                }
            }

            val lines = answer.lines().map { it.trim() }.filter { it.isNotBlank() }
            lines.forEach { line ->
                val isBullet = line.startsWith("-") || line.startsWith("•") || line.startsWith("*")
                if (isBullet) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 7.dp)
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(CleanPrimary)
                        )
                        Text(
                            text = line.removePrefix("-").removePrefix("•").removePrefix("*").trim(),
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = CleanTextPrimary
                        )
                    }
                } else {
                    Text(
                        text = line,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = CleanTextPrimary
                    )
                }
            }
        }
    }
}

@Composable
internal fun AssistantPlaylistBuilderCard(
    suggestedTitle: String,
    episodes: List<PodcastEpisode>,
    savedPlaylistTitle: String?,
    savedPlaylistEpisodes: List<PodcastEpisode>?,
    onSavePlaylist: (String, List<PodcastEpisode>) -> Unit,
    onPlaySavedPlaylist: (List<PodcastEpisode>) -> Unit
) {
    val resultSignature = remember(suggestedTitle, episodes) {
        suggestedTitle + "|" + episodes.joinToString(",") { it.id }
    }
    var editableTitle by remember(resultSignature) {
        mutableStateOf(suggestedTitle.ifBlank { "Seleção Gemini" })
    }
    var selectedIds by remember(resultSignature) {
        mutableStateOf(episodes.map { it.id }.toSet())
    }
    val chosenEpisodes = episodes.filter { it.id in selectedIds }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CleanPurpleContainer,
        border = BorderStroke(1.dp, IndustrialAI.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("assistant_playlist_builder_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Criar Playlist com Resultados",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = CleanTextPrimary
                )
                TextButton(
                    onClick = {
                        selectedIds = if (selectedIds.size == episodes.size) {
                            emptySet()
                        } else {
                            episodes.map { it.id }.toSet()
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (selectedIds.size == episodes.size) "Limpar" else "Todos",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = IndustrialAI
                    )
                }
            }

            OutlinedTextField(
                value = editableTitle,
                onValueChange = { editableTitle = it },
                label = { Text("Nome da playlist") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("assistant_playlist_title_input")
            )

            episodes.take(6).forEach { ep ->
                val checked = ep.id in selectedIds
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(CleanSurface.copy(alpha = 0.72f))
                        .clickable {
                            selectedIds = if (checked) selectedIds - ep.id else selectedIds + ep.id
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { isChecked ->
                            selectedIds = if (isChecked) selectedIds + ep.id else selectedIds - ep.id
                        },
                        colors = CheckboxDefaults.colors(checkedColor = IndustrialAI)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ep.title,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CleanTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${ep.creatorName} · ${ep.fullDuration}",
                            fontSize = 10.sp,
                            color = CleanTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Button(
                onClick = {
                    onSavePlaylist(editableTitle.ifBlank { "Seleção Gemini" }, chosenEpisodes)
                },
                enabled = chosenEpisodes.isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("assistant_save_magic_mix_button"),
                colors = ButtonDefaults.buttonColors(containerColor = IndustrialAI),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Criar Playlist (${chosenEpisodes.size} ep.)",
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }

            if (!savedPlaylistEpisodes.isNullOrEmpty() && !savedPlaylistTitle.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = IndustrialPlay.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, IndustrialPlay.copy(alpha = 0.35f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = IndustrialPlay, modifier = Modifier.size(18.dp))
                            Text(
                                text = "\"$savedPlaylistTitle\" guardada!",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = IndustrialPlay,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = { onPlaySavedPlaylist(savedPlaylistEpisodes) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = IndustrialPlay),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Ouvir", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}
