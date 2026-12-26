package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.viewmodel.MagicMixAssistantUiState

@Composable
fun MagicMixAssistantTab(
    assistantQuery: String,
    onAssistantQueryChange: (String) -> Unit,
    assistantState: MagicMixAssistantUiState,
    isCredentialConfigured: Boolean,
    waitingListIds: Set<String>,
    suggestionCards: List<MagicMixPromptCardData> = defaultMagicMixPromptCards,
    savedPlaylistTitle: String?,
    savedPlaylistEpisodes: List<PodcastEpisode>?,
    onAskQuestion: (String) -> Unit,
    onSavePlaylist: (title: String, prompt: String, episodes: List<PodcastEpisode>, shows: List<PodcastChannel>) -> Unit,
    onPlaySavedPlaylist: (List<PodcastEpisode>) -> Unit,
    onOpenChannel: (PodcastChannel) -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onAddToQueue: (PodcastEpisode) -> Unit,
    onOpenConfigDialog: () -> Unit
) {
    val context = LocalContext.current
    val resolvedCards = suggestionCards.ifEmpty { defaultMagicMixPromptCards }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Peça recomendações ao Gemini, explore programas reais no Apple Podcasts e transforme os episódios numa playlist em 1 toque.",
            fontSize = 13.sp,
            color = CleanTextSecondary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = assistantQuery,
                onValueChange = onAssistantQueryChange,
                modifier = Modifier
                    .weight(1f)
                    .testTag("magic_mix_assistant_input"),
                placeholder = { Text("Ex: cozinha em francês, IA, espaço...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                trailingIcon = {
                    if (assistantQuery.isNotBlank()) {
                        IconButton(
                            onClick = { onAssistantQueryChange("") },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Limpar texto", tint = CleanTextSecondary)
                        }
                    }
                }
            )
            Button(
                onClick = { onAskQuestion(assistantQuery) },
                enabled = assistantQuery.isNotBlank() && assistantState !is MagicMixAssistantUiState.Loading,
                modifier = Modifier
                    .size(52.dp)
                    .testTag("magic_mix_assistant_send_button"),
                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                contentPadding = PaddingValues(0.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Enviar pergunta")
            }
        }

        if (assistantState is MagicMixAssistantUiState.Idle) {
            MagicMixPromptSuggestionCards(
                sectionTitle = "Para si • deslize para explorar",
                cards = resolvedCards,
                onCardClick = { card ->
                    onAssistantQueryChange(card.assistantQuestion)
                    onAskQuestion(card.assistantQuestion)
                }
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(resolvedCards, key = { "assistant_chip_${it.id}" }) { card ->
                    SuggestionChip(
                        onClick = {
                            onAssistantQueryChange(card.assistantQuestion)
                            onAskQuestion(card.assistantQuestion)
                        },
                        enabled = assistantState !is MagicMixAssistantUiState.Loading,
                        label = { Text(card.title, fontSize = 11.sp) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }
        }

        when (assistantState) {
            is MagicMixAssistantUiState.Idle -> Unit
            is MagicMixAssistantUiState.Loading -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CleanBackground,
                    border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.14f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = CleanPrimary, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("A pesquisar Apple Podcasts + Gemini...", fontSize = 13.sp, color = CleanTextSecondary)
                    }
                }
            }
            is MagicMixAssistantUiState.Success -> {
                AssistantStructuredAnswerCard(
                    answer = assistantState.answer,
                    onCopyAnswer = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Resposta Gemini", assistantState.answer))
                        Toast.makeText(context, "Resposta copiada!", Toast.LENGTH_SHORT).show()
                    }
                )

                if (assistantState.suggestedEpisodes.isNotEmpty()) {
                    AssistantPlaylistBuilderCard(
                        suggestedTitle = assistantState.suggestedMixTitle,
                        episodes = assistantState.suggestedEpisodes,
                        savedPlaylistTitle = savedPlaylistTitle,
                        savedPlaylistEpisodes = savedPlaylistEpisodes,
                        onSavePlaylist = { customTitle, chosenEpisodes ->
                            onSavePlaylist(
                                customTitle,
                                assistantQuery.ifBlank { customTitle },
                                chosenEpisodes,
                                assistantState.suggestedShows
                            )
                        },
                        onPlaySavedPlaylist = onPlaySavedPlaylist
                    )
                }

                if (assistantState.suggestedShows.isNotEmpty()) {
                    AppleShowSuggestionsRow(
                        title = "Programas Apple recomendados",
                        shows = assistantState.suggestedShows,
                        onOpenChannel = onOpenChannel
                    )
                }

                if (assistantState.suggestedEpisodes.isNotEmpty()) {
                    Text(
                        text = "Ouvir episódios sugeridos (${assistantState.suggestedEpisodes.size})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = CleanTextSecondary
                    )
                    assistantState.suggestedEpisodes.take(6).forEach { episode ->
                        AppleEpisodeSuggestionRow(
                            episode = episode,
                            isQueued = episode.id in waitingListIds,
                            onPlay = { onPlayEpisode(episode) },
                            onAddToQueue = { onAddToQueue(episode) }
                        )
                    }
                }
            }
            is MagicMixAssistantUiState.Error -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CleanLiveRed.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, CleanLiveRed.copy(alpha = 0.3f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(text = assistantState.message, fontSize = 12.sp, color = CleanLiveRed)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (assistantState.requiresSetup || !isCredentialConfigured) {
                                OutlinedButton(
                                    onClick = onOpenConfigDialog,
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Configurar Chave")
                                }
                            }
                            if (assistantQuery.isNotBlank()) {
                                OutlinedButton(
                                    onClick = { onAskQuestion(assistantQuery) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Tentar novamente")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
