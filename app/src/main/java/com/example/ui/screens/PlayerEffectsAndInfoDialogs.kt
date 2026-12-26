package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlayerEffectsBottomSheet(
    playbackSpeed: Float,
    volumeBoostGains: Int,
    isTrimSilenceEnabled: Boolean,
    silenceSavedSeconds: Int,
    sleepTimerTimeLeft: Int?,
    viewModel: CastViewModel,
    onDismiss: () -> Unit
) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val activeEp by viewModel.activeEpisode.collectAsStateWithLifecycle()
    val sleepMode by com.example.core.player.PlaybackManager.sleepTimerMode.collectAsStateWithLifecycle()
    val chaptersMap by viewModel.episodeChapters.collectAsStateWithLifecycle()
    val posMs by com.example.core.player.PlaybackManager.currentPositionMs.collectAsStateWithLifecycle()
    val activeFeedUrl = activeEp?.feedUrl.orEmpty()
    val currentProfile by androidx.compose.runtime.produceState<com.example.data.database.PodcastPlaybackProfileEntity?>(
        initialValue = null,
        key1 = activeFeedUrl
    ) {
        if (activeFeedUrl.isNotBlank()) {
            value = com.example.data.repository.PodcastPlaybackProfileRepository.getInstance(ctx).getProfile(activeFeedUrl)
        }
    }
    var showProfileDialog by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    val activeChapters = activeEp?.id?.let { chaptersMap[it] }.orEmpty()
    val currentChapter = com.example.data.rss.ChapterHelper.let { helper ->
        val idx = helper.findCurrentChapterIndex(activeChapters, posMs)
        activeChapters.getOrNull(idx)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CleanSurface
    ) {
        Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Efeitos de reprodução", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = CleanTextPrimary)
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, null, tint = CleanTextSecondary, modifier = Modifier.size(20.dp))
                }
            }

            if (activeFeedUrl.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    onClick = { showProfileDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    color = CleanPrimary.copy(alpha = 0.08f),
                    border = BorderStroke(0.5.dp, CleanPrimary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Perfil deste podcast",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanPrimary
                            )
                            Text(
                                text = currentProfile?.let { p ->
                                    "${p.playbackSpeed}× · Intro ${p.skipIntroMs / 1000}s · Outro ${p.skipOutroMs / 1000}s"
                                } ?: "Definir velocidade e saltos exclusivos",
                                fontSize = 10.sp,
                                color = CleanTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text("Configurar", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CleanPrimary)
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text("Velocidade de reprodução", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CleanTextPrimary)
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
                items(speeds.size) { idx ->
                    val speed = speeds[idx]
                    val isSelected = playbackSpeed == speed
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isSelected) CleanPrimary.copy(0.12f) else CleanSurface,
                        border = BorderStroke(0.5.dp, if (isSelected) CleanPrimary.copy(0.4f) else CleanOutline.copy(0.2f)),
                        modifier = Modifier.clickable { viewModel.updatePlaybackSpeed(speed) }
                    ) {
                        Text(
                            text = "${speed}×",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) CleanPrimary else CleanTextSecondary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = CleanOutline.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 14.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Amplificador de volume", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CleanTextPrimary)
                    Text("Aumenta o volume acima do máximo do sistema", fontSize = 10.sp, color = CleanTextSecondary)
                }
                Switch(
                    checked = volumeBoostGains > 0,
                    onCheckedChange = { checked -> viewModel.setVolumeBoostEnabled(checked, if (checked) 2000 else 0) },
                    colors = SwitchDefaults.colors(checkedTrackColor = CleanPrimary)
                )
            }

            AnimatedVisibility(visible = volumeBoostGains > 0) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Slider(
                        value = volumeBoostGains.toFloat(),
                        onValueChange = { viewModel.setVolumeBoostEnabled(true, it.toInt()) },
                        valueRange = 500f..3000f,
                        colors = SliderDefaults.colors(
                            thumbColor = CleanPrimary,
                            activeTrackColor = CleanPrimary,
                            inactiveTrackColor = CleanOutline.copy(0.2f)
                        )
                    )
                    Text("+${String.format("%.1f", volumeBoostGains / 100f)} dB", fontSize = 11.sp, color = CleanPrimary, fontWeight = FontWeight.Bold)
                }
            }

            HorizontalDivider(color = CleanOutline.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 14.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("Pular silêncio", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CleanTextPrimary)
                    Text("Remove pausas longas para economizar tempo", fontSize = 10.sp, color = CleanTextSecondary)
                    if (isTrimSilenceEnabled) {
                        Text("${silenceSavedSeconds}s economizados", fontSize = 10.sp, color = CleanPrimary, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                Switch(
                    checked = isTrimSilenceEnabled,
                    onCheckedChange = { viewModel.setTrimSilenceEnabled(it) },
                    colors = SwitchDefaults.colors(checkedTrackColor = CleanPrimary)
                )
            }

            HorizontalDivider(color = CleanOutline.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 14.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Sleep timer (fade-out suave)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = CleanTextPrimary)
                val statusLabel = when {
                    sleepMode == com.example.core.player.PlaybackEffectsAndSleepController.SleepTimerMode.END_OF_EPISODE -> "Fim do episódio"
                    sleepMode == com.example.core.player.PlaybackEffectsAndSleepController.SleepTimerMode.END_OF_CHAPTER -> "Fim do capítulo"
                    sleepTimerTimeLeft != null -> "%02d:%02d".format(sleepTimerTimeLeft / 60, sleepTimerTimeLeft % 60)
                    else -> null
                }
                if (statusLabel != null) {
                    Text(statusLabel, fontSize = 11.sp, color = CleanPrimary, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val presets = listOf("Desligar" to 0, "5m" to 5, "15m" to 15, "30m" to 30, "45m" to 45, "1h" to 60)
                items(presets.size) { idx ->
                    val (label, mins) = presets[idx]
                    val isCountdown = sleepMode == com.example.core.player.PlaybackEffectsAndSleepController.SleepTimerMode.COUNTDOWN
                    val isActive = (mins == 0 && sleepMode == com.example.core.player.PlaybackEffectsAndSleepController.SleepTimerMode.OFF) ||
                        (mins > 0 && isCountdown && sleepTimerTimeLeft != null && (sleepTimerTimeLeft + 59) / 60 == mins)
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isActive) CleanPrimary.copy(0.12f) else CleanSurface,
                        border = BorderStroke(0.5.dp, if (isActive) CleanPrimary.copy(0.4f) else CleanOutline.copy(0.2f)),
                        modifier = Modifier.clickable {
                            if (mins == 0) viewModel.cancelSleepTimer()
                            else viewModel.startSleepTimer(mins)
                        }
                    ) {
                        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isActive) CleanPrimary else CleanTextPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
                item {
                    val isEpEnd = sleepMode == com.example.core.player.PlaybackEffectsAndSleepController.SleepTimerMode.END_OF_EPISODE
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isEpEnd) CleanPrimary.copy(0.12f) else CleanSurface,
                        border = BorderStroke(0.5.dp, if (isEpEnd) CleanPrimary.copy(0.4f) else CleanOutline.copy(0.2f)),
                        modifier = Modifier.clickable { viewModel.startEndOfEpisodeSleepTimer() }
                    ) {
                        Text("Fim do ep.", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isEpEnd) CleanPrimary else CleanTextPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                    }
                }
                if (currentChapter != null && currentChapter.endTimeMs > posMs) {
                    item {
                        val isChapEnd = sleepMode == com.example.core.player.PlaybackEffectsAndSleepController.SleepTimerMode.END_OF_CHAPTER
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isChapEnd) CleanPrimary.copy(0.12f) else CleanSurface,
                            border = BorderStroke(0.5.dp, if (isChapEnd) CleanPrimary.copy(0.4f) else CleanOutline.copy(0.2f)),
                            modifier = Modifier.clickable { viewModel.startEndOfChapterSleepTimer(currentChapter.endTimeMs) }
                        ) {
                            Text("Fim do cap.", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isChapEnd) CleanPrimary else CleanTextPrimary, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }

    if (showProfileDialog && activeFeedUrl.isNotBlank()) {
        val skipIntro by viewModel.skipIntroMs.collectAsStateWithLifecycle(initialValue = 0L)
        val skipOutro by viewModel.skipOutroMs.collectAsStateWithLifecycle(initialValue = 0L)
        val inboxEpisodes by viewModel.triage.inboxEpisodes.collectAsStateWithLifecycle()
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val pendingInboxCount = androidx.compose.runtime.remember(inboxEpisodes, activeFeedUrl) {
            inboxEpisodes.count { it.feedUrl == activeFeedUrl }
        }
        com.example.ui.components.PodcastPlaybackProfileDialog(
            podcastTitle = activeEp?.creatorName?.ifBlank { activeEp?.title.orEmpty() }.orEmpty(),
            existingProfile = currentProfile,
            defaultSpeed = playbackSpeed,
            defaultSkipIntroMs = skipIntro,
            defaultSkipOutroMs = skipOutro,
            pendingInboxCount = pendingInboxCount,
            onSave = { sp, intro, outro ->
                viewModel.savePodcastPlaybackProfile(activeFeedUrl, sp, intro, outro)
                Toast.makeText(ctx, "Perfil do podcast guardado", Toast.LENGTH_SHORT).show()
            },
            onSaveWithAutomation = { sp, intro, outro, routing, autoArchive, applyToPending ->
                viewModel.savePodcastPlaybackProfile(
                    feedUrl = activeFeedUrl,
                    speed = sp,
                    skipIntroMs = intro,
                    skipOutroMs = outro,
                    routing = routing.storageValue,
                    autoArchive = autoArchive
                )
                if (applyToPending) {
                    scope.launch {
                        val count = viewModel.triage.applyRoutingRuleToPendingInbox(activeFeedUrl, routing)
                        if (count > 0) Toast.makeText(ctx, "$count episódios atualizados", Toast.LENGTH_SHORT).show()
                    }
                }
                Toast.makeText(ctx, "Perfil e automação guardados", Toast.LENGTH_SHORT).show()
            },
            onResetToGlobal = {
                viewModel.deletePodcastPlaybackProfile(activeFeedUrl)
                Toast.makeText(ctx, "Perfil reposto para predefinição global", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showProfileDialog = false }
        )
    }
}

@Composable
internal fun PlayerSummaryDialog(
    episode: PodcastEpisode,
    isSummarizing: String?,
    context: Context,
    onGenerateSummary: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = CleanPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Resumo do Episódio por IA", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 370.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (isSummarizing == episode.id) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = CleanPrimary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "O Gemini está analisando e estruturando o resumo do episódio...",
                            color = CleanTextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                } else if (episode.summaryText != null) {
                    Text(
                        text = episode.summaryText,
                        color = CleanTextPrimary,
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Resumo por IA", episode.summaryText)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "Resumo copiado para a área de transferência!", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary.copy(alpha = 0.15f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Copiar Resumo", color = CleanPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onGenerateSummary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Regenerar com Gemini", color = CleanPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = CleanOutline, modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Sem resumo gerado para este episódio.", color = CleanTextSecondary, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = onGenerateSummary,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CleanPrimary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Gerar Resumo com Gemini", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar", color = CleanPrimary, fontWeight = FontWeight.Bold)
            }
        },
        containerColor = CleanSurface,
        shape = RoundedCornerShape(20.dp)
    )
}

