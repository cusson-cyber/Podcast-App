package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.api.NavigationStagingCache
import com.example.data.database.Bookmark
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.data.database.RadioStationEntity
import com.example.data.repository.TranscriptSearchHit
import com.example.data.repository.UnifiedSearchEngine
import com.example.data.repository.UnifiedSearchResults
import com.example.data.repository.UnifiedSearchScope
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchSheet(
    viewModel: CastViewModel,
    visible: Boolean,
    onDismiss: () -> Unit,
    onNavigateToChannelDetails: (String) -> Unit,
    onPlayEpisode: (PodcastEpisode) -> Unit = { viewModel.playEpisode(it) },
    onEpisodeDetail: (PodcastEpisode) -> Unit = { viewModel.playEpisode(it) }
) {
    if (!visible) return

    val context = LocalContext.current
    val channels by viewModel.subscribedChannels.collectAsStateWithLifecycle()
    val allEpisodes by viewModel.allEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val radios by viewModel.allRadios.collectAsStateWithLifecycle()

    var query by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf(UnifiedSearchScope.ALL) }
    var results by remember { mutableStateOf(UnifiedSearchResults()) }
    var appleChannels by remember { mutableStateOf<List<PodcastChannel>>(emptyList()) }
    var isAppleLoading by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(query, channels, allEpisodes, bookmarks, radios) {
        if (query.trim().isBlank()) {
            results = UnifiedSearchResults()
            appleChannels = emptyList()
            isAppleLoading = false
            return@LaunchedEffect
        }
        delay(180L)
        results = UnifiedSearchEngine.searchLocal(
            context = context,
            query = query,
            channels = channels,
            episodes = allEpisodes,
            bookmarks = bookmarks,
            radios = radios
        )
        if (query.trim().length >= 3) {
            isAppleLoading = true
            try {
                appleChannels = UnifiedSearchEngine.searchAppleCatalog(query)
            } finally {
                isAppleLoading = false
            }
        } else {
            appleChannels = emptyList()
            isAppleLoading = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CleanSurface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { BottomSheetDefaults.DragHandle(color = CleanOutline.copy(alpha = 0.3f)) },
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .padding(horizontal = 18.dp)
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Pesquisa Global",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = CleanTextPrimary
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar", tint = CleanTextSecondary)
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .testTag("global_search_input"),
                placeholder = { Text("Canais, episódios, transcrições, marcadores, rádios...") },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = CleanPrimary) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Limpar")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UnifiedSearchScope.entries.forEach { item ->
                    FilterChip(
                        selected = scope == item,
                        onClick = { scope = item },
                        label = { Text(item.label, fontSize = 12.sp) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (query.trim().isBlank()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Icon(Icons.Default.TravelExplore, null, tint = CleanPrimary.copy(alpha = 0.6f), modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Pesquise em toda a sua biblioteca e no diretório Apple",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = CleanTextPrimary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Inclui transcrições guardadas com salto direto para o momento exato.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CleanTextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val showTranscripts = scope == UnifiedSearchScope.ALL || scope == UnifiedSearchScope.TRANSCRIPTS
                    val showEpisodes = scope == UnifiedSearchScope.ALL || scope == UnifiedSearchScope.EPISODES
                    val showChannels = scope == UnifiedSearchScope.ALL || scope == UnifiedSearchScope.CHANNELS
                    val showBookmarks = scope == UnifiedSearchScope.ALL || scope == UnifiedSearchScope.BOOKMARKS
                    val showRadios = scope == UnifiedSearchScope.ALL || scope == UnifiedSearchScope.RADIOS

                    if (showTranscripts && results.transcriptHits.isNotEmpty()) {
                        item { SearchGroupHeader("Transcrições IA (${results.transcriptHits.size})") }
                        items(results.transcriptHits.distinctBy { "${it.episodeId}_${it.jumpTimestampMs}" }, key = { "tr_${it.episodeId}_${it.jumpTimestampMs}" }) { hit ->
                            TranscriptHitCard(
                                hit = hit,
                                onJump = {
                                    val ep = hit.episode
                                    if (ep != null) {
                                        NavigationStagingCache.stageEpisode(ep)
                                        viewModel.playEpisode(ep, forceFull = true, initialPosition = hit.jumpTimestampMs)
                                        onDismiss()
                                    }
                                }
                            )
                        }
                    }

                    if (showEpisodes && results.episodes.isNotEmpty()) {
                        item { SearchGroupHeader("Episódios (${results.episodes.size})") }
                        items(results.episodes.distinctBy { it.id }, key = { "ep_${it.id}" }) { ep ->
                            SearchEpisodeRow(
                                episode = ep,
                                onPlay = {
                                    NavigationStagingCache.stageEpisode(ep)
                                    onPlayEpisode(ep)
                                    onDismiss()
                                },
                                onDetail = {
                                    NavigationStagingCache.stageEpisode(ep)
                                    onDismiss()
                                    onEpisodeDetail(ep)
                                }
                            )
                        }
                    }

                    if (showChannels && results.channels.isNotEmpty()) {
                        item { SearchGroupHeader("Seus Canais (${results.channels.size})") }
                        items(results.channels.distinctBy { it.feedUrl }, key = { "ch_${it.feedUrl}" }) { ch ->
                            SearchChannelRow(channel = ch, badge = "Biblioteca") {
                                NavigationStagingCache.stageChannel(ch)
                                onDismiss()
                                onNavigateToChannelDetails(ch.feedUrl)
                            }
                        }
                    }

                    if (showBookmarks && results.bookmarkHits.isNotEmpty()) {
                        item { SearchGroupHeader("Marcadores (${results.bookmarkHits.size})") }
                        items(results.bookmarkHits.distinctBy { "${it.id}_${it.timestampMs}" }, key = { "bm_${it.id}_${it.timestampMs}" }) { bookmark ->
                            SearchBookmarkRow(bookmark = bookmark) {
                                viewModel.playBookmark(bookmark)
                                onDismiss()
                            }
                        }
                    }

                    if (showRadios && results.radios.isNotEmpty()) {
                        item { SearchGroupHeader("Rádios (${results.radios.size})") }
                        items(results.radios.distinctBy { it.id }, key = { "rad_${it.id}" }) { radio ->
                            SearchRadioRow(radio = radio) {
                                viewModel.playRadio(radio.name, radio.streamUrl)
                                onDismiss()
                            }
                        }
                    }

                    if (showChannels && (isAppleLoading || appleChannels.isNotEmpty())) {
                        item {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SearchGroupHeader("Apple Podcasts")
                                if (isAppleLoading) CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            }
                        }
                        items(appleChannels.distinctBy { it.feedUrl }, key = { "ap_${it.feedUrl}" }) { ch ->
                            SearchChannelRow(channel = ch, badge = "Apple") {
                                NavigationStagingCache.stageChannel(ch)
                                onDismiss()
                                onNavigateToChannelDetails(ch.feedUrl)
                            }
                        }
                    }

                    val hasVisible = (showTranscripts && results.transcriptHits.isNotEmpty()) ||
                        (showEpisodes && results.episodes.isNotEmpty()) ||
                        (showChannels && (results.channels.isNotEmpty() || appleChannels.isNotEmpty())) ||
                        (showBookmarks && results.bookmarkHits.isNotEmpty()) ||
                        (showRadios && results.radios.isNotEmpty())

                    if (!hasVisible && !isAppleLoading) {
                        item {
                            Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                                Text("Sem resultados para \"$query\"", color = CleanTextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchGroupHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Black,
        color = CleanPrimary,
        letterSpacing = 0.8.sp,
        modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun TranscriptHitCard(hit: TranscriptSearchHit, onJump: () -> Unit) {
    Surface(
        onClick = onJump,
        shape = RoundedCornerShape(14.dp),
        color = CleanBackground,
        border = BorderStroke(1.dp, IndustrialAI.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(hit.episodeTitle, fontWeight = FontWeight.Bold, color = CleanTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (hit.jumpTimestampMs > 0L) {
                    Surface(shape = RoundedCornerShape(8.dp), color = IndustrialAI.copy(alpha = 0.14f)) {
                        Text(
                            text = "Ir para ${UnifiedSearchEngine.formatTimestampMs(hit.jumpTimestampMs)}",
                            color = IndustrialAI,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Text(hit.snippet, style = MaterialTheme.typography.bodySmall, color = CleanTextSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SearchEpisodeRow(episode: PodcastEpisode, onPlay: () -> Unit, onDetail: () -> Unit) {
    Surface(
        onClick = onDetail,
        shape = RoundedCornerShape(14.dp),
        color = CleanBackground,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = episode.creatorAvatar,
                contentDescription = episode.title,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(episode.title, fontWeight = FontWeight.SemiBold, color = CleanTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${episode.creatorName} · ${episode.fullDuration}", style = MaterialTheme.typography.labelSmall, color = CleanTextSecondary, maxLines = 1)
            }
            IconButton(onClick = onPlay, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.PlayArrow, contentDescription = "Reproduzir", tint = CleanPrimary)
            }
        }
    }
}

@Composable
private fun SearchChannelRow(channel: PodcastChannel, badge: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = CleanBackground,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = channel.displayImageUrl,
                contentDescription = channel.title,
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(channel.title, fontWeight = FontWeight.SemiBold, color = CleanTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(channel.category, style = MaterialTheme.typography.labelSmall, color = CleanTextSecondary, maxLines = 1)
            }
            Surface(shape = RoundedCornerShape(8.dp), color = CleanPrimary.copy(alpha = 0.1f)) {
                Text(badge, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CleanPrimary, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun SearchBookmarkRow(bookmark: Bookmark, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = CleanBackground,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Bookmark, null, tint = CleanPrimary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(bookmark.note.ifBlank { bookmark.title }, fontWeight = FontWeight.SemiBold, color = CleanTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${bookmark.episodeTitle} · ${UnifiedSearchEngine.formatTimestampMs(bookmark.timestampMs)}", style = MaterialTheme.typography.labelSmall, color = CleanTextSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
private fun SearchRadioRow(radio: RadioStationEntity, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = CleanBackground,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Radio, null, tint = CleanLiveRed, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(radio.name, fontWeight = FontWeight.SemiBold, color = CleanTextPrimary, maxLines = 1)
                Text("${radio.region} · ${radio.category}", style = MaterialTheme.typography.labelSmall, color = CleanTextSecondary, maxLines = 1)
            }
            Icon(Icons.Default.PlayArrow, contentDescription = "Ouvir rádio", tint = CleanPrimary)
        }
    }
}
