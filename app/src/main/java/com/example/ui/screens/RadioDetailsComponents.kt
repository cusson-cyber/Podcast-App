package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.database.RadioProgram
import com.example.data.database.RadioStation
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@Composable
internal fun RadioHeroSection(
    radio: RadioStation,
    isCurrentRadioActive: Boolean
) {
    Box(Modifier.fillMaxWidth().height(280.dp)) {
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF121212), Color(0xFF1E1E1E), CleanBackground)
                )
            )
        )

        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(CleanPrimary.copy(alpha = 0.2f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.3f),
                    radius = 600f
                )
            )
        }

        Box(
            Modifier
                .size(140.dp)
                .align(Alignment.TopCenter)
                .padding(top = 40.dp)
                .shadow(
                    elevation = 30.dp,
                    shape = RoundedCornerShape(24.dp),
                    ambientColor = CleanPrimary,
                    spotColor = CleanPrimary
                )
                .clip(RoundedCornerShape(24.dp))
                .background(Color.DarkGray)
        ) {
            AsyncImage(
                model = radio.imageUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            if (isCurrentRadioActive) {
                LiveVisualizer(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isCurrentRadioActive) {
                WaveVisualizer(
                    modifier = Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 40.dp)
                )
                Spacer(Modifier.height(4.dp))
            }
            Text(
                radio.name,
                fontSize = 22.sp,
                fontWeight = FontWeight.Black,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = if (isCurrentRadioActive) Color.Red else Color.Gray,
                    modifier = Modifier.size(8.dp)
                ) {}
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isCurrentRadioActive) "EM DIRETO AGORA" else "SINTONIZAR",
                    fontSize = 11.sp,
                    color = Color.White.copy(0.6f),
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}

@Composable
internal fun RadioLiveProgramCard(
    currentProgram: RadioProgram?,
    programProgress: Float,
    timeRange: String
) {
    Card(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = CleanPrimary.copy(alpha = 0.1f)),
        border = BorderStroke(1.dp, CleanPrimary.copy(alpha = 0.2f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("A DAR AGORA:", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = CleanPrimary)
                Spacer(Modifier.weight(1f))
                Text("LIVE", fontSize = 9.sp, fontWeight = FontWeight.Black, color = Color.Red)
            }
            Text(currentProgram?.title ?: "Emissão Local", fontSize = 16.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { programProgress },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                color = CleanPrimary,
                trackColor = CleanPrimary.copy(alpha = 0.1f)
            )
            Spacer(Modifier.height(4.dp))
            Row {
                Text(timeRange.split("→").getOrElse(0) { "07:00" }.trim(), fontSize = 10.sp, color = CleanTextSecondary)
                Spacer(Modifier.weight(1f))
                Text(timeRange.split("→").getOrElse(1) { "08:00" }.trim(), fontSize = 10.sp, color = CleanTextSecondary)
            }
        }
    }
}

@Composable
internal fun RadioCompactActionsRow(
    isCurrentRadioActive: Boolean,
    onToggleRecording: () -> Unit,
    onScheduleRecording: () -> Unit,
    onShare: () -> Unit,
    onJoinRoom: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onToggleRecording
            )
        ) {
            Box(
                Modifier.size(44.dp)
                    .background(if (isCurrentRadioActive) CleanLiveRed.copy(0.12f) else CleanSurface, CircleShape)
                    .border(BorderStroke(1.dp, if (isCurrentRadioActive) CleanLiveRed.copy(0.4f) else CleanOutline.copy(0.15f)), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (isCurrentRadioActive) Icons.Filled.Stop else Icons.Filled.FiberManualRecord,
                    null,
                    tint = if (isCurrentRadioActive) CleanLiveRed else CleanTextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                if (isCurrentRadioActive) "Parar" else "Gravar",
                fontSize = 10.sp,
                color = CleanTextSecondary.copy(0.6f)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onScheduleRecording
            )
        ) {
            Box(
                Modifier.size(44.dp)
                    .background(CleanSurface, CircleShape)
                    .border(BorderStroke(1.dp, CleanOutline.copy(0.15f)), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Schedule, null, tint = CleanTextSecondary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(5.dp))
            Text("Agendar", fontSize = 10.sp, color = CleanTextSecondary.copy(0.6f))
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onShare
            )
        ) {
            Box(
                Modifier.size(44.dp)
                    .background(CleanSurface, CircleShape)
                    .border(BorderStroke(1.dp, CleanOutline.copy(0.15f)), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Share, null, tint = CleanTextSecondary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(5.dp))
            Text("Partilhar", fontSize = 10.sp, color = CleanTextSecondary.copy(0.6f))
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = onJoinRoom
            )
        ) {
            Box(
                Modifier.size(44.dp)
                    .background(CleanPrimary.copy(0.1f), CircleShape)
                    .border(BorderStroke(1.dp, CleanPrimary.copy(0.25f)), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.Groups, null, tint = CleanPrimary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(5.dp))
            Text("Sala", fontSize = 10.sp, color = CleanPrimary.copy(0.8f))
        }
    }
}

@Composable
internal fun ProgramRowItem(program: RadioProgram, isCurrentProgram: Boolean = false) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrentProgram) CleanPrimary.copy(0.08f) else CleanSurface
        ),
        border = BorderStroke(
            width = if (isCurrentProgram) 1.dp else 0.5.dp,
            color = if (isCurrentProgram) CleanPrimary.copy(0.3f) else Color.White.copy(0.05f)
        )
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        program.time,
                        fontSize = 11.sp,
                        color = if (isCurrentProgram) CleanPrimary else CleanTextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                    if (isCurrentProgram) {
                        Row(
                            Modifier.background(CleanLiveRed.copy(0.15f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Box(Modifier.size(4.dp).background(CleanLiveRed, CircleShape))
                            Text("AGORA", fontSize = 8.sp, fontWeight = FontWeight.Black, color = CleanLiveRed, letterSpacing = 0.5.sp)
                        }
                    }
                }
                Text(
                    program.title,
                    fontSize = 16.sp,
                    fontWeight = if (isCurrentProgram) FontWeight.Black else FontWeight.Bold,
                    color = CleanTextPrimary
                )
                Text(program.host, fontSize = 12.sp, color = CleanTextSecondary)
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                null,
                tint = if (isCurrentProgram) CleanPrimary.copy(0.5f) else CleanTextSecondary.copy(0.3f)
            )
        }
    }
}

@Composable
internal fun RadioAboutSection(
    description: String,
    websiteUrl: String,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val context = LocalContext.current
    Column(Modifier.padding(20.dp)) {
        Text(
            text = description.ifEmpty { "Sem descrição disponível." },
            fontSize = 13.sp,
            color = CleanTextSecondary.copy(0.8f),
            lineHeight = 20.sp,
            maxLines = if (isExpanded) Int.MAX_VALUE else 3,
            overflow = TextOverflow.Ellipsis
        )
        if (description.length > 100) {
            Text(
                text = if (isExpanded) "Mostrar menos" else "Mostrar mais",
                color = CleanPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 4.dp).clickable { onToggleExpand() }
            )
        }

        Spacer(Modifier.height(12.dp))

        OutlinedButton(
            onClick = {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(websiteUrl))
                    context.startActivity(intent)
                } catch (_: Exception) {
                    Toast.makeText(context, "Não foi possível abrir o link", Toast.LENGTH_SHORT).show()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(0.5.dp, CleanOutline)
        ) {
            Icon(Icons.Outlined.Language, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text("Website oficial", fontSize = 12.sp)
        }
    }
}
