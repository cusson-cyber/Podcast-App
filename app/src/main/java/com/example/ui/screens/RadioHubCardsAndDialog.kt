package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import coil.compose.AsyncImage
import com.example.data.database.RadioStationEntity
import com.example.ui.theme.*

@Composable
internal fun ModernRadioGridCard(
    radio: RadioStationEntity,
    isActive: Boolean,
    isPlaying: Boolean,
    onDetails: () -> Unit,
    onPlayToggle: () -> Unit,
    onToggleSubscribe: () -> Unit
) {
    val isRadioPlaying = isActive && isPlaying
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onDetails)
            .testTag("radio_grid_card_${radio.id}"),
        shape = RoundedCornerShape(16.dp),
        color = CleanSurface,
        border = BorderStroke(
            width = if (isActive) 1.dp else 0.5.dp,
            color = if (isActive) CleanPrimary else CleanOutline.copy(alpha = 0.25f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.45f)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CleanBackground)
                    .border(0.5.dp, CleanOutline.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
            ) {
                AsyncImage(
                    model = radio.imageUrl,
                    contentDescription = radio.name,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                if (isRadioPlaying) {
                    RadioOnAirBadge(
                        label = "NO AR",
                        color = CleanPrimary,
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CleanSurface.copy(alpha = 0.9f),
                        border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.25f)),
                        modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                    ) {
                        Text(
                            text = radio.region.uppercase(),
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            color = CleanTextPrimary,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = radio.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = if (isActive) CleanPrimary else CleanTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${radio.region} · ${radio.category}",
                    fontSize = 10.sp,
                    color = CleanTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onToggleSubscribe,
                    modifier = Modifier.size(48.dp).testTag("radio_fav_btn_${radio.id}")
                ) {
                    Icon(
                        imageVector = if (radio.isSubscribed) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (radio.isSubscribed) "Remover dos favoritos" else "Guardar rádio",
                        tint = if (radio.isSubscribed) CleanPrimary else CleanTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onPlayToggle,
                    modifier = Modifier.size(48.dp).testTag("radio_play_btn_${radio.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isRadioPlaying) CleanPrimary else CleanBackground)
                            .border(
                                width = 0.5.dp,
                                color = if (isRadioPlaying) CleanPrimary else CleanOutline.copy(alpha = 0.35f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isRadioPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isRadioPlaying) "Pausar ${radio.name}" else "Ouvir ${radio.name}",
                            tint = if (isRadioPlaying) Color.White else CleanTextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ModernRadioListRow(
    radio: RadioStationEntity,
    isActive: Boolean,
    isPlaying: Boolean,
    onDetails: () -> Unit,
    onPlayToggle: () -> Unit,
    onToggleSubscribe: () -> Unit
) {
    val isRadioPlaying = isActive && isPlaying
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onDetails)
            .testTag("radio_list_row_${radio.id}"),
        shape = RoundedCornerShape(14.dp),
        color = CleanSurface,
        border = BorderStroke(
            width = if (isActive) 1.dp else 0.5.dp,
            color = if (isActive) CleanPrimary else CleanOutline.copy(alpha = 0.25f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(modifier = Modifier.size(48.dp)) {
                AsyncImage(
                    model = radio.imageUrl,
                    contentDescription = radio.name,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp))
                        .border(0.5.dp, CleanOutline.copy(alpha = 0.2f), RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop
                )
                if (isRadioPlaying) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(CleanPrimary)
                            .border(1.dp, CleanSurface, CircleShape)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = radio.name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = if (isActive) CleanPrimary else CleanTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${radio.region} · ${radio.category}",
                    fontSize = 11.sp,
                    color = CleanTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onToggleSubscribe,
                modifier = Modifier.size(48.dp).testTag("radio_list_fav_btn_${radio.id}")
            ) {
                Icon(
                    imageVector = if (radio.isSubscribed) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    contentDescription = if (radio.isSubscribed) "Remover dos favoritos" else "Guardar rádio",
                    tint = if (radio.isSubscribed) CleanPrimary else CleanTextSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(
                onClick = onPlayToggle,
                modifier = Modifier.size(48.dp).testTag("radio_list_play_btn_${radio.id}")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isRadioPlaying) CleanPrimary else CleanBackground)
                        .border(
                            width = 0.5.dp,
                            color = if (isRadioPlaying) CleanPrimary else CleanOutline.copy(alpha = 0.35f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isRadioPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isRadioPlaying) "Pausar ${radio.name}" else "Ouvir ${radio.name}",
                        tint = if (isRadioPlaying) Color.White else CleanTextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

internal fun isValidRadioStreamUrl(raw: String): Boolean {
    val trimmed = raw.trim()
    return trimmed.startsWith("http://", ignoreCase = true) ||
        trimmed.startsWith("https://", ignoreCase = true)
}

@Composable
internal fun AddCustomRadioDialogForm(
    name: String,
    streamUrl: String,
    onNameChange: (String) -> Unit,
    onStreamUrlChange: (String) -> Unit
) {
    val trimmedUrl = streamUrl.trim()
    val isUrlValid = isValidRadioStreamUrl(trimmedUrl)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = "Adicione um link direto de streaming (.mp3, .aac ou .m3u8).",
            fontSize = 12.sp,
            color = CleanTextSecondary
        )
        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text("Nome da estação") },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("custom_radio_name_input")
        )
        OutlinedTextField(
            value = streamUrl,
            onValueChange = onStreamUrlChange,
            label = { Text("URL do stream") },
            placeholder = { Text("https://...") },
            singleLine = true,
            isError = trimmedUrl.isNotEmpty() && !isUrlValid,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("custom_radio_url_input")
        )
    }
}

@Composable
internal fun AddCustomRadioDialog(
    onConfirm: (name: String, streamUrl: String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var streamUrl by remember { mutableStateOf("") }
    val trimmedUrl = streamUrl.trim()
    val canSave = name.trim().isNotBlank() && isValidRadioStreamUrl(trimmedUrl)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CleanSurface,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "Adicionar Rádio",
                fontWeight = FontWeight.Black,
                color = CleanTextPrimary
            )
        },
        text = {
            AddCustomRadioDialogForm(
                name = name,
                streamUrl = streamUrl,
                onNameChange = { name = it },
                onStreamUrlChange = { streamUrl = it }
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim(), trimmedUrl) },
                enabled = canSave,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                modifier = Modifier.heightIn(min = 48.dp).testTag("custom_radio_save_button")
            ) {
                Text("Adicionar", fontWeight = FontWeight.Bold, color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancelar", color = CleanTextSecondary)
            }
        }
    )
}
