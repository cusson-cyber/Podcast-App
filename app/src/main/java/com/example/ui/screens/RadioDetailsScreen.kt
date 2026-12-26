package com.example.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.LibraryAddCheck
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.RadioStation
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.viewmodel.CastViewModel

@Composable
fun RadioDetailsScreen(
    radio: RadioStation,
    viewModel: CastViewModel,
    onBack: () -> Unit,
    onJoinRoom: () -> Unit
) {
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val activeEpisode by viewModel.activeEpisode.collectAsStateWithLifecycle()
    val isCurrentRadioActive = activeEpisode?.audioUrl == radio.streamUrl && isPlaying

    val context = LocalContext.current
    var aboutExpanded by remember { mutableStateOf(false) }

    val (currentProgram, programProgress, timeRange) = remember(radio.programs) {
        calculateProgramProgress(radio.programs)
    }

    Scaffold(
        containerColor = CleanBackground
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item {
                    RadioHeroSection(
                        radio = radio,
                        isCurrentRadioActive = isCurrentRadioActive
                    )
                }

                if (isCurrentRadioActive) {
                    item {
                        RadioLiveProgramCard(
                            currentProgram = currentProgram,
                            programProgress = programProgress,
                            timeRange = timeRange
                        )
                    }
                }

                item {
                    Column(
                        Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = { viewModel.playRadio(radio.name, radio.streamUrl) },
                                modifier = Modifier.weight(1f).height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = if (isCurrentRadioActive) CleanSurface else CleanPrimary)
                            ) {
                                Icon(
                                    if (isCurrentRadioActive) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                    null,
                                    tint = if (isCurrentRadioActive) CleanPrimary else Color.White
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (isCurrentRadioActive) "PAUSAR" else "OUVIR AGORA",
                                    fontWeight = FontWeight.Bold,
                                    color = if (isCurrentRadioActive) CleanPrimary else Color.White
                                )
                            }
                        }
                    }
                }

                item {
                    RadioCompactActionsRow(
                        isCurrentRadioActive = isCurrentRadioActive,
                        onToggleRecording = {
                            if (isCurrentRadioActive) {
                                viewModel.stopInstantRecording()
                            } else {
                                viewModel.startInstantRecording(radio.name, radio.streamUrl)
                                Toast.makeText(context, "Gravação iniciada", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onScheduleRecording = {
                            val now = System.currentTimeMillis()
                            viewModel.scheduleRecording(radio.name, radio.streamUrl, "Programa Agendado", now + 3600000L, 1800000L)
                            Toast.makeText(context, "Gravação agendada para daqui a 1 hora", Toast.LENGTH_SHORT).show()
                        },
                        onShare = {
                            val intent = Intent().apply {
                                action = Intent.ACTION_SEND
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "Estou a ouvir ${radio.name}!")
                            }
                            try {
                                context.startActivity(Intent.createChooser(intent, "Partilhar"))
                            } catch (_: Exception) {
                                Toast.makeText(context, "Não foi possível partilhar", Toast.LENGTH_SHORT).show()
                            }
                        },
                        onJoinRoom = onJoinRoom
                    )
                }

                item {
                    RadioAboutSection(
                        description = radio.description,
                        websiteUrl = radio.websiteUrl,
                        isExpanded = aboutExpanded,
                        onToggleExpand = { aboutExpanded = !aboutExpanded }
                    )
                }

                item {
                    Text(
                        "PROGRAMAÇÃO DE HOJE",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Black,
                        color = CleanPrimary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        letterSpacing = 1.sp
                    )
                }

                items(radio.programs) { program ->
                    ProgramRowItem(
                        program = program,
                        isCurrentProgram = program == currentProgram
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }

            Row(
                Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(
                        modifier = Modifier.size(36.dp).background(Color.Black.copy(0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }

                val subscribedRadios by viewModel.subscribedRadios.collectAsStateWithLifecycle()
                val isSubscribed = subscribedRadios.any { it.id == radio.id }

                IconButton(
                    onClick = { viewModel.toggleRadioSubscription(radio.id, !isSubscribed) },
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(
                        modifier = Modifier.size(36.dp).background(Color.Black.copy(0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (isSubscribed) Icons.Default.LibraryAddCheck else Icons.Default.LibraryAdd,
                            contentDescription = "Subscrever",
                            tint = if (isSubscribed) CleanPrimary else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
