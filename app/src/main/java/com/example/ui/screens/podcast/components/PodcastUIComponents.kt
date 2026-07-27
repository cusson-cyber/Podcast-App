package com.example.ui.screens.podcast.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel
import android.widget.Toast
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.draw.scale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorPodcastProfileDialog(
    creatorEpisode: PodcastEpisode,
    viewModel: CastViewModel,
    onDismiss: () -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onListenFull: (String) -> Unit
) {
    val allEpisodes by viewModel.allEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val rssEpisodes by viewModel.rssEpisodes.collectAsStateWithLifecycle()
    val savedFeeds by viewModel.subscribedChannelsAsRss.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val creatorEpisodes = remember(creatorEpisode, allEpisodes, rssEpisodes) {
        val normCreator = creatorEpisode.creatorName.lowercase().trim()
        val combined = (allEpisodes + rssEpisodes).distinctBy { it.id }
        val filtered = combined.filter {
            it.creatorName.lowercase().trim() == normCreator ||
            (normCreator.isNotBlank() && it.title.lowercase().contains(normCreator))
        }
        if (filtered.isEmpty()) listOf(creatorEpisode) else filtered
    }

    val isSubscribed by remember(savedFeeds, creatorEpisode.creatorName) {
        derivedStateOf { savedFeeds.any { it.title.equals(creatorEpisode.creatorName, ignoreCase = true) } }
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 28.dp),
            color = CleanBackground,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top Header Navigation Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CleanSurface)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Fechar Perfil",
                            tint = CleanTextPrimary
                        )
                    }

                    Text(
                        text = "Perfil do Podcast / Autor",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = CleanTextPrimary
                    )

                    IconButton(
                        onClick = {
                            val shareIntent = android.content.Intent().apply {
                                action = android.content.Intent.ACTION_SEND
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, "Confira o podcast ${creatorEpisode.creatorName} no nosso app!")
                            }
                            context.startActivity(android.content.Intent.createChooser(shareIntent, "Partilhar Canal"))
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Partilhar",
                            tint = CleanPrimary
                        )
                    }
                }

                // Podcast Header Info Block
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    colors = CardDefaults.cardColors(containerColor = CleanSurface),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.15f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Artwork Frame
                        Box(
                            modifier = Modifier
                                .size(84.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .border(2.dp, CleanPrimary, RoundedCornerShape(20.dp))
                        ) {
                            AsyncImage(
                                model = creatorEpisode.creatorAvatar,
                                contentDescription = creatorEpisode.creatorName,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = creatorEpisode.creatorName,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = CleanTextPrimary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Surface(
                            color = CleanPurpleContainer,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = creatorEpisode.topic,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Headset, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("${creatorEpisodes.size} episódios", fontSize = 12.sp, color = CleanTextSecondary, fontWeight = FontWeight.SemiBold)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Language, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(creatorEpisode.language, fontSize = 12.sp, color = CleanTextSecondary, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Subscribe / Follow Button
                        Button(
                            onClick = {
                                viewModel.toggleSubscribeChannel(
                                    creatorName = creatorEpisode.creatorName,
                                    creatorAvatar = creatorEpisode.creatorAvatar
                                )
                                val msg = if (isSubscribed) "Inscrição cancelada." else "Inscrito no canal ${creatorEpisode.creatorName}!"
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSubscribed) CleanSurface else CleanPrimary
                            ),
                            border = if (isSubscribed) BorderStroke(1.5.dp, CleanPrimary) else null,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier.fillMaxWidth(0.7f)
                        ) {
                            Icon(
                                imageVector = if (isSubscribed) Icons.Filled.CheckCircle else Icons.Filled.Add,
                                contentDescription = null,
                                tint = if (isSubscribed) CleanPrimary else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isSubscribed) "Inscrito" else "Inscrever-se",
                                color = if (isSubscribed) CleanPrimary else Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                // Section Title: Todos os Episódios
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "EPISÓDIOS DISPONÍVEIS",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = CleanPrimary,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "${creatorEpisodes.size} no catálogo",
                        fontSize = 11.sp,
                        color = CleanTextSecondary
                    )
                }

                // List of episodes from this creator
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(creatorEpisodes) { ep ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onPlayEpisode(ep)
                                    onListenFull(ep.id)
                                    onDismiss()
                                },
                            colors = CardDefaults.cardColors(containerColor = CleanSurface),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.15f))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                ) {
                                    AsyncImage(
                                        model = ep.creatorAvatar,
                                        contentDescription = ep.title,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(0.25f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.PlayArrow,
                                            contentDescription = "Ouvir",
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ep.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CleanTextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Filled.Schedule,
                                            contentDescription = null,
                                            tint = CleanTextSecondary,
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = ep.fullDuration,
                                            fontSize = 10.sp,
                                            color = CleanTextSecondary
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            color = CleanPurpleContainer.copy(alpha = 0.6f),
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                text = ep.topic,
                                                fontSize = 9.sp,
                                                color = CleanPrimary,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        viewModel.toggleSaveOffline(ep.id)
                                        Toast.makeText(context, "Salvo na biblioteca!", Toast.LENGTH_SHORT).show()
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = if (ep.isSavedForOffline) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                        contentDescription = "Guardar",
                                        tint = if (ep.isSavedForOffline) CleanPrimary else CleanTextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
