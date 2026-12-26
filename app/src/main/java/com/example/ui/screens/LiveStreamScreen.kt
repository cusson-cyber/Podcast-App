package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveStreamScreen(
    viewModel: CastViewModel,
    onBack: () -> Unit,
    onNavigateToRoom: (String) -> Unit,
    onNavigateToRadioDetails: (String) -> Unit = {}
) {
    val activeRooms by viewModel.activeRooms.collectAsStateWithLifecycle()
    var selectedCategory by rememberSaveable { mutableStateOf("Todas") }
    var pendingCreateMode by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current

    val categories = remember(activeRooms) {
        val base = listOf("Todas", "Geral", "Notícias", "Tecnologia", "Cultura", "Música", "Desporto", "Negócios")
        val dynamic = activeRooms.map { it.category }.filter { it.isNotBlank() && it !in base }.distinct()
        base + dynamic
    }

    val filteredRooms = remember(activeRooms, selectedCategory) {
        val distinct = activeRooms.distinctBy { it.id }
        if (selectedCategory == "Todas") distinct
        else distinct.filter { it.category.equals(selectedCategory, ignoreCase = true) }
    }

    val liveCount = remember(activeRooms) { activeRooms.count { it.isStreaming } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
            .statusBarsPadding()
            .testTag("live_rooms_screen")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(CleanSurface)
                        .testTag("live_rooms_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Voltar",
                        tint = CleanTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Salas ao Vivo",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Black,
                        color = CleanTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (liveCount > 0) "$liveCount sala(s) em direto agora" else "Conversas e debates em direto",
                        fontSize = 11.sp,
                        color = CleanTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (liveCount > 0) {
                    LiveRoomsPulseIndicator(label = "$liveCount LIVE", color = CleanLiveRed)
                }
                IconButton(
                    onClick = { pendingCreateMode = "voice" },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(CleanLiveRed)
                        .testTag("live_rooms_create_fab")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Criar sala ao vivo",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 110.dp)
        ) {
            item(key = "creation_hub") {
                CreationHubSection(onStartRoom = { mode -> pendingCreateMode = mode })
            }

            item(key = "category_chips") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(categories, key = { "live_cat_$it" }) { category ->
                        val isSelected = selectedCategory == category
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedCategory = category },
                            label = { Text(category) },
                            shape = RoundedCornerShape(20.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CleanLiveRed,
                                selectedLabelColor = Color.White,
                                containerColor = CleanSurface,
                                labelColor = CleanTextSecondary
                            ),
                            modifier = Modifier.testTag("live_rooms_category_$category")
                        )
                    }
                }
            }

            item(key = "rooms_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "SALAS A DECORRER AGORA",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Black,
                        color = CleanLiveRed,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "${filteredRooms.size}",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = CleanTextSecondary
                    )
                }
            }

            if (filteredRooms.isEmpty()) {
                item(key = "empty_rooms") {
                    LiveRoomsEmptyState(
                        hasFilter = selectedCategory != "Todas",
                        onClearFilter = { selectedCategory = "Todas" },
                        onCreateRoom = { pendingCreateMode = "voice" }
                    )
                }
            } else {
                items(filteredRooms, key = { it.id }) { room ->
                    LiveHubRoomCard(
                        room = room,
                        onJoin = { onNavigateToRoom(room.id) }
                    )
                }
            }
        }
    }

    pendingCreateMode?.let { mode ->
        val modeLabel = when (mode) {
            "radio" -> "Transmissão"
            "podcast" -> "Podcast"
            else -> "Apenas Voz"
        }
        CreateLiveRoomDialog(
            initialCategory = if (selectedCategory != "Todas") selectedCategory else "Geral",
            initialModeLabel = modeLabel,
            onConfirm = { roomTitle, roomCat ->
                pendingCreateMode = null
                viewModel.createLiveRoom(roomTitle, roomCat, mode) { res ->
                    res.onSuccess { newRoomId -> onNavigateToRoom(newRoomId) }
                        .onFailure { err ->
                            Toast.makeText(
                                ctx,
                                err.message ?: "Inicia sessão com Google para criar salas.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                }
            },
            onDismiss = { pendingCreateMode = null }
        )
    }
}
