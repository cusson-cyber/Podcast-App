package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.database.TranscriptCue
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuoteCardEditorSheet(
    cues: List<TranscriptCue>,
    initialStartIndex: Int,
    episodeTitle: String,
    creatorName: String,
    artworkUrl: String?,
    accentColor: Color,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CleanSurface
    ) {
        QuoteCardEditorContent(
            cues = cues,
            initialStartIndex = initialStartIndex,
            episodeTitle = episodeTitle,
            creatorName = creatorName,
            artworkUrl = artworkUrl,
            accentColor = accentColor,
            onDismiss = onDismiss
        )
    }
}

@Composable
internal fun QuoteCardEditorContent(
    cues: List<TranscriptCue>,
    initialStartIndex: Int,
    episodeTitle: String,
    creatorName: String,
    artworkUrl: String?,
    accentColor: Color,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safeStart = initialStartIndex.coerceIn(0, (cues.size - 1).coerceAtLeast(0))

    var startIndex by remember(safeStart) { mutableIntStateOf(safeStart) }
    var segmentCount by remember(safeStart) { mutableIntStateOf(1) }
    var selectedFormat by remember { mutableStateOf(QuoteCardFormat.SQUARE) }
    var selectedTheme by remember { mutableStateOf(QuoteCardTheme.EDITORIAL_LIGHT) }
    var isSharing by remember { mutableStateOf(false) }

    val endIndex = (startIndex + segmentCount - 1).coerceAtMost((cues.size - 1).coerceAtLeast(0))
    val selectedCues = if (cues.isNotEmpty()) cues.subList(startIndex, endIndex + 1) else emptyList()
    val quoteText = selectedCues.joinToString(" ") { it.text.trim() }.trim()
    val speaker = selectedCues.firstOrNull()?.speaker
    val timestampLabel = selectedCues.firstOrNull()?.timestampLabel.orEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .testTag("quote_card_editor_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Cartão de Citação",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary
                )
                Text(
                    text = "Gerado localmente · sem IA",
                    fontSize = 11.sp,
                    color = CleanTextSecondary
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("quote_card_close_btn")
            ) {
                Icon(Icons.Default.Close, contentDescription = "Fechar editor de citação", tint = CleanTextSecondary)
            }
        }

        // Live preview card
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            QuoteCardPreview(
                quoteText = quoteText.ifBlank { "Selecione um trecho da transcrição." },
                speaker = speaker,
                timestampLabel = timestampLabel,
                episodeTitle = episodeTitle,
                creatorName = creatorName,
                artworkUrl = artworkUrl,
                format = selectedFormat,
                theme = selectedTheme,
                accentColor = accentColor,
                modifier = Modifier
                    .widthIn(max = if (selectedFormat == QuoteCardFormat.STORY) 210.dp else 290.dp)
                    .fillMaxWidth()
                    .testTag("quote_card_preview")
            )
        }

        // Segment count adjustment (1..3 cues)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Trechos incluídos ($segmentCount)",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = CleanTextPrimary
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = { if (segmentCount > 1) segmentCount-- },
                    enabled = segmentCount > 1,
                    modifier = Modifier.testTag("quote_card_segments_minus")
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Menos trechos", tint = CleanTextPrimary)
                }
                Text(
                    text = "$segmentCount/3",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = CleanPrimary
                )
                IconButton(
                    onClick = {
                        val maxAvailable = (cues.size - startIndex).coerceAtMost(3)
                        if (segmentCount < maxAvailable) segmentCount++
                    },
                    enabled = startIndex + segmentCount < cues.size && segmentCount < 3,
                    modifier = Modifier.testTag("quote_card_segments_plus")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Mais trechos", tint = CleanTextPrimary)
                }
            }
        }

        // Format selector
        Text("Formato", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CleanTextPrimary)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuoteCardFormat.entries.forEach { format ->
                FilterChip(
                    selected = selectedFormat == format,
                    onClick = { selectedFormat = format },
                    label = { Text(format.labelPt, fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("quote_card_format_${format.name.lowercase()}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CleanPrimary.copy(alpha = 0.16f),
                        selectedLabelColor = CleanPrimary
                    )
                )
            }
        }

        // Theme selector
        Text("Tema", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CleanTextPrimary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuoteCardTheme.entries.forEach { theme ->
                FilterChip(
                    selected = selectedTheme == theme,
                    onClick = { selectedTheme = theme },
                    label = { Text(theme.labelPt, fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("quote_card_theme_${theme.name.lowercase()}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CleanPrimary.copy(alpha = 0.16f),
                        selectedLabelColor = CleanPrimary
                    )
                )
            }
        }

        // Action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val formatted = "\"$quoteText\" — ${creatorName.ifBlank { episodeTitle }}"
                    clipboard.setPrimaryClip(ClipData.newPlainText("Citação Lydra", formatted))
                    Toast.makeText(context, "Citação copiada!", Toast.LENGTH_SHORT).show()
                },
                border = BorderStroke(1.dp, CleanOutline),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("quote_card_copy_btn")
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copiar texto", color = CleanTextPrimary, maxLines = 1)
            }

            Button(
                enabled = !isSharing && quoteText.isNotBlank(),
                onClick = {
                    isSharing = true
                    val payload = QuoteCardPayload(
                        quoteText = quoteText,
                        speaker = speaker,
                        timestampLabel = timestampLabel,
                        episodeTitle = episodeTitle,
                        creatorName = creatorName,
                        artworkUrl = artworkUrl,
                        format = selectedFormat,
                        theme = selectedTheme,
                        fallbackAccentArgb = accentColor.toArgb()
                    )
                    scope.launch {
                        val result = QuoteCardRenderer.saveAndSharePng(context, payload)
                        isSharing = false
                        if (result.isFailure) {
                            Toast.makeText(context, "Não foi possível gerar a imagem", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = CleanPrimary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("quote_card_share_btn")
            ) {
                if (isSharing) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Partilhar imagem", fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun QuoteCardPreview(
    quoteText: String,
    speaker: String?,
    timestampLabel: String,
    episodeTitle: String,
    creatorName: String,
    artworkUrl: String?,
    format: QuoteCardFormat,
    theme: QuoteCardTheme,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val bgBrush = when (theme) {
        QuoteCardTheme.EDITORIAL_LIGHT -> Brush.linearGradient(listOf(Color(0xFFFAF6F1), Color(0xFFEFE7DD)))
        QuoteCardTheme.NIGHT_DARK -> Brush.linearGradient(listOf(Color(0xFF141519), Color(0xFF23262E)))
        QuoteCardTheme.COVER_ACCENT -> Brush.linearGradient(listOf(accentColor.copy(alpha = 0.85f), Color(0xFF101218)))
    }
    val cardColor = when (theme) {
        QuoteCardTheme.EDITORIAL_LIGHT -> Color.White.copy(alpha = 0.92f)
        QuoteCardTheme.NIGHT_DARK -> Color(0xFF1D1F26).copy(alpha = 0.90f)
        QuoteCardTheme.COVER_ACCENT -> Color.White.copy(alpha = 0.16f)
    }
    val textPrimary = if (theme == QuoteCardTheme.EDITORIAL_LIGHT) Color(0xFF1D1A16) else Color.White
    val textSecondary = if (theme == QuoteCardTheme.EDITORIAL_LIGHT) Color(0xFF5C5349) else Color(0xFFD9DCE6)

    Box(
        modifier = modifier
            .aspectRatio(format.aspectRatio)
            .clip(RoundedCornerShape(18.dp))
            .background(bgBrush)
            .padding(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(cardColor)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("“", fontSize = 26.sp, fontWeight = FontWeight.Black, fontFamily = FontFamily.Serif, color = accentColor)
                val badge = listOfNotNull(speaker?.takeIf { it.isNotBlank() }, timestampLabel.takeIf { it.isNotBlank() }).joinToString(" · ")
                if (badge.isNotBlank()) {
                    Text(badge, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = accentColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Text(
                text = quoteText,
                fontSize = if (format == QuoteCardFormat.STORY) 13.sp else 12.sp,
                lineHeight = if (format == QuoteCardFormat.STORY) 19.sp else 17.sp,
                fontFamily = FontFamily.Serif,
                color = textPrimary,
                maxLines = if (format == QuoteCardFormat.SQUARE) 5 else 8,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = creatorName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor.copy(alpha = 0.25f))
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(episodeTitle.ifBlank { "Episódio" }, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(creatorName.ifBlank { "Podcast" }, fontSize = 9.sp, color = textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text("LYDRA", fontSize = 8.sp, fontWeight = FontWeight.Black, color = accentColor)
            }
        }
    }
}
