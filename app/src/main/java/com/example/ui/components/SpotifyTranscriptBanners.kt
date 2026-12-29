package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.AiLoadStatus
import com.example.data.database.EpisodeTranscript
import com.example.data.database.TranscriptSource
import com.example.data.rss.TranscriptProgress
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

internal fun transcriptSourceBadgeLabel(transcript: EpisodeTranscript): String = when (transcript.source) {
    TranscriptSource.AUTHOR_RSS -> "RSS"
    TranscriptSource.AI_STREAMING, TranscriptSource.AI_GENERATED -> "IA (BYOK)"
    TranscriptSource.CACHED -> "Guardada"
}

internal fun transcriptEmptyStateMessage(
    transcriptError: String?,
    hasRssTranscript: Boolean
): String = transcriptError ?: if (hasRssTranscript) {
    "Transcrição disponível no feed RSS (custo zero)."
} else {
    "Este episódio não inclui transcrição no feed RSS."
}

internal fun transcriptPrimaryButtonLabel(
    transcriptError: String?,
    hasRssTranscript: Boolean
): String = when {
    !transcriptError.isNullOrBlank() -> "Tentar Novamente"
    hasRssTranscript -> "Carregar transcrição RSS"
    else -> "Gerar transcrição (usa a tua chave de IA)"
}

@Composable
internal fun TranscriptLinearProgressBanner(
    progress: TranscriptProgress?,
    hasRssTranscript: Boolean,
    hasPartialCues: Boolean,
    status: AiLoadStatus,
    accentColor: Color = CleanPrimary,
    onCancel: (() -> Unit)? = null,
    labelTestTag: String = "spotify_transcript_progress_label",
    cancelTestTag: String = "spotify_transcript_cancel_btn",
    modifier: Modifier = Modifier
) {
    val isPartialStreaming = hasPartialCues || status == AiLoadStatus.PARTIAL
    val message = when {
        isPartialStreaming && progress != null ->
            "A transcrever minutos seguintes... · ${progress.statusLabel}"
        isPartialStreaming ->
            "A transcrever minutos seguintes..."
        progress != null ->
            "A transcrever minutos seguintes... · ${progress.statusLabel}"
        hasRssTranscript ->
            "A transferir transcrição do criador..."
        else ->
            "A preparar transcrição do episódio..."
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (progress != null && progress.totalChunks > 1) {
            LinearProgressIndicator(
                progress = { progress.fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = accentColor,
                trackColor = CleanTextSecondary.copy(alpha = 0.2f)
            )
        } else {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
                color = accentColor,
                trackColor = CleanTextSecondary.copy(alpha = 0.2f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = CleanTextSecondary,
                modifier = Modifier
                    .weight(1f)
                    .testTag(labelTestTag)
            )
            if (onCancel != null) {
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag(cancelTestTag)
                ) {
                    Text(
                        text = "Cancelar",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentColor
                    )
                }
            }
        }
    }
}

@Composable
internal fun TranscriptDataSaverGuardBanner(
    accentColor: Color = CleanPrimary,
    onConfirmMetered: () -> Unit,
    onDismissMetered: () -> Unit,
    confirmTag: String = "spotify_transcript_bypass_datasaver_btn",
    dismissTag: String = "spotify_transcript_dismiss_datasaver_btn",
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = CleanSurface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("transcript_datasaver_guard_banner")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DataSaverOn,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Poupança de dados ou rede móvel ativa",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary
                )
            }
            Text(
                text = "Este episódio não tem transcrição do criador. Transcrever por IA transfere segmentos de áudio pela rede atual.",
                fontSize = 12.sp,
                lineHeight = 17.sp,
                color = CleanTextSecondary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDismissMetered,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(dismissTag)
                ) {
                    Text("Aguardar Wi-Fi", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = CleanTextPrimary)
                }
                Button(
                    onClick = onConfirmMetered,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(confirmTag)
                ) {
                    Text("Continuar assim", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
