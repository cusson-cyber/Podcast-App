package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.api.DailyBriefingResult
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel
import kotlinx.coroutines.delay
import java.util.Calendar

internal object MorningBriefingClock {
    private const val MORNING_START_HOUR = 5
    private const val MORNING_END_HOUR = 11

    @Volatile
    var hourOfDayProvider: () -> Int = { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }

    fun isMorningNow(): Boolean = hourOfDayProvider() in MORNING_START_HOUR..MORNING_END_HOUR
}

internal class FloatingMorningSummaryState(
    visibleState: MutableState<Boolean>,
    autoDismissActiveState: MutableState<Boolean>,
    private val onRefreshRequest: () -> Unit
) {
    var isVisible: Boolean by visibleState
        private set

    var isAutoDismissActive: Boolean by autoDismissActiveState
        private set

    fun toggleFromTopAiButton() {
        if (isVisible) {
            isVisible = false
            isAutoDismissActive = false
        } else {
            isAutoDismissActive = false
            isVisible = true
            onRefreshRequest()
        }
    }

    fun dismiss() {
        isVisible = false
        isAutoDismissActive = false
    }
}

@Composable
internal fun rememberFloatingMorningSummaryState(
    viewModel: CastViewModel,
    isHomeSectionActive: Boolean
): FloatingMorningSummaryState {
    val isMorning = remember { MorningBriefingClock.isMorningNow() }
    var hasAutoShownMorning by rememberSaveable { mutableStateOf(false) }
    val visibleState = rememberSaveable { mutableStateOf(false) }
    val autoDismissActiveState = rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(isMorning, isHomeSectionActive) {
        if (isMorning && isHomeSectionActive && !hasAutoShownMorning) {
            hasAutoShownMorning = true
            autoDismissActiveState.value = true
            visibleState.value = true
            viewModel.refreshDailyBriefing()
        }
    }

    LaunchedEffect(visibleState.value, autoDismissActiveState.value) {
        if (visibleState.value && autoDismissActiveState.value) {
            delay(15_000L)
            visibleState.value = false
            autoDismissActiveState.value = false
        }
    }

    return remember(viewModel) {
        FloatingMorningSummaryState(
            visibleState = visibleState,
            autoDismissActiveState = autoDismissActiveState,
            onRefreshRequest = { viewModel.refreshDailyBriefing() }
        )
    }
}

@Composable
fun DailyBriefingCard(
    briefing: DailyBriefingResult?,
    episodes: List<PodcastEpisode>,
    isLoading: Boolean,
    isSpeaking: Boolean,
    onRefresh: () -> Unit,
    onToggleSpeak: () -> Unit,
    onPlayBriefing: () -> Unit,
    onOpenSmartQueueBuilder: () -> Unit,
    onOpenMagicMix: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    isFloating: Boolean = false,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(true) }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(if (isFloating) Modifier.widthIn(max = 560.dp) else Modifier.padding(horizontal = 16.dp))
            .testTag("daily_briefing_card"),
        shape = RoundedCornerShape(if (isFloating) 20.dp else 18.dp),
        color = CleanSurface,
        shadowElevation = if (isFloating) 12.dp else 0.dp,
        border = BorderStroke(if (isFloating) 1.2.dp else 1.dp, IndustrialAI.copy(alpha = if (isFloating) 0.42f else 0.28f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (isFloating) Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()) else Modifier)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = IndustrialAI, modifier = Modifier.size(20.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = briefing?.headline ?: "Resumo da Manhã",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = CleanTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (episodes.isNotEmpty()) "${episodes.size} episódios selecionados" else "Briefing diário inteligente",
                            fontSize = 11.sp,
                            color = CleanTextSecondary
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isLoading,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("daily_briefing_refresh_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Atualizar resumo diário", tint = CleanPrimary)
                    }
                    if (onClose != null) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("daily_briefing_close_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Ocultar resumo no botão IA", tint = CleanTextSecondary)
                        }
                    } else {
                        IconButton(
                            onClick = { expanded = !expanded },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (expanded) "Recolher" else "Expandir",
                                tint = CleanTextSecondary
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(visible = expanded || onClose != null) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when {
                        isLoading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = IndustrialAI)
                                Text("A preparar o teu resumo da manhã...", fontSize = 12.sp, color = CleanTextSecondary)
                            }
                        }
                        briefing != null -> {
                            Text(
                                text = briefing.summaryText,
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = CleanTextPrimary
                            )
                        }
                        else -> {
                            Text(
                                text = "Gere um briefing rápido com os destaques dos teus podcasts recentes.",
                                fontSize = 12.sp,
                                color = CleanTextSecondary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (briefing != null && briefing.summaryText.isNotBlank()) {
                            OutlinedButton(
                                onClick = onToggleSpeak,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("daily_briefing_tts_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = null,
                                    tint = if (isSpeaking) CleanLiveRed else CleanPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isSpeaking) "Parar Voz" else "Ouvir Voz",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = CleanTextPrimary
                                )
                            }
                        }

                        if (episodes.isNotEmpty()) {
                            Button(
                                onClick = onPlayBriefing,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("daily_briefing_play_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = IndustrialPlay,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Reproduzir", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        } else {
                            FilledTonalButton(
                                onClick = onOpenSmartQueueBuilder,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("daily_briefing_smart_queue_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp), tint = IndustrialAI)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Montar Fila IA", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    if (episodes.isNotEmpty()) {
                        TextButton(
                            onClick = onOpenSmartQueueBuilder,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_smart_queue_builder_btn")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = IndustrialAI, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Criar Fila por Tempo ou Tema (IA)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = IndustrialAI)
                        }
                    }

                    if (onOpenMagicMix != null) {
                        OutlinedButton(
                            onClick = onOpenMagicMix,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("daily_briefing_open_magic_mix_button"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, IndustrialAI.copy(alpha = 0.45f))
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = IndustrialAI, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Abrir Magic Mix",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanTextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FiltersFloatingDailyBriefingOverlay(
    viewModel: CastViewModel,
    visible: Boolean,
    onDismiss: () -> Unit,
    onOpenSmartQueueBuilder: () -> Unit,
    onOpenMagicMixHub: () -> Unit,
    modifier: Modifier = Modifier
) {
    val briefing by viewModel.dailyBriefing.collectAsStateWithLifecycle()
    val episodes by viewModel.briefingEpisodes.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoadingBriefing.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.isSpeakingBriefing.collectAsStateWithLifecycle()

    AnimatedVisibility(
        visible = visible,
        modifier = modifier.testTag("floating_morning_summary_overlay"),
        enter = fadeIn() +
            slideInVertically { -it / 3 } +
            scaleIn(initialScale = 0.92f, transformOrigin = TransformOrigin(0.86f, 0f)),
        exit = fadeOut() +
            slideOutVertically { -it / 3 } +
            scaleOut(targetScale = 0.85f, transformOrigin = TransformOrigin(0.86f, 0f)) +
            shrinkVertically()
    ) {
        DailyBriefingCard(
            briefing = briefing,
            episodes = episodes,
            isLoading = isLoading,
            isSpeaking = isSpeaking,
            onRefresh = { viewModel.refreshDailyBriefing(forceRefresh = true) },
            onToggleSpeak = { viewModel.toggleBriefingVoiceReadout() },
            onPlayBriefing = { viewModel.playDailyBriefingEpisodes() },
            onOpenSmartQueueBuilder = onOpenSmartQueueBuilder,
            onOpenMagicMix = onOpenMagicMixHub,
            onClose = onDismiss,
            isFloating = true
        )
    }
}
