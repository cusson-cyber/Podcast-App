package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.api.EpisodeQaAndChaptersAiHelper
import com.example.data.database.EpisodeQaMessage
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*

private val defaultEpisodeQaPrompts = listOf(
    "Qual é a ideia central deste episódio?",
    "Resume em 3 pontos práticos",
    "Quais as conclusões principais?",
    "Em que momento falam do tema principal?"
)

@Composable
fun EpisodeQaInlineCard(
    episode: PodcastEpisode,
    messages: List<EpisodeQaMessage>,
    streamingReply: String?,
    isLoading: Boolean,
    errorMessage: String?,
    hasAiReady: Boolean,
    onAskQuestion: (String) -> Unit,
    onSeekToTimestampMs: (Long) -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draftQuestion by remember(episode.id) { mutableStateOf("") }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = CleanSurface,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.16f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("episode_detail_qa_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            EpisodeQaHeaderRow(
                hasMessages = messages.isNotEmpty(),
                hasAiReady = hasAiReady,
                onClearHistory = onClearHistory
            )

            EpisodeQaPromptChips(
                enabled = !isLoading,
                onSelectPrompt = { prompt ->
                    draftQuestion = ""
                    onAskQuestion(prompt)
                }
            )

            if (messages.isNotEmpty() || !streamingReply.isNullOrBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    messages.takeLast(6).forEach { msg ->
                        EpisodeQaMessageBubble(
                            message = msg,
                            onSeekToTimestampMs = onSeekToTimestampMs
                        )
                    }
                    if (!streamingReply.isNullOrBlank()) {
                        EpisodeQaMessageBubble(
                            message = EpisodeQaMessage(id = "streaming", role = "model", text = streamingReply),
                            onSeekToTimestampMs = onSeekToTimestampMs
                        )
                    }
                }
            }

            if (isLoading && streamingReply.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = IndustrialAI)
                    Text("A analisar contexto do episódio...", fontSize = 12.sp, color = CleanTextSecondary)
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(text = errorMessage, fontSize = 12.sp, color = CleanLiveRed)
            }

            EpisodeQaInputBar(
                value = draftQuestion,
                isLoading = isLoading,
                onValueChange = { draftQuestion = it },
                onSubmit = {
                    val q = draftQuestion.trim()
                    if (q.isNotBlank()) {
                        draftQuestion = ""
                        onAskQuestion(q)
                    }
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EpisodeQaBottomSheet(
    episode: PodcastEpisode,
    messages: List<EpisodeQaMessage>,
    streamingReply: String?,
    isLoading: Boolean,
    errorMessage: String?,
    hasAiReady: Boolean,
    onAskQuestion: (String) -> Unit,
    onSeekToTimestampMs: (Long) -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    var draftQuestion by remember(episode.id) { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CleanSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.QuestionAnswer, contentDescription = null, tint = IndustrialAI)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Perguntar ao Episódio", fontSize = 18.sp, fontWeight = FontWeight.Black, color = CleanTextPrimary)
                        Text(episode.title, fontSize = 12.sp, color = CleanTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (messages.isNotEmpty()) {
                    IconButton(onClick = onClearHistory, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Limpar conversa", tint = CleanTextSecondary)
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar", tint = CleanTextSecondary)
                }
            }

            EpisodeQaPromptChips(
                enabled = !isLoading,
                onSelectPrompt = { prompt ->
                    draftQuestion = ""
                    onAskQuestion(prompt)
                }
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("player_qa_messages_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 6.dp)
            ) {
                if (messages.isEmpty() && streamingReply.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CleanBackground
                        ) {
                            Text(
                                text = if (hasAiReady) {
                                    "Faz qualquer pergunta sobre este episódio. As respostas citam momentos [MM:SS] para saltares direto no áudio."
                                } else {
                                    "Serviço de IA indisponível neste momento. Configura uma chave opcional em Filtros → Magic Mix."
                                },
                                fontSize = 13.sp,
                                color = CleanTextSecondary,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                }
                items(messages.distinctBy { it.id }, key = { it.id }) { msg ->
                    EpisodeQaMessageBubble(
                        message = msg,
                        onSeekToTimestampMs = { ms ->
                            onSeekToTimestampMs(ms)
                            onDismiss()
                        }
                    )
                }
                if (!streamingReply.isNullOrBlank()) {
                    item(key = "streaming_reply") {
                        EpisodeQaMessageBubble(
                            message = EpisodeQaMessage(id = "streaming", role = "model", text = streamingReply),
                            onSeekToTimestampMs = { ms ->
                                onSeekToTimestampMs(ms)
                                onDismiss()
                            }
                        )
                    }
                }
            }

            if (isLoading && streamingReply.isNullOrBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = IndustrialAI)
                    Text("A gerar resposta contextual...", fontSize = 12.sp, color = CleanTextSecondary)
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(text = errorMessage, fontSize = 12.sp, color = CleanLiveRed)
            }

            EpisodeQaInputBar(
                value = draftQuestion,
                isLoading = isLoading,
                onValueChange = { draftQuestion = it },
                onSubmit = {
                    val q = draftQuestion.trim()
                    if (q.isNotBlank()) {
                        draftQuestion = ""
                        onAskQuestion(q)
                    }
                }
            )
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun EpisodeQaHeaderRow(
    hasMessages: Boolean,
    hasAiReady: Boolean,
    onClearHistory: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.QuestionAnswer, contentDescription = null, tint = IndustrialAI, modifier = Modifier.size(18.dp))
            Text("Perguntar ao Episódio", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = CleanTextPrimary)
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (hasAiReady) CleanPurpleContainer else CleanBackground
            ) {
                Text(
                    text = if (hasAiReady) "Gemini" else "Indisponível",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (hasAiReady) IndustrialAI else CleanTextSecondary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
        if (hasMessages) {
            IconButton(onClick = onClearHistory, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "Limpar Q&A", tint = CleanTextSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun EpisodeQaPromptChips(
    enabled: Boolean,
    onSelectPrompt: (String) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        defaultEpisodeQaPrompts.forEach { prompt ->
            SuggestionChip(
                onClick = { if (enabled) onSelectPrompt(prompt) },
                enabled = enabled,
                label = { Text(prompt, fontSize = 11.sp, maxLines = 1) },
                icon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp), tint = IndustrialAI) }
            )
        }
    }
}

@Composable
private fun EpisodeQaMessageBubble(
    message: EpisodeQaMessage,
    onSeekToTimestampMs: (Long) -> Unit
) {
    val isUser = message.role == "user"
    val timestamps = remember(message.text) {
        if (isUser) emptyList() else EpisodeQaAndChaptersAiHelper.parseTimestampTokens(message.text)
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isUser) CleanPrimary.copy(alpha = 0.14f) else CleanBackground,
        border = BorderStroke(0.5.dp, if (isUser) CleanPrimary.copy(alpha = 0.35f) else CleanOutline.copy(alpha = 0.2f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (isUser) "Tu" else "LydraCast IA",
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = if (isUser) CleanPrimary else IndustrialAI
            )
            Text(
                text = message.text,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = CleanTextPrimary
            )
            if (timestamps.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    timestamps.forEach { (label, ms) ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = CleanPrimary,
                            modifier = Modifier
                                .heightIn(min = 36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSeekToTimestampMs(ms) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                Text("Saltar $label", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeQaInputBar(
    value: String,
    isLoading: Boolean,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .weight(1f)
                .testTag("episode_qa_input"),
            placeholder = { Text("Pergunta sobre este episódio...", fontSize = 13.sp) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (!isLoading) onSubmit() })
        )
        FilledIconButton(
            onClick = onSubmit,
            enabled = value.isNotBlank() && !isLoading,
            modifier = Modifier
                .size(48.dp)
                .testTag("episode_qa_send_button"),
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = IndustrialAI)
        ) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar pergunta", tint = Color.White)
        }
    }
}
