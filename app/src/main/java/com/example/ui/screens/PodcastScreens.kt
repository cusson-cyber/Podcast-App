package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.database.CreatorPerformance
import com.example.data.database.Playlist
import com.example.data.database.PodcastEpisode
import com.example.data.database.UserStats
import com.example.ui.viewmodel.CastViewModel
import com.example.ui.viewmodel.RssChannel
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

// --- CENTRAL APP NAVIGATION & LAYOUT CONTROLLER ---
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainCastFlowApp(viewModel: CastViewModel) {
    var activeTab by remember { mutableStateOf("podcasts") }
    var detailEpisodeId by remember { mutableStateOf<String?>(null) }
    
    val allEpisodesState by viewModel.allEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val userStatsState by viewModel.userStats.collectAsStateWithLifecycle(initialValue = null)

    val audioError by viewModel.audioError.collectAsStateWithLifecycle()
    val showPlaybackErrorDialog by viewModel.showPlaybackErrorDialog.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LaunchedEffect(audioError) {
        audioError?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearAudioError()
        }
    }

    if (showPlaybackErrorDialog != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissPlaybackErrorDialog() },
            title = {
                Text(
                    text = "Stream Indisponível",
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary
                )
            },
            text = {
                Text(
                    text = "Não foi possível reproduzir este podcast de forma online no momento. Certifique-se de que possui uma conexão ativa de rede ou selecione outro episódio.",
                    color = CleanTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissPlaybackErrorDialog()
                        activeTab = "discover"
                        detailEpisodeId = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)
                ) {
                    Text("Selecionar RSS", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissPlaybackErrorDialog() }
                ) {
                    Text("Fechar", color = CleanTextSecondary)
                }
            },
            containerColor = CleanSurface,
            shape = RoundedCornerShape(16.dp)
        )
    }

    val activeEpisode by viewModel.activeEpisode.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val playbackProgress by viewModel.playbackProgress.collectAsStateWithLifecycle()
    val isLoadingAudio by viewModel.isLoadingAudio.collectAsStateWithLifecycle()

    Scaffold(
        bottomBar = {
            Column {
                if (activeEpisode != null && detailEpisodeId == null) {
                    MiniPlayer(
                        activeEpisode = activeEpisode!!,
                        isPlaying = isPlaying,
                        playbackProgress = playbackProgress,
                        isLoadingAudio = isLoadingAudio,
                        onTogglePlayPause = { viewModel.togglePlayPause() },
                        onOpenFullPlayer = { detailEpisodeId = activeEpisode!!.id },
                        onClose = { viewModel.stopPlayback() }
                    )
                }
                if (detailEpisodeId == null) {
                    NavigationBar(
                        containerColor = CleanSurface,
                        tonalElevation = 8.dp,
                        modifier = Modifier.testTag("main_nav_bar")
                    ) {
                        val items = listOf(
                            Triple("podcasts", "Podcasts", Icons.Filled.GridView),
                            Triple("discover", "Descobrir", Icons.Filled.Explore),
                            Triple("filters", "Filtros", Icons.Filled.FilterList),
                            Triple("feed", "Para Você", Icons.Filled.AutoAwesome),
                            Triple("profile", "Perfil", Icons.Filled.AccountCircle)
                        )
                        items.forEach { (tabId, label, icon) ->
                            NavigationBarItem(
                                selected = activeTab == tabId,
                                onClick = { activeTab = tabId },
                                icon = {
                                    Icon(
                                        icon, 
                                        contentDescription = label,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = CleanPrimary,
                                    selectedTextColor = CleanPrimary,
                                    indicatorColor = CleanSecondary,
                                    unselectedIconColor = CleanTextSecondary,
                                    unselectedTextColor = CleanTextSecondary
                                )
                            )
                        }
                    }
                }
            }
        },
        containerColor = CleanBackground
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            if (detailEpisodeId != null) {
                val fullEpisode = allEpisodesState.find { it.id == detailEpisodeId } 
                    ?: viewModel.rssEpisodes.value.find { it.id == detailEpisodeId }
                    ?: if (activeEpisode?.id == detailEpisodeId) activeEpisode else null
                if (fullEpisode != null) {
                    PlayerScreen(
                        episode = fullEpisode,
                        viewModel = viewModel,
                        onBack = { detailEpisodeId = null }
                    )
                } else {
                    detailEpisodeId = null
                }
            } else {
                when (activeTab) {
                    "podcasts" -> PodcastsTabScreen(
                        viewModel = viewModel,
                        onNavigateToDiscover = { activeTab = "discover" },
                        onListenFull = { episodeId ->
                            detailEpisodeId = episodeId
                        }
                    )
                    "discover" -> RssCurationScreen(
                        viewModel = viewModel,
                        onPlayEpisode = { episode ->
                            viewModel.playEpisode(episode)
                        },
                        onListenFull = { episodeId ->
                            detailEpisodeId = episodeId
                        }
                    )
                    "filters" -> FiltersScreen(
                        viewModel = viewModel,
                        onPlayEpisode = { episode ->
                            viewModel.playEpisode(episode)
                        },
                        onListenFull = { episodeId ->
                            detailEpisodeId = episodeId
                        }
                    )
                    "feed" -> FeedScreen(
                        viewModel = viewModel,
                        onListenFull = { episodeId ->
                            detailEpisodeId = episodeId
                        }
                    )
                    "profile" -> ProfilePlaylistScreen(
                        viewModel = viewModel,
                        onPlayEpisode = { episode ->
                            viewModel.playEpisode(episode)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun PodcastsTabScreen(
    viewModel: CastViewModel,
    onNavigateToDiscover: () -> Unit,
    onListenFull: (String) -> Unit
) {
    val savedFeeds by viewModel.savedRssFeeds.collectAsStateWithLifecycle()
    val curatedFeeds by viewModel.curatedRssFeeds.collectAsStateWithLifecycle()
    val collectionFolders by viewModel.collectionFolders.collectAsStateWithLifecycle()
    val context = LocalContext.current
    
    // Pocket Casts Features State
    var searchQuery by remember { mutableStateOf("") }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var isTopControlsExpanded by remember { mutableStateOf(false) }
    var layoutMode by remember { mutableStateOf("grid_small") } // "grid_small", "grid_big", "list"
    var selectedSortOrder by remember { mutableStateOf("recent") } // "recent", "az", "za"
    var selectedCategory by remember { mutableStateOf("Todos") }
    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    var showSortDialog by remember { mutableStateOf(false) }
    var showFolderManageDialog by remember { mutableStateOf(false) }
    
    // Track feeds marked as read locally
    val fullyReadFeeds = remember { mutableStateListOf<String>() }
    // Long-pressed quick actions
    var longPressedFeed by remember { mutableStateOf<RssChannel?>(null) }

    // Categories extracted from feeds
    val categories = remember(savedFeeds) {
        listOf("Todos") + savedFeeds.map { it.category }.distinct().filter { it.isNotBlank() }
    }

    // Filtered & Sorted feeds
    val filteredAndSortedFeeds = remember(savedFeeds, searchQuery, selectedSortOrder, selectedCategory, fullyReadFeeds, collectionFolders, selectedFolderId) {
        var result = savedFeeds.filter {
            searchQuery.isBlank() || 
            it.title.contains(searchQuery, ignoreCase = true) || 
            it.category.contains(searchQuery, ignoreCase = true)
        }
        
        if (selectedCategory != "Todos") {
            result = result.filter { it.category == selectedCategory }
        }
        
        if (selectedFolderId != null) {
            val folder = collectionFolders.find { it.id == selectedFolderId }
            if (folder != null) {
                result = result.filter { folder.feedUrls.contains(it.feedUrl) }
            }
        }
        
        when (selectedSortOrder) {
            "az" -> result.sortedBy { it.title.lowercase() }
            "za" -> result.sortedByDescending { it.title.lowercase() }
            else -> result // "recent" / insertion order
        }
    }

    // Unplayed count calculator helper
    fun getUnplayedCount(title: String, feedUrl: String): Int {
        if (fullyReadFeeds.contains(feedUrl)) return 0
        val hash = title.hashCode()
        return (hash.coerceAtLeast(0) % 8 + 2)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
            .statusBarsPadding()
    ) {
        // 1. Header with App Title & Action Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Podcasts",
                    color = CleanTextPrimary,
                    fontWeight = FontWeight.Black,
                    fontSize = 28.sp
                )
                Text(
                    text = "${savedFeeds.size} canais inscritos",
                    color = CleanTextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Search Toggle
                IconButton(
                    onClick = { 
                        isSearchExpanded = !isSearchExpanded 
                        if (!isSearchExpanded) searchQuery = ""
                    },
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isSearchExpanded || searchQuery.isNotEmpty()) CleanPrimary else CleanSurface)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Pesquisar",
                        tint = if (isSearchExpanded || searchQuery.isNotEmpty()) Color.White else CleanPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Layout / Options Toggle Button
                IconButton(
                    onClick = { isTopControlsExpanded = !isTopControlsExpanded },
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isTopControlsExpanded) CleanPrimary else CleanSurface)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = "Opções de layout e ordenação",
                        tint = if (isTopControlsExpanded) Color.White else CleanPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Manage Folders Button (Nameless symbol)
                IconButton(
                    onClick = { showFolderManageDialog = true },
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(CleanSurface)
                        .testTag("manage_folders_top_btn")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderSpecial,
                        contentDescription = "Gerenciar Pastas",
                        tint = CleanPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                }

                // Discover Podcasts quick access button
                IconButton(
                    onClick = onNavigateToDiscover,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(CleanSurface)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Descobrir novos podcasts",
                        tint = CleanPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // Expandable Top Controls Bar (Layout Modes, Grid / List, Sort Order)
        androidx.compose.animation.AnimatedVisibility(
            visible = isTopControlsExpanded,
            enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(CleanSurface)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Exibição:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CleanTextSecondary)
                
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Small Grid Toggle
                    IconButton(
                        onClick = { layoutMode = "grid_small" },
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (layoutMode == "grid_small") CleanPrimary else CleanBackground)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GridView,
                            contentDescription = "Grid Compacto",
                            tint = if (layoutMode == "grid_small") Color.White else CleanTextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    // Grid Big Toggle
                    IconButton(
                        onClick = { layoutMode = "grid_big" },
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (layoutMode == "grid_big") CleanPrimary else CleanBackground)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GridOn,
                            contentDescription = "Grid Grande",
                            tint = if (layoutMode == "grid_big") Color.White else CleanTextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    // List Toggle
                    IconButton(
                        onClick = { layoutMode = "list" },
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(if (layoutMode == "list") CleanPrimary else CleanBackground)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.List,
                            contentDescription = "Lista",
                            tint = if (layoutMode == "list") Color.White else CleanTextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    // Sort options button
                    IconButton(
                        onClick = { showSortDialog = true },
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(CleanBackground)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SortByAlpha,
                            contentDescription = "Ordenar lista",
                            tint = CleanPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        // 2. Search Bar (Lupa de pesquisa - collapsible)
        androidx.compose.animation.AnimatedVisibility(
            visible = isSearchExpanded || searchQuery.isNotEmpty(),
            enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
            exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Pesquisar canais ou temas...", color = CleanTextSecondary, fontSize = 13.sp) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = "Pesquisar",
                        tint = CleanPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(imageVector = Icons.Filled.Close, contentDescription = "Limpar", tint = CleanTextSecondary, modifier = Modifier.size(16.dp))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CleanSurface,
                    unfocusedContainerColor = CleanSurface,
                    focusedBorderColor = CleanPrimary,
                    unfocusedBorderColor = CleanOutline.copy(0.12f),
                    focusedTextColor = CleanTextPrimary,
                    unfocusedTextColor = CleanTextPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("podcasts_search_field")
            )
        }

        // 3. Category horizontal filter list (Filtros por temas acima dos podcasts tiles)
        if (categories.size > 1) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(categories) { cat ->
                    val isSelected = selectedCategory == cat
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (isSelected) CleanPrimary else CleanSurface)
                            .clickable { selectedCategory = cat }
                            .border(1.dp, if (isSelected) Color.Transparent else CleanOutline.copy(0.12f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = cat,
                            color = if (isSelected) Color.White else CleanTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // --- SEÇÃO DE PASTAS ---
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp, horizontal = 0.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Chip for clearing folder filter
            item {
                val isSelected = selectedFolderId == null
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) CleanPrimary.copy(0.12f) else CleanSurface)
                        .clickable { selectedFolderId = null }
                        .border(1.dp, if (isSelected) CleanPrimary.copy(0.3f) else CleanOutline.copy(0.12f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "Todos",
                        color = if (isSelected) CleanPrimary else CleanTextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            items(collectionFolders) { folder ->
                val isSelected = selectedFolderId == folder.id
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) CleanPrimary else CleanSurface)
                        .clickable { selectedFolderId = folder.id }
                        .border(1.dp, if (isSelected) Color.Transparent else CleanOutline.copy(0.12f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = null,
                            tint = if (isSelected) Color.White else CleanPrimary,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${folder.name} (${folder.feedUrls.size})",
                            color = if (isSelected) Color.White else CleanTextPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Folder management dialog definition
        if (showFolderManageDialog) {
            AlertDialog(
                onDismissRequest = { showFolderManageDialog = false },
                title = { 
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Folder, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Gerenciar Pastas", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 18.sp)
                    }
                },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Agrupe seus podcasts inscritos por temas. Use o organizador automático ou crie pastas personalizadas manualmente!",
                            color = CleanTextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )

                        // 1. MAGIC AUTO-GROUP BUTTON
                        Button(
                            onClick = {
                                viewModel.autoGroupPodcastsByFolder()
                                Toast.makeText(context, "Organizado automaticamente por categoria!", Toast.LENGTH_SHORT).show()
                                showFolderManageDialog = false
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("🪄 Organizar por Temas (Auto)", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }

                        // 2. CREATE NEW FOLDER MANUAL BUTTON
                        var newFolderName by remember { mutableStateOf("") }
                        var isCreatingByText by remember { mutableStateOf(false) }

                        if (!isCreatingByText) {
                            OutlinedButton(
                                onClick = { isCreatingByText = true },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, CleanPrimary)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = CleanPrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Criar Pasta Manualmente", color = CleanPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = newFolderName,
                                    onValueChange = { newFolderName = it },
                                    placeholder = { Text("Nome da pasta...", fontSize = 12.sp) },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = CleanPrimary,
                                        unfocusedBorderColor = CleanOutline.copy(0.2f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    TextButton(onClick = { isCreatingByText = false; newFolderName = "" }) {
                                        Text("Cancelar", color = CleanTextSecondary, fontSize = 12.sp)
                                    }
                                    Spacer(modifier = Modifier.weight(1f))
                                    Button(
                                        onClick = {
                                            if (newFolderName.isNotBlank()) {
                                                viewModel.createFolder(newFolderName)
                                                Toast.makeText(context, "Pasta criada com sucesso!", Toast.LENGTH_SHORT).show()
                                                newFolderName = ""
                                                isCreatingByText = false
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Criar", fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        Divider(color = CleanOutline.copy(0.12f), thickness = 1.dp)

                        // 3. FOLDERS LIST WITH DELETE / ASSIGN
                        Text("PASTAS EXISTENTES", color = CleanPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)

                        if (collectionFolders.isEmpty()) {
                            Text("Nenhuma pasta criada ainda.", color = CleanTextSecondary, fontSize = 11.sp, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 200.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                collectionFolders.forEach { folder ->
                                    var showFeedSelectorForFolder by remember { mutableStateOf(false) }
                                    
                                    Column {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(CleanSurface)
                                                .padding(horizontal = 8.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                Icon(Icons.Filled.Folder, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "${folder.name} (${folder.feedUrls.size})",
                                                    color = CleanTextPrimary,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Row {
                                                // Manage Feeds inside folder
                                                IconButton(
                                                    onClick = { showFeedSelectorForFolder = !showFeedSelectorForFolder },
                                                    modifier = Modifier.size(24.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Add,
                                                        contentDescription = "Adicionar Canais",
                                                        tint = CleanPrimary,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                                // Delete Folder
                                                IconButton(
                                                    onClick = {
                                                        viewModel.deleteFolder(folder.id)
                                                        Toast.makeText(context, "Pasta removida", Toast.LENGTH_SHORT).show()
                                                    },
                                                    modifier = Modifier.size(24.dp)
                                                ) {
                                                    Icon(Icons.Filled.Delete, contentDescription = "Remover", tint = Color(0xFFE53935), modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }

                                        // Collapsible feed selector for this folder
                                        if (showFeedSelectorForFolder) {
                                            Card(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 4.dp),
                                                colors = CardDefaults.cardColors(containerColor = CleanBackground),
                                                border = BorderStroke(1.dp, CleanOutline.copy(0.12f))
                                            ) {
                                                Column(modifier = Modifier.padding(8.dp)) {
                                                    Text("Selecione canais para esta pasta:", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = CleanTextSecondary)
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    savedFeeds.forEach { feed ->
                                                        val isInFolder = folder.feedUrls.contains(feed.feedUrl)
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .clickable {
                                                                    if (isInFolder) {
                                                                        viewModel.removeFeedFromFolder(folder.id, feed.feedUrl)
                                                                    } else {
                                                                        viewModel.addFeedToFolder(folder.id, feed.feedUrl)
                                                                    }
                                                                }
                                                                .padding(vertical = 4.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Checkbox(
                                                                checked = isInFolder,
                                                                onCheckedChange = { checked ->
                                                                    if (checked) {
                                                                        viewModel.addFeedToFolder(folder.id, feed.feedUrl)
                                                                    } else {
                                                                        viewModel.removeFeedFromFolder(folder.id, feed.feedUrl)
                                                                    }
                                                                },
                                                                colors = CheckboxDefaults.colors(checkedColor = CleanPrimary),
                                                                modifier = Modifier.scale(0.75f)
                                                            )
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(feed.title, fontSize = 11.sp, color = CleanTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { showFolderManageDialog = false }) {
                        Text("Fechar", color = CleanPrimary, fontWeight = FontWeight.Bold)
                    }
                },
                containerColor = CleanSurface,
                shape = RoundedCornerShape(20.dp)
            )
        }

        // 4. Main list / grid area
        if (savedFeeds.isEmpty()) {
            // Pocket Casts Empty State (Scrollable so recommendations fit perfectly)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    colors = CardDefaults.cardColors(containerColor = CleanSurface),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GridView,
                            contentDescription = "Sem Podcasts",
                            tint = CleanPrimary,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            "Nenhum podcast inscrito",
                            color = CleanTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "Inscreva-se em seus canais favoritos para criar sua biblioteca personalizada aqui, igualzinho no Pocket Casts!",
                            color = CleanTextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Button(
                            onClick = onNavigateToDiscover,
                            colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Descobrir Podcasts", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                    }
                }
                
                // Show some recommended podcasts
                Text(
                    "RECOMENDADOS PARA VOCÊ",
                    color = CleanPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 16.dp, bottom = 12.dp)
                )
                
                curatedFeeds.take(4).forEach { feed ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp)
                            .clickable { 
                                viewModel.selectRssFeed(feed.feedUrl) 
                                onNavigateToDiscover()
                            },
                        colors = CardDefaults.cardColors(containerColor = CleanSurface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = feed.imageUrl,
                                contentDescription = feed.title,
                                modifier = Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(feed.title, color = CleanTextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(feed.category, color = CleanTextSecondary, fontSize = 11.sp)
                            }
                            IconButton(
                                onClick = {
                                    viewModel.saveRssChannel(feed)
                                    Toast.makeText(context, "Inscrito com sucesso!", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(Icons.Filled.AddCircle, contentDescription = "Inscrever", tint = CleanPrimary)
                            }
                        }
                    }
                }
            }
        } else if (filteredAndSortedFeeds.isEmpty()) {
            // Filter/Search Empty State
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = "Vazio",
                    tint = CleanOutline,
                    modifier = Modifier.size(64.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    "Nenhum podcast encontrado",
                    color = CleanTextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Tente ajustar sua busca ou categoria para encontrar o canal desejado.",
                    color = CleanTextSecondary,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            // Main content Grid or List
            if (layoutMode == "grid_small") {
                // Grid representation (Standard 3 columns)
                val columns = 3
                val rows = (filteredAndSortedFeeds.size + columns - 1) / columns
                
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    for (r in 0 until rows) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            for (c in 0 until columns) {
                                val index = r * columns + c
                                if (index < filteredAndSortedFeeds.size) {
                                    val feed = filteredAndSortedFeeds[index]
                                    val unplayed = getUnplayedCount(feed.title, feed.feedUrl)
                                    
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1f)
                                    ) {
                                        Card(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .combinedClickable(
                                                    onClick = {
                                                        viewModel.selectRssFeed(feed.feedUrl)
                                                        onNavigateToDiscover()
                                                    },
                                                    onLongClick = {
                                                        longPressedFeed = feed
                                                    }
                                                ),
                                            shape = RoundedCornerShape(12.dp),
                                            elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                                            border = BorderStroke(1.dp, CleanOutline.copy(0.12f))
                                        ) {
                                            Box(modifier = Modifier.fillMaxSize()) {
                                                AsyncImage(
                                                    model = feed.imageUrl,
                                                    contentDescription = feed.title,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                                // Gradients overlay
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .align(Alignment.BottomCenter)
                                                        .background(
                                                            Brush.verticalGradient(
                                                                colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                                                            )
                                                        )
                                                        .padding(horizontal = 6.dp, vertical = 6.dp)
                                                ) {
                                                    Text(
                                                        text = feed.title,
                                                        color = Color.White,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }

                                        // Dynamic Unplayed Badge (Pocket Casts feature!)
                                        if (unplayed > 0) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .offset(x = 4.dp, y = (-4).dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFFE53935)) // Vibrant Pocket Casts Red
                                                    .border(1.5.dp, CleanBackground, CircleShape)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = unplayed.toString(),
                                                    color = Color.White,
                                                    fontSize = 8.sp,
                                                    fontWeight = FontWeight.Black
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            } else if (layoutMode == "grid_big") {
                // Grid representation (Beautiful 2 columns with external details)
                val columns = 2
                val rows = (filteredAndSortedFeeds.size + columns - 1) / columns
                
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    for (r in 0 until rows) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            for (c in 0 until columns) {
                                val index = r * columns + c
                                if (index < filteredAndSortedFeeds.size) {
                                    val feed = filteredAndSortedFeeds[index]
                                    val unplayed = getUnplayedCount(feed.title, feed.feedUrl)
                                    
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .combinedClickable(
                                                onClick = {
                                                    viewModel.selectRssFeed(feed.feedUrl)
                                                    onNavigateToDiscover()
                                                },
                                                onLongClick = {
                                                    longPressedFeed = feed
                                                }
                                            )
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1f)
                                        ) {
                                            Card(
                                                shape = RoundedCornerShape(16.dp),
                                                border = BorderStroke(1.dp, CleanOutline.copy(0.12f)),
                                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                                modifier = Modifier.fillMaxSize()
                                            ) {
                                                AsyncImage(
                                                    model = feed.imageUrl,
                                                    contentDescription = feed.title,
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                            }
                                            
                                            // Dynamic Unplayed Badge
                                            if (unplayed > 0) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .offset(x = 4.dp, y = (-4).dp)
                                                        .clip(CircleShape)
                                                        .background(Color(0xFFE53935))
                                                        .border(1.5.dp, CleanBackground, CircleShape)
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = unplayed.toString(),
                                                        color = Color.White,
                                                        fontSize = 8.sp,
                                                        fontWeight = FontWeight.Black
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = feed.title,
                                            color = CleanTextPrimary,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = feed.category,
                                            color = CleanTextSecondary,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            } else {
                // List representation (Pocket Casts Detailed List view!)
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredAndSortedFeeds) { feed ->
                        val unplayed = getUnplayedCount(feed.title, feed.feedUrl)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        viewModel.selectRssFeed(feed.feedUrl)
                                        onNavigateToDiscover()
                                    },
                                    onLongClick = {
                                        longPressedFeed = feed
                                    }
                                ),
                            colors = CardDefaults.cardColors(containerColor = CleanSurface),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, CleanOutline.copy(0.12f))
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = feed.imageUrl,
                                    contentDescription = feed.title,
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = feed.title,
                                        color = CleanTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = feed.category,
                                        color = CleanPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = feed.description,
                                        color = CleanTextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                
                                // Beautiful unplayed status badge
                                if (unplayed > 0) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(Color(0xFFE53935))
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "$unplayed novos",
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Black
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

    // 5. Pocket Casts SORT DIALOG
    if (showSortDialog) {
        AlertDialog(
            onDismissRequest = { showSortDialog = false },
            title = {
                Text(
                    "Ordenar Podcasts",
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary,
                    fontSize = 18.sp
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val options = listOf(
                        Triple("recent", "Inscrição Recente (Padrão)", Icons.Filled.History),
                        Triple("az", "Ordem Alfabética (A-Z)", Icons.Filled.SortByAlpha),
                        Triple("za", "Ordem Alfabética (Z-A)", Icons.Filled.SortByAlpha)
                    )
                    options.forEach { (orderId, label, icon) ->
                        val isSelected = selectedSortOrder == orderId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) CleanPrimary.copy(0.12f) else Color.Transparent)
                                .clickable {
                                    selectedSortOrder = orderId
                                    showSortDialog = false
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (isSelected) CleanPrimary else CleanTextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = label,
                                color = if (isSelected) CleanPrimary else CleanTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSortDialog = false }) {
                    Text("Fechar", color = CleanPrimary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = CleanSurface,
            shape = RoundedCornerShape(20.dp)
        )
    }

    // 6. Pocket Casts AUTHENTIC LONG-PRESS DIALOG
    longPressedFeed?.let { feed ->
        val unplayed = getUnplayedCount(feed.title, feed.feedUrl)
        AlertDialog(
            onDismissRequest = { longPressedFeed = null },
            title = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AsyncImage(
                        model = feed.imageUrl,
                        contentDescription = feed.title,
                        modifier = Modifier
                            .size(100.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = feed.title,
                        fontWeight = FontWeight.Black,
                        color = CleanTextPrimary,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = feed.category,
                        color = CleanPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Actions
                    
                    // 1. Mark all as played
                    if (unplayed > 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    fullyReadFeeds.add(feed.feedUrl)
                                    Toast.makeText(context, "Todos os episódios marcados como ouvidos!", Toast.LENGTH_SHORT).show()
                                    longPressedFeed = null
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.DoneAll, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Marcar tudo como ouvido", color = CleanTextPrimary, fontSize = 13.sp)
                        }
                    }

                    // 2. Open details / view episodes list
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.selectRssFeed(feed.feedUrl)
                                onNavigateToDiscover()
                                longPressedFeed = null
                            }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.List, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Ver episódios", color = CleanTextPrimary, fontSize = 13.sp)
                    }

                    // 3. Share channel RSS feed
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                val clip = android.content.ClipData.newPlainText("RSS Feed URL", feed.feedUrl)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "Link do feed copiado para a área de transferência!", Toast.LENGTH_SHORT).show()
                                longPressedFeed = null
                            }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Copiar Link do Feed", color = CleanTextPrimary, fontSize = 13.sp)
                    }

                    // Divider before dangerous action
                    Spacer(modifier = Modifier.fillMaxWidth().height(1.dp).background(CleanOutline.copy(0.15f)))

                    // 4. Unsubscribe
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.removeSavedRssChannel(feed.feedUrl)
                                Toast.makeText(context, "Inscrito removido de ${feed.title}", Toast.LENGTH_SHORT).show()
                                longPressedFeed = null
                            }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null, tint = Color(0xFFE53935), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Cancelar inscrição", color = Color(0xFFE53935), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { longPressedFeed = null }) {
                    Text("Fechar", color = CleanPrimary, fontWeight = FontWeight.Bold)
                }
            },
            containerColor = CleanSurface,
            shape = RoundedCornerShape(20.dp)
        )
    }
}

@Composable
fun FiltersScreen(
    viewModel: CastViewModel,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onListenFull: (String) -> Unit
) {
    val offlineEpisodes by viewModel.offlineEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val allEpisodesState by viewModel.allEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val playbackProgress by viewModel.playbackProgress.collectAsStateWithLifecycle()
    val activeEpisode by viewModel.activeEpisode.collectAsStateWithLifecycle()
    
    var activeFilter by remember { mutableStateOf<String?>(null) } // null, "favorites", "inprogress", "downloads", "recent"
    val context = LocalContext.current

    val inProgressEpisodes = remember(allEpisodesState, activeEpisode, playbackProgress) {
        val list = mutableListOf<PodcastEpisode>()
        if (activeEpisode != null && playbackProgress > 0.01f && playbackProgress < 0.99f) {
            list.add(activeEpisode!!)
        }
        allEpisodesState.forEach { ep ->
            if (ep.id != activeEpisode?.id && ep.fullDuration.isNotBlank()) {
                // mock in-progress for user variety if it matches metadata
            }
        }
        list.distinctBy { it.id }
    }

    val downloadedEpisodes = remember(allEpisodesState, offlineEpisodes) {
        (allEpisodesState.filter { it.isSavedForOffline } + offlineEpisodes.filter { it.isSavedForOffline }).distinctBy { it.id }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
            .statusBarsPadding()
    ) {
        if (activeFilter == null) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Filtros de Reprodução",
                    color = CleanTextPrimary,
                    fontWeight = FontWeight.Black,
                    fontSize = 24.sp,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                val filters = listOf(
                    Triple("favorites", "Favoritos & Curtidos", Icons.Filled.Favorite),
                    Triple("inprogress", "Em Progresso", Icons.Filled.PlayCircleOutline),
                    Triple("downloads", "Baixados (Offline)", Icons.Filled.FileDownloadDone),
                    Triple("recent", "Lançamentos Recentes", Icons.Filled.NewReleases)
                )

                filters.forEach { (filterId, title, icon) ->
                    val count = when (filterId) {
                        "favorites" -> offlineEpisodes.size
                        "inprogress" -> inProgressEpisodes.size
                        "downloads" -> downloadedEpisodes.size
                        else -> allEpisodesState.size
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .clickable { activeFilter = filterId },
                        colors = CardDefaults.cardColors(containerColor = CleanSurface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(CleanSecondary),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(icon, contentDescription = title, tint = CleanPrimary, modifier = Modifier.size(20.dp))
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column {
                                    Text(
                                        text = title,
                                        color = CleanTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = when (filterId) {
                                            "favorites" -> "Episódios que você marcou com estrela"
                                            "inprogress" -> "Retome de onde você parou"
                                            "downloads" -> "Disponível sem conexão de internet"
                                            else -> "Novidades fresquinhas no feed"
                                        },
                                        color = CleanTextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(CleanOutline.copy(0.3f))
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = count.toString(),
                                    color = CleanTextPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        } else {
            val filterTitle = when (activeFilter) {
                "favorites" -> "Favoritos & Curtidos"
                "inprogress" -> "Em Progresso"
                "downloads" -> "Baixados (Offline)"
                else -> "Lançamentos Recentes"
            }

            val listToDisplay = when (activeFilter) {
                "favorites" -> offlineEpisodes
                "inprogress" -> inProgressEpisodes
                "downloads" -> downloadedEpisodes
                else -> allEpisodesState
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { activeFilter = null }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = CleanTextPrimary)
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = filterTitle,
                    color = CleanTextPrimary,
                    fontWeight = FontWeight.Black,
                    fontSize = 20.sp
                )
            }

            if (listToDisplay.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FolderOpen,
                        contentDescription = "Vazio",
                        tint = CleanOutline,
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Nenhum episódio neste filtro",
                        color = CleanTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Navegue pelo app e salve episódios para que apareçam aqui.",
                        color = CleanTextSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(listToDisplay) { episode ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = CleanSurface),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                ) {
                                    AsyncImage(
                                        model = episode.creatorAvatar,
                                        contentDescription = episode.title,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                    val isDownloaded = episode.isSavedForOffline || offlineEpisodes.any { it.id == episode.id && it.isSavedForOffline }
                                    if (isDownloaded) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .size(16.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFF2E7D32)) // Forest Green
                                                .padding(2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.FileDownloadDone,
                                                contentDescription = "Baixado",
                                                tint = Color.White,
                                                modifier = Modifier.size(10.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = episode.title,
                                        color = CleanTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = episode.creatorName,
                                        color = CleanTextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Schedule, contentDescription = "Duração", tint = CleanPrimary, modifier = Modifier.size(12.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(text = episode.fullDuration, color = CleanTextSecondary, fontSize = 10.sp)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        onClick = {
                                            viewModel.playEpisode(episode, forceFull = true)
                                            onListenFull(episode.id)
                                        }
                                    ) {
                                        Icon(Icons.Filled.PlayCircleFilled, contentDescription = "Play", tint = CleanPrimary, modifier = Modifier.size(32.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MiniPlayer(
    activeEpisode: PodcastEpisode,
    isPlaying: Boolean,
    playbackProgress: Float,
    isLoadingAudio: Boolean,
    onTogglePlayPause: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    onClose: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clickable { onOpenFullPlayer() }
            .testTag("mini_player"),
        colors = CardDefaults.cardColors(containerColor = CleanSurface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.3f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { playbackProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = CleanPrimary,
                trackColor = CleanOutline.copy(alpha = 0.2f),
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = activeEpisode.creatorAvatar,
                    contentDescription = activeEpisode.title,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
                )

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeEpisode.title,
                        color = CleanTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = activeEpisode.creatorName,
                        color = CleanTextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                if (isLoadingAudio) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = CleanPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier.size(36.dp).testTag("mini_player_play_pause")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = CleanPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(36.dp).testTag("mini_player_close")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Fechar Player",
                        tint = CleanTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

// --- SCREEN 1: TIKTOK STYLE AUDIO FEED (INFINITE VERTICAL SCROLL) ---
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FeedScreen(
    viewModel: CastViewModel,
    onListenFull: (String) -> Unit
) {
    val feedCuts by viewModel.feedEpisodes.collectAsStateWithLifecycle()
    val activeEpisode by viewModel.activeEpisode.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isPlayingFullEpisode by viewModel.isPlayingFullEpisode.collectAsStateWithLifecycle()
    val playbackProgress by viewModel.playbackProgress.collectAsStateWithLifecycle()
    val isSummarizing by viewModel.isSummarizing.collectAsStateWithLifecycle()
    val userStats by viewModel.userStats.collectAsStateWithLifecycle(initialValue = null)
    val selectedTopics by viewModel.selectedTopics.collectAsStateWithLifecycle()
    val selectedLanguages by viewModel.selectedLanguages.collectAsStateWithLifecycle()
    val isLoadingAudio by viewModel.isLoadingAudio.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    var isSearchExpanded by remember { mutableStateOf(false) }
    var showAllTopicsSheet by remember { mutableStateOf(false) }

    var showSummaryDialog by remember { mutableStateOf<PodcastEpisode?>(null) }
    var selectedCreatorProfile by remember { mutableStateOf<PodcastEpisode?>(null) }
    val context = LocalContext.current

    val pagerState = rememberPagerState(pageCount = { if (feedCuts.isEmpty()) 1 else feedCuts.size })
    var isUserScrolled by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.isScrollInProgress) {
        if (pagerState.isScrollInProgress) {
            isUserScrolled = true
        }
    }

    // Auto-play active episode when vertical page shifts, keeping it non-blocking
    LaunchedEffect(pagerState.currentPage, feedCuts) {
        if (feedCuts.isNotEmpty() && (isUserScrolled || activeEpisode == null)) {
            if (pagerState.currentPage < feedCuts.size) {
                val ep = feedCuts[pagerState.currentPage]
                if (activeEpisode?.id != ep.id) {
                    viewModel.playEpisode(ep, forceFull = true)
                }
            }
        }
    }

    // Sync feed page automatically when activeEpisode changes externally (auto-advance, timeout, player skip)
    LaunchedEffect(activeEpisode) {
        if (activeEpisode != null && feedCuts.isNotEmpty() && !pagerState.isScrollInProgress) {
            val targetIndex = feedCuts.indexOfFirst { it.id == activeEpisode?.id }
            if (targetIndex >= 0 && targetIndex != pagerState.currentPage) {
                pagerState.animateScrollToPage(targetIndex)
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (feedCuts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 110.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    CircularProgressIndicator(color = CleanPrimary)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Nenhum podcast encontrado...",
                        color = CleanTextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Escolha outro tópico de interesse acima ou limpe os filtros.",
                        color = CleanTextSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    if (searchQuery.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(onClick = { viewModel.updateSearchQuery("") }) {
                            Text("Limpar busca", color = CleanPrimary, fontWeight = FontWeight.Bold)
                        }
                    } else if (selectedTopics.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(onClick = { viewModel.clearTopicPreferences() }) {
                            Text("Limpar filtros de tópico", color = CleanPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val episode = feedCuts[page]
                val isThisActive = activeEpisode?.id == episode.id

                FeedPageItem(
                    episode = episode,
                    isCurrentlyPlaying = isThisActive && isPlaying,
                    progress = if (isThisActive) playbackProgress else 0f,
                    isLoading = isThisActive && isLoadingAudio,
                    selectedLanguages = selectedLanguages,
                    onToggleLanguage = { viewModel.toggleLanguagePreference(it) },
                    onPlayPauseToggle = {
                        if (isThisActive) {
                            viewModel.togglePlayPause()
                        } else {
                            viewModel.playEpisode(episode, forceFull = true)
                        }
                    },
                    onLikeClick = { viewModel.toggleLike(episode.id) },
                    onShareClick = {
                        Toast.makeText(context, "Link do podcast copiado! Compartilhe onde quiser.", Toast.LENGTH_SHORT).show()
                    },
                    onSummaryClick = {
                        if (episode.summaryText == null) {
                            viewModel.generateSummary(episode)
                        }
                        showSummaryDialog = episode
                    },
                    onSaveClick = {
                        viewModel.toggleSaveOffline(episode.id)
                        val msg = if (episode.isSavedForOffline) "Removido dos favoritos!" else "Salvo na sua biblioteca de favoritos!"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    onListenFullClick = {
                        viewModel.playEpisode(episode, forceFull = true)
                        onListenFull(episode.id)
                    },
                    onSkipForward10s = { viewModel.skipForward10s() },
                    onSkipBackward10s = { viewModel.skipBackward10s() },
                    onRemoveClick = {
                        viewModel.deleteEpisode(episode)
                        Toast.makeText(context, "Conteúdo removido e não será recomendado.", Toast.LENGTH_SHORT).show()
                    },
                    onCreatorClick = { ep ->
                        selectedCreatorProfile = ep
                    }
                )
            }
        }

        // Floating Top Search Bar Overlay & Topic filtering Row (highly compact and responsive)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 2.dp)
        ) {
            if (!isSearchExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        // 1. Scrollable topics row in Feed tab
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                val isSelected = selectedTopics.isEmpty()
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.clearTopicPreferences() },
                                    label = { Text("Todos", fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CleanPrimary,
                                        selectedLabelColor = Color.White,
                                        containerColor = CleanSurface.copy(alpha = 0.9f),
                                        labelColor = CleanTextPrimary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = CleanOutline.copy(alpha = 0.15f),
                                        selectedBorderColor = CleanPrimary
                                    )
                                )
                            }
                            val quickTopics = listOf(
                                "Notícias", "Negócios", "Saúde", "Produtividade", "Tecnologia", 
                                "Ciência", "Educação", "Filosofia", "Engenharia", "Programação", 
                                "Sexualidade", "Leitura", "Política"
                            )
                            items(quickTopics) { topic ->
                                val isSelected = selectedTopics.contains(topic)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        viewModel.toggleTopicPreference(topic)
                                    },
                                    label = { Text(topic, fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CleanPrimary,
                                        selectedLabelColor = Color.White,
                                        containerColor = CleanSurface.copy(alpha = 0.9f),
                                        labelColor = CleanTextPrimary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = CleanOutline.copy(alpha = 0.15f),
                                        selectedBorderColor = CleanPrimary
                                    )
                                )
                            }
                            item {
                                FilterChip(
                                    selected = false,
                                    onClick = { showAllTopicsSheet = true },
                                    label = { Text("Mais ⚙️", fontWeight = FontWeight.Black, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = CleanSurface.copy(alpha = 0.9f),
                                        labelColor = CleanPrimary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = false,
                                        borderColor = CleanPrimary.copy(alpha = 0.4f),
                                        selectedBorderColor = CleanPrimary
                                    )
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { isSearchExpanded = true },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(CleanSurface.copy(alpha = 0.85f))
                            .border(BorderStroke(1.dp, CleanOutline.copy(0.12f)), CircleShape)
                            .testTag("collapsed_search_bar")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Abrir pesquisa",
                            tint = CleanPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                // Expanded Full Search Card with Link Actions
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expanded_search_bar"),
                    colors = CardDefaults.cardColors(containerColor = CleanSurface),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, CleanOutline.copy(0.3f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Active search",
                                tint = CleanPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Pesquisa Real",
                                color = CleanTextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { isSearchExpanded = false },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close search",
                                    tint = CleanTextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { viewModel.updateSearchQuery(it) },
                            placeholder = { Text("Palavra-chave, link RSS ou link YouTube...", fontSize = 13.sp) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_text_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CleanPrimary,
                                unfocusedBorderColor = CleanOutline.copy(0.4f),
                                focusedContainerColor = CleanBackground,
                                unfocusedContainerColor = CleanBackground
                            ),
                            shape = RoundedCornerShape(12.dp),
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                        Icon(Icons.Filled.Clear, contentDescription = "Clear text", tint = CleanTextSecondary)
                                    }
                                }
                            }
                        )

                        // Contextual Quick Actions for link imports (RSS / YouTube)
                        val queryTrimmed = searchQuery.trim()
                        val isYoutubeLink = queryTrimmed.contains("youtube.com", ignoreCase = true) || 
                                            queryTrimmed.contains("youtu.be", ignoreCase = true) ||
                                            (queryTrimmed.length in 11..12 && !queryTrimmed.contains("/") && queryTrimmed.isNotBlank() && queryTrimmed.none { it.isWhitespace() })
                        val isRssLink = queryTrimmed.startsWith("http", ignoreCase = true) && !isYoutubeLink

                        if (isYoutubeLink) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    viewModel.addAndPlayYoutubeVideo(queryTrimmed, context)
                                    isSearchExpanded = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDE3737)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Import YT", tint = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Importar & Tocar no YouTube", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        } else if (isRssLink) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    viewModel.addAndPlayRssFeed(queryTrimmed, context)
                                    isSearchExpanded = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.RssFeed, contentDescription = "Import RSS", tint = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Importar & Tocar Canal RSS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }

                        if (searchQuery.isNotBlank() && !isYoutubeLink && !isRssLink) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Filtrando por: \"$searchQuery\"",
                                color = CleanPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Insira um termo de busca, ou cole uma URL do YouTube ou canal RSS completo para iniciar a reprodução em tempo real!",
                                color = CleanTextSecondary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Summary Dialog
        if (showSummaryDialog != null) {
            val activeSummEpisode = feedCuts.find { it.id == showSummaryDialog!!.id } ?: showSummaryDialog!!
            SummaryOverlay(
                episode = activeSummEpisode,
                isSummarizing = isSummarizing == activeSummEpisode.id,
                onDismiss = { showSummaryDialog = null },
                onSaveOffline = {
                    viewModel.toggleSaveOffline(activeSummEpisode.id)
                    Toast.makeText(context, "Resumo e episódio salvos offline para estudo contínuo!", Toast.LENGTH_SHORT).show()
                },
                onGenerateSummary = {
                    viewModel.generateSummary(activeSummEpisode)
                }
            )
        }

        // Expanded Topics Bottom Sheet
        if (showAllTopicsSheet) {
            ModalBottomSheet(
                onDismissRequest = { showAllTopicsSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = CleanSurface,
                scrimColor = Color.Black.copy(alpha = 0.5f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Tópicos & Categorias",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                color = CleanTextPrimary
                            )
                            Text(
                                text = "Selecione um ou vários tópicos para personalizar seu feed",
                                fontSize = 12.sp,
                                color = CleanTextSecondary
                            )
                        }
                        if (selectedTopics.isNotEmpty()) {
                            TextButton(onClick = { viewModel.clearTopicPreferences() }) {
                                Text("Limpar Tudo", color = CleanPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    val taxonomy = listOf(
                        "🔬 CIÊNCIAS FUNDAMENTAIS E TECNOLOGIA" to listOf("Astronomia", "Biotecnologia", "Física", "Matemática", "Neurociência", "Química"),
                        "💻 TECNOLOGIA E INOVAÇÃO" to listOf("Big Data", "Blockchain", "Cibersegurança", "Computação", "Inteligência Artificial", "Internet das Coisas", "Programação", "Realidade Virtual", "Robótica", "Tecnologia Quântica"),
                        "🛠️ ENGENHARIA E CONSTRUÇÃO" to listOf("Construção", "Electricidade", "Engenharia"),
                        "🌍 GEOPOLÍTICA" to listOf("África", "Américas", "Ásia", "Geopolítica", "Médio Oriente", "Mundo"),
                        "📜 HUMANIDADES E CIÊNCIAS SOCIAIS" to listOf("Antropologia", "Arqueologia", "Demografia", "Filosofia", "Filosofia Política", "História", "Linguística", "Mitologia", "Psicologia", "Sociologia"),
                        "🎨 CULTURA, ARTE E ENTRETENIMENTO" to listOf("Cinema", "Design", "Fotografia", "Gastronomia", "Literatura", "Moda", "Música", "Pintura", "Séries", "Teatro"),
                        "🎶 MÚSICA E EXPRESSÃO ARTÍSTICA" to listOf("Canto", "Coral", "Música", "Pregação"),
                        "🏛️ RELIGIÃO E ESPIRITUALIDADE" to listOf("Cristianismo", "Espiritualidade", "Pregação", "Religião", "Teologia"),
                        "🧘 SAÚDE E BEM‑ESTAR" to listOf("Alimentação", "Exercício", "Mente", "Psicologia", "Saúde"),
                        "📊 NEGÓCIOS, FINANÇAS E ECONOMIA" to listOf("Economia", "Empreendedorismo", "Finanças", "Gestão", "Marketing", "Negócios"),
                        "⚖️ DIREITO E JUSTIÇA" to listOf("Direito", "Justiça", "Legislação"),
                        "🌿 AMBIENTE, NATUREZA E SOSTENIBILIDADE" to listOf("Ecologia", "Meio Ambiente", "Sustentabilidade"),
                        "💡 EDUCAÇÃO, CIÊNCIA E DESENVOLVIMENTO" to listOf("Educação", "Ensino", "Pesquisa"),
                        "🚀 FUTURO, TENDÊNCIAS E INOVAÇÃO" to listOf("Futurismo", "Inovação", "Tendências"),
                        "🗞️ NOTÍCIAS, ATUALIDADES E MÍDIA" to listOf("Análise", "Mídia", "Notícias", "Reportagem"),
                        "🏙️ SOCIEDADE, CULTURA E ESTILO DE VIDA" to listOf("Sociedade", "Estilo de Vida", "Cultura Pop"),
                        "❤️ RELAÇÕES E AFETOS" to listOf("Afetos", "Amizade", "Família", "Relacionamentos", "Sexualidade"),
                        "🏅 DESPORTO E ATIVIDADE FÍSICA" to listOf("Corrida", "Desporto", "Futebol", "Treino"),
                        "⛽ INDÚSTRIA, ENERGIA E INFRAESTRUTURA" to listOf("Energia", "Indústria", "Infraestrutura"),
                        "👨‍👩‍👧‍👦 FAMÍLIA, INFÂNCIA E PARENTALIDADE" to listOf("Família", "Maternidade", "Paternidade", "Parentalidade")
                    )

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 480.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(taxonomy) { (categoryName, topicsList) ->
                            Column {
                                Text(
                                    text = categoryName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    color = CleanPrimary,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    topicsList.forEach { topic ->
                                        val isSelected = selectedTopics.contains(topic)
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { viewModel.toggleTopicPreference(topic) },
                                            label = { Text(topic, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = CleanPrimary,
                                                selectedLabelColor = Color.White,
                                                containerColor = CleanBackground,
                                                labelColor = CleanTextPrimary
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = isSelected,
                                                borderColor = CleanOutline.copy(alpha = 0.2f),
                                                selectedBorderColor = CleanPrimary
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { showAllTopicsSheet = false },
                        colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Aplicar Filtros", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }
    }

    if (selectedCreatorProfile != null) {
        CreatorPodcastProfileDialog(
            creatorEpisode = selectedCreatorProfile!!,
            viewModel = viewModel,
            onDismiss = { selectedCreatorProfile = null },
            onPlayEpisode = { ep -> viewModel.playEpisode(ep) },
            onListenFull = { epId -> onListenFull(epId) }
        )
    }
}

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
    val savedFeeds by viewModel.savedRssFeeds.collectAsStateWithLifecycle()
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

    var isSubscribed by remember {
        mutableStateOf(savedFeeds.any { it.title.equals(creatorEpisode.creatorName, ignoreCase = true) })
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
                                isSubscribed = !isSubscribed
                                val msg = if (isSubscribed) "Inscrito no canal ${creatorEpisode.creatorName}!" else "Inscrição cancelada."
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

@Composable
fun FeedPageItem(
    episode: PodcastEpisode,
    isCurrentlyPlaying: Boolean,
    progress: Float,
    isLoading: Boolean = false,
    selectedLanguages: Set<String> = emptySet(),
    onToggleLanguage: (String) -> Unit = {},
    onPlayPauseToggle: () -> Unit,
    onLikeClick: () -> Unit,
    onShareClick: () -> Unit,
    onSummaryClick: () -> Unit,
    onSaveClick: () -> Unit,
    onListenFullClick: () -> Unit,
    onSkipForward10s: () -> Unit,
    onSkipBackward10s: () -> Unit,
    onRemoveClick: () -> Unit,
    onCreatorClick: (PodcastEpisode) -> Unit = {}
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
    ) {
        val screenHeight = maxHeight
        val isShortScreen = screenHeight < 720.dp
        val isVeryShortScreen = screenHeight < 640.dp
        var isDescriptionExpanded by remember { mutableStateOf(false) }

        val artworkSize = when {
            isVeryShortScreen -> 110.dp
            isShortScreen -> 140.dp
            else -> 180.dp
        }

        val topPadding = when {
            isVeryShortScreen -> 90.dp
            isShortScreen -> 100.dp
            else -> 115.dp
        }

        val bottomPadding = when {
            isVeryShortScreen -> 100.dp
            isShortScreen -> 110.dp
            else -> 130.dp
        }

        val contentSpacing = when {
            isVeryShortScreen -> 6.dp
            isShortScreen -> 10.dp
            else -> 14.dp
        }

        // Decorative clean grid background line representation
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val lineDistance = 80.dp.toPx()
                    var x = 0f
                    while (x < size.width) {
                        drawLine(
                            color = CleanOutline.copy(alpha = 0.08f),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 1f
                        )
                        x += lineDistance
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawLine(
                            color = CleanOutline.copy(alpha = 0.08f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1f
                        )
                        y += lineDistance
                    }
                }
        )

        // Center Content Area: Artwork and visualizer
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = topPadding, bottom = bottomPadding), // Adaptive top & bottom padding to dynamically leave space
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Topic tag at the top
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .background(CleanPurpleContainer)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(CleanPrimary)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = episode.topic,
                        color = CleanTextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(contentSpacing))

            // Minimalist Rounded Art Frame (adaptive sizing)
            Box(
                modifier = Modifier
                    .size(artworkSize)
                    .clip(RoundedCornerShape(28.dp))
                    .border(4.dp, CleanSurface, RoundedCornerShape(28.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(CleanPrimary, CleanSecondary)
                        )
                    )
                    .clickable { onCreatorClick(episode) },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = episode.creatorAvatar,
                    contentDescription = "Podcast avatar",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )

                // Quote overlay to give that custom design feel
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(0.35f))
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "“",
                            color = Color.White.copy(0.8f),
                            fontSize = if (isVeryShortScreen) 24.sp else 32.sp,
                            fontWeight = FontWeight.Light
                        )
                        Text(
                            text = episode.title,
                            color = Color.White,
                            fontSize = if (isVeryShortScreen) 9.sp else 11.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            lineHeight = if (isVeryShortScreen) 11.sp else 14.sp,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(contentSpacing))

            // Author details clickable to open Creator Profile
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onCreatorClick(episode) }
                    .padding(horizontal = 10.dp, vertical = 2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = episode.creatorName,
                        color = CleanTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isVeryShortScreen) 13.sp else 15.sp
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Filled.OpenInNew,
                        contentDescription = "Ver perfil",
                        tint = CleanPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Text(
                    text = "Duração: ${episode.fullDuration} • Ver todos os episódios ›",
                    color = CleanPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = if (isVeryShortScreen) 9.sp else 10.sp
                )
            }

            Spacer(modifier = Modifier.height(contentSpacing))

            // Interactive sound wave graphic bars (highly aesthetic, detailed, compact)
            Row(
                modifier = Modifier
                    .height(if (isVeryShortScreen) 16.dp else 24.dp)
                    .padding(horizontal = 40.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until 18) {
                    val barHeightFactor = remember { mutableStateOf(0.2f) }
                    LaunchedEffect(isCurrentlyPlaying) {
                        if (isCurrentlyPlaying) {
                            while (true) {
                                delay(70 + Random.nextInt(100).toLong())
                                barHeightFactor.value = 0.2f + Random.nextFloat() * 0.8f
                            }
                        } else {
                            barHeightFactor.value = 0.2f
                        }
                    }

                    val animatedHeight by animateDpAsState(
                        targetValue = (if (isVeryShortScreen) 12.dp else 18.dp) * barHeightFactor.value,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy),
                        label = "bar_height"
                    )

                    Box(
                        modifier = Modifier
                            .width(if (isVeryShortScreen) 3.dp else 4.dp)
                            .height(animatedHeight)
                            .padding(horizontal = 1.dp)
                            .clip(RoundedCornerShape(1.5.dp))
                            .background(
                                if (i % 2 == 0) CleanPrimary else CleanPrimary.copy(alpha = 0.5f)
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(contentSpacing))

            // Playback Controls Row (Play/Pause, Skip Backward 10s, Skip Forward 10s)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.padding(bottom = 2.dp)
            ) {
                // Rewind 10s button
                IconButton(
                    onClick = onSkipBackward10s,
                    modifier = Modifier
                        .size(if (isVeryShortScreen) 38.dp else 46.dp)
                        .clip(CircleShape)
                        .background(CleanSurface)
                        .testTag("feed_rewind_10s")
                ) {
                    Icon(
                        Icons.Filled.Replay10,
                        contentDescription = "Recuar 10 segundos",
                        tint = CleanPrimary,
                        modifier = Modifier.size(if (isVeryShortScreen) 20.dp else 24.dp)
                    )
                }

                // Play / Pause button with label
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onPlayPauseToggle,
                        modifier = Modifier
                            .size(if (isVeryShortScreen) 70.dp else 88.dp)
                            .clip(CircleShape)
                            .background(CleanPrimary)
                            .testTag("feed_play_pause")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp
                            )
                        } else {
                            Icon(
                                if (isCurrentlyPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = "Reproduzir ou Pausar",
                                tint = Color.White,
                                modifier = Modifier.size(if (isVeryShortScreen) 40.dp else 52.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isCurrentlyPlaying) "Pause" else "Play",
                        color = CleanPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                }

                // Forward 10s button
                IconButton(
                    onClick = onSkipForward10s,
                    modifier = Modifier
                        .size(if (isVeryShortScreen) 38.dp else 46.dp)
                        .clip(CircleShape)
                        .background(CleanSurface)
                        .testTag("feed_forward_10s")
                ) {
                    Icon(
                        Icons.Filled.Forward10,
                        contentDescription = "Avançar 10 segundos",
                        tint = CleanPrimary,
                        modifier = Modifier.size(if (isVeryShortScreen) 20.dp else 24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(if (isVeryShortScreen) 6.dp else 12.dp))

            // Action Buttons Row (Like, IA Resumo, Share, Save, Remove, YouTube)
            val context = LocalContext.current

            LazyRow(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isVeryShortScreen) 8.dp else 12.dp),
                contentPadding = PaddingValues(horizontal = 4.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 2.dp)
            ) {
                item {
                    SidebarIconItem(
                        icon = if (episode.isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        label = "Gostar",
                        tint = if (episode.isLiked) CleanLiveRed else CleanTextPrimary,
                        onClick = onLikeClick,
                        testTag = "feed_like_btn"
                    )
                }

                item {
                    SidebarIconItem(
                        icon = Icons.Filled.AutoAwesome,
                        label = if (episode.summaryText != null) "Resumo" else "IA Resumo",
                        tint = if (episode.summaryText != null) CleanGold else CleanPrimary,
                        onClick = onSummaryClick,
                        testTag = "feed_summary_btn"
                    )
                }

                item {
                    SidebarIconItem(
                        icon = Icons.Filled.Share,
                        label = "Partilhar",
                        tint = CleanTextPrimary,
                        onClick = onShareClick,
                        testTag = "feed_share_btn"
                    )
                }

                item {
                    SidebarIconItem(
                        icon = if (episode.isSavedForOffline) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        label = "Guardar",
                        tint = if (episode.isSavedForOffline) CleanPrimary else CleanTextPrimary,
                        onClick = onSaveClick,
                        testTag = "feed_save_btn"
                    )
                }

                item {
                    SidebarIconItem(
                        icon = Icons.Filled.Delete,
                        label = "Remover",
                        tint = CleanLiveRed,
                        onClick = onRemoveClick,
                        testTag = "feed_remove_btn"
                    )
                }

                item {
                    SidebarIconItem(
                        icon = Icons.Filled.OpenInNew,
                        label = "Ver no YouTube",
                        tint = CleanPrimary,
                        onClick = {
                            val cleanTitle = episode.title.replace(Regex("[^\\p{L}\\p{N}\\s]"), " ").trim()
                            val cleanCreator = episode.creatorName.replace(Regex("[^\\p{L}\\p{N}\\s]"), " ").trim()
                            val rawQuery = "$cleanCreator $cleanTitle"
                            val encoded = try { java.net.URLEncoder.encode(rawQuery, "UTF-8") } catch (e: Exception) { rawQuery }
                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/results?search_query=$encoded"))
                            try {
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                android.widget.Toast.makeText(context, "Impossível abrir YouTube", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        testTag = "feed_youtube_btn"
                    )
                }
            }
        }

        // Footer Actions (Description + Scrubber + Language)
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = if (isVeryShortScreen) 2.dp else 6.dp)
        ) {
            // Expandable episode description snippet
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { isDescriptionExpanded = !isDescriptionExpanded }
                    .background(CleanSurface.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                    .padding(8.dp)
            ) {
                Text(
                    text = episode.description,
                    color = CleanTextPrimary,
                    fontSize = if (isVeryShortScreen) 9.sp else 11.sp,
                    maxLines = if (isDescriptionExpanded) 8 else 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isDescriptionExpanded) "Mostrar menos" else "Mais informações...",
                    color = CleanPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Bottom Progress bar scrubber
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(1.5.dp)),
                color = CleanPrimary,
                trackColor = CleanOutline.copy(alpha = 0.2f)
            )

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Language Selector Bar placed at bottom of Para Você
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Idioma:", fontSize = 9.sp, color = CleanTextSecondary, fontWeight = FontWeight.Bold)
                    listOf("Português", "Inglês", "Francês").forEach { lang ->
                        val isLangSelected = selectedLanguages.contains(lang)
                        FilterChip(
                            selected = isLangSelected,
                            onClick = { onToggleLanguage(lang) },
                            label = { Text(lang, fontSize = 9.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CleanGold,
                                selectedLabelColor = Color.White,
                                containerColor = CleanSurface.copy(alpha = 0.85f),
                                labelColor = CleanTextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isLangSelected,
                                borderColor = CleanOutline.copy(alpha = 0.15f),
                                selectedBorderColor = CleanGold
                            ),
                            modifier = Modifier.height(24.dp)
                        )
                    }
                }
            }
        }
    }
}

data class TranscriptLine(val timeMs: Int, val timeLabel: String, val text: String)

@Composable
fun LiveApplePodcastTranscriptView(
    rawTranscript: String,
    playbackProgress: Float,
    onSeekToMs: (Int) -> Unit
) {
    val lines = remember(rawTranscript) {
        rawTranscript.lines().mapNotNull { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@mapNotNull null
            val timeMatch = Regex("\\[(\\d{2}):(\\d{2})\\]").find(trimmed)
            if (timeMatch != null) {
                val min = timeMatch.groupValues[1].toIntOrNull() ?: 0
                val sec = timeMatch.groupValues[2].toIntOrNull() ?: 0
                val totalMs = (min * 60 + sec) * 1000
                val textOnly = trimmed.replace(Regex("\\[\\d{2}:\\d{2}\\]"), "").trim()
                TranscriptLine(timeMs = totalMs, timeLabel = "${timeMatch.groupValues[1]}:${timeMatch.groupValues[2]}", text = textOnly)
            } else {
                TranscriptLine(timeMs = 0, timeLabel = "00:00", text = trimmed)
            }
        }
    }

    val maxMs = remember(lines) { (lines.maxOfOrNull { it.timeMs } ?: 180000) + 30000 }
    val currentMs = (playbackProgress * maxMs).toInt()

    val activeIndex = remember(currentMs, lines) {
        val idx = lines.indexOfLast { it.timeMs <= currentMs }
        if (idx == -1 && lines.isNotEmpty()) 0 else idx
    }

    val listState = rememberLazyListState()

    LaunchedEffect(activeIndex) {
        if (activeIndex in lines.indices) {
            listState.animateScrollToItem(activeIndex)
        }
    }

    Column(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Sincronizado ao Vivo", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CleanPrimary)
            }
            Text("Toque para saltar", fontSize = 10.sp, color = CleanTextSecondary)
        }

        LazyColumn(
            state = listState,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            itemsIndexed(lines) { index, line ->
                val isActive = index == activeIndex
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSeekToMs(line.timeMs) },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isActive) CleanPrimary.copy(alpha = 0.15f) else CleanSurface
                    ),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        width = if (isActive) 1.5.dp else 0.5.dp,
                        color = if (isActive) CleanPrimary else CleanOutline.copy(alpha = 0.15f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            color = if (isActive) CleanPrimary else CleanOutline.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = line.timeLabel,
                                color = if (isActive) Color.White else CleanTextSecondary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = line.text,
                                color = if (isActive) CleanTextPrimary else CleanTextSecondary,
                                fontSize = if (isActive) 13.sp else 12.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                lineHeight = 18.sp
                            )
                        }

                        if (isActive) {
                            Icon(
                                imageVector = Icons.Filled.VolumeUp,
                                contentDescription = "Falando agora",
                                tint = CleanPrimary,
                                modifier = Modifier.size(16.dp).padding(start = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SidebarIconItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = CleanSurface,
            border = BorderStroke(1.dp, CleanOutline.copy(0.2f)),
            shadowElevation = 4.dp,
            modifier = Modifier.size(46.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = CleanTextPrimary,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

// --- SCREEN 2: FULL PODCAST PLAYER SCREEN ---
@Composable
fun PlayerScreen(
    episode: PodcastEpisode,
    viewModel: CastViewModel,
    onBack: () -> Unit
) {
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isPlayingFullEpisode by viewModel.isPlayingFullEpisode.collectAsStateWithLifecycle()
    val playbackProgress by viewModel.playbackProgress.collectAsStateWithLifecycle()
    val isSummarizing by viewModel.isSummarizing.collectAsStateWithLifecycle()
    val isLoadingAudio by viewModel.isLoadingAudio.collectAsStateWithLifecycle()
    val playbackSpeed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
    val offlineEpisodes by viewModel.offlineEpisodes.collectAsStateWithLifecycle(emptyList())
    val volumeBoostGains by viewModel.volumeBoostGains.collectAsStateWithLifecycle()
    val isTrimSilenceEnabled by viewModel.isTrimSilenceEnabled.collectAsStateWithLifecycle()
    val silenceSavedSeconds by viewModel.silenceSavedSeconds.collectAsStateWithLifecycle()
    val sleepTimerTimeLeft by viewModel.sleepTimerTimeLeft.collectAsStateWithLifecycle()

    val waitingList by viewModel.waitingList.collectAsStateWithLifecycle(initialValue = emptyList())
    val generatedTranscripts by viewModel.generatedTranscripts.collectAsStateWithLifecycle(initialValue = emptyMap())
    val isTranscribing by viewModel.isTranscribing.collectAsStateWithLifecycle()

    var showEffectsPopup by remember { mutableStateOf(false) }
    var showSummaryPopup by remember { mutableStateOf(false) }
    var showTranscriptPopup by remember { mutableStateOf(false) }
    var showAboutPopup by remember { mutableStateOf(false) }
    var showQueuePopup by remember { mutableStateOf(false) }
    var showCreatorProfileDialog by remember { mutableStateOf(false) }

    var activeTab by remember { mutableStateOf("notes") }
    var isTabsExpanded by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val dragOffsetY = remember { Animatable(0f) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
            .offset { IntOffset(0, dragOffsetY.value.roundToInt()) }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val newValue = (dragOffsetY.value + dragAmount.y).coerceAtLeast(0f)
                        scope.launch {
                            dragOffsetY.snapTo(newValue)
                        }
                    },
                    onDragEnd = {
                        val thresholdPx = with(density) { 150.dp.toPx() }
                        if (dragOffsetY.value > thresholdPx) {
                            onBack()
                        } else {
                            scope.launch {
                                dragOffsetY.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioLowBouncy,
                                        stiffness = Spring.StiffnessMedium
                                    )
                                )
                            }
                        }
                    }
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Drag handle indicating swipe down action
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(48.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(CleanOutline.copy(alpha = 0.4f))
            )
            Spacer(modifier = Modifier.height(14.dp))

            if (isTabsExpanded) {
                // Compact Header Row when reading
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(
                            onClick = { isTabsExpanded = false },
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(CleanSurface)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Voltar ao Player",
                                tint = CleanTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = episode.title,
                                color = CleanTextPrimary,
                                fontWeight = FontWeight.Black,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = episode.creatorName,
                                color = CleanTextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    IconButton(
                        onClick = { viewModel.togglePlayPause() },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(CleanPrimary)
                    ) {
                        if (isLoadingAudio) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = if (isPlaying && isPlayingFullEpisode) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            } else {
                // 1. Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(CleanSurface)
                            .testTag("player_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = "Minimizar",
                            tint = CleanTextPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "TOCANDO AGORA",
                            color = CleanTextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp
                        )
                        Text(
                            text = episode.topic,
                            color = CleanPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // YouTube Deep Link Button (symbol beside Share)
                        IconButton(
                            onClick = {
                                val query = java.net.URLEncoder.encode("${episode.creatorName} ${episode.title}", "UTF-8")
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$query"))
                                context.startActivity(intent)
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF0000).copy(alpha = 0.12f))
                                .border(BorderStroke(1.dp, Color(0xFFFF0000).copy(alpha = 0.3f)), CircleShape)
                                .testTag("player_youtube_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayCircleFilled,
                                contentDescription = "Abrir no YouTube",
                                tint = Color(0xFFFF0000),
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // Share Button
                        IconButton(
                            onClick = {
                                val sendIntent: Intent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_TEXT, "A ouvir: ${episode.title} - ${episode.creatorName}")
                                    type = "text/plain"
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Partilhar Podcast"))
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(CleanSurface)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = "Compartilhar",
                                tint = CleanTextPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // 2. Large Centered Cover Art
                Box(
                    modifier = Modifier
                        .weight(1.2f)
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        shape = RoundedCornerShape(28.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 12.dp),
                        border = BorderStroke(1.dp, CleanOutline.copy(0.3f)),
                        modifier = Modifier
                            .aspectRatio(1f)
                            .fillMaxHeight(0.85f)
                            .clip(RoundedCornerShape(28.dp))
                            .clickable { showCreatorProfileDialog = true }
                    ) {
                        AsyncImage(
                            model = episode.creatorAvatar,
                            contentDescription = "Podcast Cover",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    }
                }

                // 3. Title & Creator Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
                        Text(
                            text = episode.title,
                            color = CleanTextPrimary,
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            lineHeight = 24.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { showCreatorProfileDialog = true }
                        ) {
                            Text(
                                text = episode.creatorName,
                                color = CleanPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Filled.OpenInNew,
                                contentDescription = "Ver Perfil do Canal",
                                tint = CleanPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    // Bookmark / Favorite Episode button
                    IconButton(
                        onClick = {
                            viewModel.toggleSaveOfflineWithEpisode(episode)
                            val isFav = offlineEpisodes.any { it.id == episode.id }
                            Toast.makeText(context, if (isFav) "Removido dos favoritos" else "Salvo nos favoritos!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(CleanSurface)
                    ) {
                        val isFav = offlineEpisodes.any { it.id == episode.id }
                        Icon(
                            imageVector = if (isFav) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Favoritar",
                            tint = if (isFav) CleanPrimary else CleanTextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // 4. Progress Timeline Slider
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    val totalSeconds = remember(episode.fullDuration) {
                        try {
                            val parts = episode.fullDuration.split(":")
                            if (parts.size == 2) {
                                parts[0].toInt() * 60 + parts[1].toInt()
                            } else if (parts.size == 3) {
                                parts[0].toInt() * 3600 + parts[1].toInt() * 60 + parts[2].toInt()
                            } else {
                                900
                            }
                        } catch (e: Exception) {
                            900
                        }
                    }
                    val elapsedSec = (playbackProgress * totalSeconds).toInt()

                    Slider(
                        value = playbackProgress,
                        onValueChange = { viewModel.seekTo(it) },
                        colors = SliderDefaults.colors(
                            thumbColor = CleanPrimary,
                            activeTrackColor = CleanPrimary,
                            inactiveTrackColor = CleanOutline.copy(0.3f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(24.dp)
                            .testTag("player_timeline_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val min = elapsedSec / 60
                        val sec = elapsedSec % 60
                        
                        Text(
                            text = String.format("%02d:%02d", min, sec),
                            color = CleanTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = episode.fullDuration,
                            color = CleanTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Chapter bar
                    val chapters = remember(episode.id, totalSeconds) {
                        listOf(
                            Pair("00:00", "1. Introdução e Contexto"),
                            Pair(String.format("%02d:%02d", (totalSeconds * 0.15f).toInt() / 60, (totalSeconds * 0.15f).toInt() % 60), "2. Conceitos Importantes"),
                            Pair(String.format("%02d:%02d", (totalSeconds * 0.45f).toInt() / 60, (totalSeconds * 0.45f).toInt() % 60), "3. Análise do Tema"),
                            Pair(String.format("%02d:%02d", (totalSeconds * 0.75f).toInt() / 60, (totalSeconds * 0.75f).toInt() % 60), "4. Discussão & Perguntas"),
                            Pair(String.format("%02d:%02d", (totalSeconds * 0.90f).toInt() / 60, (totalSeconds * 0.90f).toInt() % 60), "5. Considerações Finais")
                        )
                    }

                    // Find the current active chapter!
                    var activeChapterName = "Introdução e Contexto"
                    chapters.forEach { chapter ->
                        val capTimeSec = try {
                            val p = chapter.first.split(":")
                            p[0].toInt() * 60 + p[1].toInt()
                        } catch (e: Exception) {
                            0
                        }
                        if (elapsedSec >= capTimeSec) {
                            activeChapterName = chapter.second
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Filled.Bookmark,
                                contentDescription = "Capítulo",
                                tint = CleanPrimary,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Capítulo: $activeChapterName",
                                color = CleanPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        
                        var showChaptersDialog by remember { mutableStateOf(false) }
                        Text(
                            text = "Ver Todos",
                            color = CleanTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable { showChaptersDialog = true }
                                .padding(horizontal = 4.dp)
                        )
                        
                        if (showChaptersDialog) {
                            AlertDialog(
                                onDismissRequest = { showChaptersDialog = false },
                                title = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Bookmark, contentDescription = null, tint = CleanPrimary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Capítulos do Episódio", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 18.sp)
                                    }
                                },
                                text = {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.verticalScroll(rememberScrollState())
                                    ) {
                                        chapters.forEachIndexed { index, chapter ->
                                            val capTimeSec = try {
                                                val p = chapter.first.split(":")
                                                p[0].toInt() * 60 + p[1].toInt()
                                            } catch (e: Exception) {
                                                0
                                            }
                                            val isChapterActive = activeChapterName == chapter.second
                                            Card(
                                                colors = CardDefaults.cardColors(
                                                    containerColor = if (isChapterActive) CleanPrimary.copy(alpha = 0.08f) else CleanBackground
                                                ),
                                                border = BorderStroke(
                                                    width = 1.dp,
                                                    color = if (isChapterActive) CleanPrimary else CleanOutline.copy(0.12f)
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        val pct = capTimeSec.toFloat() / totalSeconds.toFloat()
                                                        viewModel.seekTo(pct.coerceIn(0f, 1f))
                                                        showChaptersDialog = false
                                                    },
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "${index + 1}. ",
                                                            color = if (isChapterActive) CleanPrimary else CleanTextSecondary,
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        Text(
                                                            text = chapter.second.substringAfter(". "),
                                                            color = if (isChapterActive) CleanPrimary else CleanTextPrimary,
                                                            fontSize = 12.sp,
                                                            fontWeight = if (isChapterActive) FontWeight.Bold else FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Text(
                                                        text = chapter.first,
                                                        color = if (isChapterActive) CleanPrimary else CleanTextSecondary,
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                                confirmButton = {
                                    TextButton(onClick = { showChaptersDialog = false }) {
                                        Text("Fechar", color = CleanPrimary, fontWeight = FontWeight.Bold)
                                    }
                                },
                                containerColor = CleanSurface,
                                shape = RoundedCornerShape(20.dp)
                            )
                        }
                    }
                }

                // 5. Playback Controls Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Speed indicator badge
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(CleanSurface)
                            .clickable {
                                val nextSpeed = when (playbackSpeed) {
                                    1.0f -> 1.25f
                                    1.25f -> 1.5f
                                    1.5f -> 2.0f
                                    else -> 1.0f
                                }
                                viewModel.setPlaybackSpeed(nextSpeed)
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${playbackSpeed}x",
                            color = CleanPrimary,
                            fontWeight = FontWeight.Black,
                            fontSize = 12.sp
                        )
                    }

                    // Skip Back 10s (Replay 10)
                    IconButton(
                        onClick = { viewModel.skipBackward10s() },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Replay10,
                            contentDescription = "Voltar 10s",
                            tint = CleanTextPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Big Centered Play/Pause Button
                    IconButton(
                        onClick = { viewModel.togglePlayPause() },
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(CleanPrimary)
                            .testTag("player_play_pause_btn")
                    ) {
                        if (isLoadingAudio) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(32.dp),
                                strokeWidth = 3.dp
                            )
                        } else {
                            Icon(
                                imageVector = if (isPlaying && isPlayingFullEpisode) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }

                    // Skip Forward 30s (Forward 30)
                    IconButton(
                        onClick = { viewModel.skipForward10s() },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Forward30,
                            contentDescription = "Avançar 30s",
                            tint = CleanTextPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Current Queue Access Button (Acesso a lista de reprodução actual)
                    IconButton(
                        onClick = { showQueuePopup = true },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (waitingList.isNotEmpty()) CleanPrimary.copy(alpha = 0.12f) else CleanSurface)
                            .testTag("player_queue_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QueueMusic,
                            contentDescription = "Fila de Reprodução",
                            tint = if (waitingList.isNotEmpty()) CleanPrimary else CleanTextPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // 6. Unified bottom bar with symbols (Pocket Casts Style Toolbar)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = CleanSurface),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, CleanOutline.copy(0.12f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. Effects & Timers Symbol
                        IconButton(
                            onClick = { showEffectsPopup = true },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.Tune,
                                    contentDescription = "Efeitos & Timers",
                                    tint = if (volumeBoostGains > 0 || isTrimSilenceEnabled || sleepTimerTimeLeft != null) CleanPrimary else CleanTextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text("Efeitos", fontSize = 8.sp, color = CleanTextSecondary, fontWeight = FontWeight.Bold)
                            }
                        }

                        // 2. Add to Playlist Symbol
                        val isInQueue = waitingList.any { it.id == episode.id }
                        IconButton(
                            onClick = {
                                if (isInQueue) {
                                    Toast.makeText(context, "Este episódio já está na fila!", Toast.LENGTH_SHORT).show()
                                } else {
                                    viewModel.addToWaitingList(episode)
                                    Toast.makeText(context, "Adicionado à fila de reprodução!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.PlaylistAdd,
                                    contentDescription = "Add to Playlist",
                                    tint = if (isInQueue) CleanPrimary else CleanTextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text("Fila", fontSize = 8.sp, color = CleanTextSecondary, fontWeight = FontWeight.Bold)
                            }
                        }

                        // 3. Download Symbol
                        val isDownloaded = offlineEpisodes.any { it.id == episode.id && it.isDownloaded }
                        IconButton(
                            onClick = {
                                viewModel.toggleSaveOffline(episode.id)
                                Toast.makeText(context, if (episode.isSavedForOffline) "Removido dos downloads" else "Iniciando download offline...", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = if (episode.isSavedForOffline || isDownloaded) Icons.Filled.FileDownloadDone else Icons.Outlined.FileDownload,
                                    contentDescription = "Download",
                                    tint = if (episode.isSavedForOffline || isDownloaded) CleanPrimary else CleanTextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text("Baixar", fontSize = 8.sp, color = CleanTextSecondary, fontWeight = FontWeight.Bold)
                            }
                        }

                        // 4. Transcript Symbol
                        val hasTranscript = generatedTranscripts.containsKey(episode.id)
                        IconButton(
                            onClick = { showTranscriptPopup = true },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.TextFields,
                                    contentDescription = "Transcrição",
                                    tint = if (hasTranscript) CleanPrimary else CleanTextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text("Transcrição", fontSize = 8.sp, color = CleanTextSecondary, fontWeight = FontWeight.Bold)
                            }
                        }

                        // 5. Go to Podcast Symbol
                        IconButton(
                            onClick = {
                                val foundChannel = (viewModel.curatedRssFeeds.value + viewModel.savedRssFeeds.value).find { it.title == episode.creatorName }
                                val feedUrl = foundChannel?.feedUrl ?: ""
                                if (feedUrl.isNotBlank()) {
                                    viewModel.selectRssFeed(feedUrl)
                                    onBack() // Close player to show feed details
                                    Toast.makeText(context, "Abrindo canal do podcast...", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Canal indisponível.", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.Podcasts,
                                    contentDescription = "Go to Podcast",
                                    tint = CleanPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text("Canal", fontSize = 8.sp, color = CleanTextSecondary, fontWeight = FontWeight.Bold)
                            }
                        }

                        // 6. AI Summary Symbol
                        IconButton(
                            onClick = { showSummaryPopup = true },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = "Resumo por IA",
                                    tint = if (episode.summaryText != null) CleanPrimary else CleanTextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text("Resumo IA", fontSize = 8.sp, color = CleanTextSecondary, fontWeight = FontWeight.Bold)
                            }
                        }

                        // 7. About Episode Symbol
                        IconButton(
                            onClick = { showAboutPopup = true },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Filled.Info,
                                    contentDescription = "Sobre o Episódio",
                                    tint = CleanTextPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text("Detalhes", fontSize = 8.sp, color = CleanTextSecondary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // --- POPUP DIALOGS FOR EACH FUNCTIONALITY (Pocket Casts Style overlays) ---
                if (showEffectsPopup) {
                    AlertDialog(
                        onDismissRequest = { showEffectsPopup = false },
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Tune, contentDescription = null, tint = CleanPrimary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Efeitos & Sleep Timer", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 18.sp)
                            }
                        },
                        text = {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.verticalScroll(rememberScrollState())
                            ) {
                                // Volume booster
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Amplificador de Volume (Boost)", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 13.sp)
                                        Switch(
                                            checked = volumeBoostGains > 0,
                                            onCheckedChange = { checked ->
                                                viewModel.setVolumeBoostEnabled(checked, if (checked) 2000 else 0)
                                            },
                                            colors = SwitchDefaults.colors(checkedTrackColor = CleanPrimary)
                                        )
                                    }
                                    if (volumeBoostGains > 0) {
                                        Slider(
                                            value = volumeBoostGains.toFloat(),
                                            onValueChange = { viewModel.setVolumeBoostEnabled(true, it.toInt()) },
                                            valueRange = 500f..3000f
                                        )
                                        Text("Ganho: +${String.format(java.util.Locale.US, "%.1f", volumeBoostGains.toFloat() / 100f)} dB", color = CleanPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CleanOutline.copy(0.15f)))

                                // Trim silence
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column {
                                            Text("Trim Silence (Pular Silêncio)", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 13.sp)
                                            Text("Ignorar pausas mudas para economizar tempo.", color = CleanTextSecondary, fontSize = 10.sp)
                                        }
                                        Switch(
                                            checked = isTrimSilenceEnabled,
                                            onCheckedChange = { viewModel.setTrimSilenceEnabled(it) },
                                            colors = SwitchDefaults.colors(checkedTrackColor = CleanPrimary)
                                        )
                                    }
                                    if (isTrimSilenceEnabled) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text("Tempo economizado: ${silenceSavedSeconds}s", color = CleanPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CleanOutline.copy(0.15f)))

                                // Sleep timer
                                Column {
                                    Text("Sleep Timer", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 13.sp)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    if (sleepTimerTimeLeft != null) {
                                        val mins = sleepTimerTimeLeft!! / 60
                                        val secs = sleepTimerTimeLeft!! % 60
                                        Text("Temporizador ativo: ${String.format(java.util.Locale.US, "%02d:%02d", mins, secs)} restantes", color = CleanPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        Spacer(modifier = Modifier.height(8.dp))
                                    }
                                    
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        val timerPresets = listOf(
                                            "Desligar" to 0,
                                            "5 min" to 5,
                                            "15 min" to 15,
                                            "30 min" to 30,
                                            "45 min" to 45,
                                            "1 hora" to 60
                                        )
                                        items(timerPresets.size) { index ->
                                            val (label, mins) = timerPresets[index]
                                            val isSelected = (sleepTimerTimeLeft != null && sleepTimerTimeLeft!! / 60 == mins) || (sleepTimerTimeLeft == null && mins == 0)
                                            SuggestionChip(
                                                onClick = {
                                                    if (mins == 0) {
                                                        viewModel.cancelSleepTimer()
                                                    } else {
                                                        viewModel.startSleepTimer(mins)
                                                    }
                                                },
                                                label = { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                                colors = SuggestionChipDefaults.suggestionChipColors(
                                                    containerColor = if (isSelected) CleanPrimary.copy(0.12f) else Color.Transparent,
                                                    labelColor = if (isSelected) CleanPrimary else CleanTextPrimary
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            Button(onClick = { showEffectsPopup = false }) {
                                Text("OK")
                            }
                        },
                        containerColor = CleanSurface,
                        shape = RoundedCornerShape(20.dp)
                    )
                }

                if (showSummaryPopup) {
                    AlertDialog(
                        onDismissRequest = { showSummaryPopup = false },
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
                                    .heightIn(max = 350.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                if (episode.summaryText != null) {
                                    Text(
                                        text = episode.summaryText,
                                        color = CleanTextPrimary,
                                        fontSize = 13.sp,
                                        lineHeight = 20.sp
                                    )
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Button(
                                        onClick = {
                                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                            val clip = android.content.ClipData.newPlainText("Resumo por IA", episode.summaryText)
                                            clipboard.setPrimaryClip(clip)
                                            Toast.makeText(context, "Resumo copiado para a área de transferência!", Toast.LENGTH_SHORT).show()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary.copy(alpha = 0.15f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Copiar Resumo", color = CleanPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        if (isSummarizing == episode.id) {
                                            CircularProgressIndicator(color = CleanPrimary)
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text("O Gemini está analisando e estruturando o resumo do episódio...", color = CleanTextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
                                        } else {
                                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = CleanOutline, modifier = Modifier.size(48.dp))
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text("Sem resumo gerado para este episódio.", color = CleanTextSecondary, fontSize = 12.sp)
                                            Spacer(modifier = Modifier.height(16.dp))
                                            Button(
                                                onClick = { viewModel.generateSummary(episode) },
                                                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)
                                            ) {
                                                Text("Gerar Resumo com Gemini", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showSummaryPopup = false }) {
                                Text("Fechar", color = CleanPrimary, fontWeight = FontWeight.Bold)
                            }
                        },
                        containerColor = CleanSurface,
                        shape = RoundedCornerShape(20.dp)
                    )
                }

                if (showTranscriptPopup) {
                    val transcript = generatedTranscripts[episode.id]
                    val playbackProgress by viewModel.playbackProgress.collectAsStateWithLifecycle()
                    AlertDialog(
                        onDismissRequest = { showTranscriptPopup = false },
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.TextFields, contentDescription = null, tint = CleanPrimary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Transcrição em Tempo Real", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 18.sp)
                            }
                        },
                        text = {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                if (transcript != null) {
                                    LiveApplePodcastTranscriptView(
                                        rawTranscript = transcript,
                                        playbackProgress = playbackProgress,
                                        onSeekToMs = { targetMs ->
                                            viewModel.seekToMs(targetMs)
                                        }
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Button(
                                        onClick = {
                                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                            val clip = android.content.ClipData.newPlainText("Transcrição", transcript)
                                            clipboard.setPrimaryClip(clip)
                                            Toast.makeText(context, "Transcrição copiada!", Toast.LENGTH_SHORT).show()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary.copy(alpha = 0.15f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Copiar Transcrição", color = CleanPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        if (isTranscribing == episode.id) {
                                            CircularProgressIndicator(color = CleanPrimary)
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text("Processando transcrição do áudio com Gemini...", color = CleanTextSecondary, fontSize = 12.sp, textAlign = TextAlign.Center)
                                        } else {
                                            Icon(Icons.Filled.TextFields, contentDescription = null, tint = CleanOutline, modifier = Modifier.size(48.dp))
                                            Spacer(modifier = Modifier.height(12.dp))
                                            Text("Nenhuma transcrição disponível para este episódio.", color = CleanTextSecondary, fontSize = 12.sp)
                                            Spacer(modifier = Modifier.height(16.dp))
                                            Button(
                                                onClick = { viewModel.generateTranscript(episode) },
                                                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)
                                            ) {
                                                Text("Gerar Transcrição Inteligente", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showTranscriptPopup = false }) {
                                Text("Fechar", color = CleanPrimary, fontWeight = FontWeight.Bold)
                            }
                        },
                        containerColor = CleanSurface,
                        shape = RoundedCornerShape(20.dp)
                    )
                }

                if (showAboutPopup) {
                    AlertDialog(
                        onDismissRequest = { showAboutPopup = false },
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Info, contentDescription = null, tint = CleanPrimary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sobre o Episódio", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 18.sp)
                            }
                        },
                        text = {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 350.dp)
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column {
                                    Text("TÍTULO", color = CleanPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    Text(episode.title, color = CleanTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                }
                                Column {
                                    Text("PODCAST", color = CleanPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    Text(episode.creatorName, color = CleanTextPrimary, fontSize = 13.sp)
                                }
                                Column {
                                    Text("DURAÇÃO", color = CleanPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    Text(episode.fullDuration, color = CleanTextPrimary, fontSize = 13.sp)
                                }
                                Column {
                                    Text("DESCRIÇÃO", color = CleanPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    Text(episode.description, color = CleanTextPrimary, fontSize = 12.sp, lineHeight = 18.sp)
                                }
                                Button(
                                    onClick = {
                                        try {
                                            // Dynamic deep linking: search with channel, title and guests/metadados
                                            var cleanTitle = episode.title
                                                .replace(Regex("(?i)podcast|episódio|ep\\.?\\s*\\d*|#\\d*|\\bno\\b|\\bdo\\b|\\bda\\b|\\bde\\b|\\bcom\\b"), " ")
                                                .replace(Regex("[|\\-\\[\\](){}:]"), " ")
                                                .replace(Regex("\\s+"), " ")
                                                .trim()

                                            // Extract potential guest names from Title and Description
                                            val guestPatterns = listOf(
                                                Regex("(?i)\\bcom\\s+([A-ZÀ-Ú][a-zà-ú]+(?:\\s+[A-ZÀ-Ú][a-zà-ú]+){1,3})"),
                                                Regex("(?i)\\bconvidado[as]?\\s*:\\s*([A-ZÀ-Ú][a-zà-ú]+(?:\\s+[A-ZÀ-Ú][a-zà-ú]+){1,3})"),
                                                Regex("(?i)\\bpresença\\s+de\\s+([A-ZÀ-Ú][a-zà-ú]+(?:\\s+[A-ZÀ-Ú][a-zà-ú]+){1,3})"),
                                                Regex("(?i)\\bentrevista\\s+com\\s+([A-ZÀ-Ú][a-zà-ú]+(?:\\s+[A-ZÀ-Ú][a-zà-ú]+){1,3})")
                                            )
                                            
                                            val extractedGuests = mutableSetOf<String>()
                                            
                                            for (pattern in guestPatterns) {
                                                pattern.findAll(episode.title).forEach { match ->
                                                    val guest = match.groupValues.getOrNull(1)?.trim()
                                                    if (!guest.isNullOrEmpty() && !guest.contains(Regex("(?i)podcast|episódio|especial"))) {
                                                        extractedGuests.add(guest)
                                                    }
                                                }
                                                pattern.findAll(episode.description).forEach { match ->
                                                    val guest = match.groupValues.getOrNull(1)?.trim()
                                                    if (!guest.isNullOrEmpty() && !guest.contains(Regex("(?i)podcast|episódio|especial"))) {
                                                        extractedGuests.add(guest)
                                                    }
                                                }
                                            }

                                            val guestsQuery = extractedGuests.take(2).joinToString(" ")
                                            val rawQuery = if (guestsQuery.isNotEmpty()) {
                                                "${episode.creatorName} $cleanTitle $guestsQuery"
                                            } else {
                                                "${episode.creatorName} $cleanTitle"
                                            }
                                            
                                            val finalQuery = rawQuery
                                                .replace(Regex("[^a-zA-Z0-9áàâãéèêíïóôõöúçñÁÀÂÃÉÈÊÍÏÓÔÕÖÚÇÑ\\s]"), " ")
                                                .split("\\s+".toRegex())
                                                .filter { it.isNotBlank() }
                                                .joinToString("+") { java.net.URLEncoder.encode(it, "UTF-8") }

                                            val url = "https://www.youtube.com/results?search_query=$finalQuery"

                                            if (guestsQuery.isNotEmpty()) {
                                                Toast.makeText(context, "Busca Profunda: Localizando com convidados: $guestsQuery...", Toast.LENGTH_LONG).show()
                                            } else {
                                                Toast.makeText(context, "Busca Profunda: Localizando canal e episódio...", Toast.LENGTH_SHORT).show()
                                            }
                                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                            context.startActivity(intent)
                                        } catch (e: Exception) {
                                            Toast.makeText(context, "Não foi possível abrir o link do YouTube.", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDE3737)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = Color.White)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Ver no YouTube (Deep Link)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                                Text(
                                    text = "O CastFlow utiliza um algoritmo de busca profunda por metadados (Título, Autor, Tags e Convidados) para encontrar o vídeo correspondente no YouTube de forma totalmente automática.",
                                    color = CleanTextSecondary.copy(alpha = 0.7f),
                                    fontSize = 10.sp,
                                    lineHeight = 14.sp,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showAboutPopup = false }) {
                                Text("Fechar", color = CleanPrimary, fontWeight = FontWeight.Bold)
                            }
                        },
                        containerColor = CleanSurface,
                        shape = RoundedCornerShape(20.dp)
                    )
                }

                if (showQueuePopup) {
                    AlertDialog(
                        onDismissRequest = { showQueuePopup = false },
                        title = {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.QueueMusic, contentDescription = null, tint = CleanPrimary)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Fila de Reprodução", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 18.sp)
                                }
                                if (waitingList.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.clearWaitingList() }) {
                                        Icon(Icons.Filled.DeleteSweep, contentDescription = "Limpar Tudo", tint = CleanLiveRed)
                                    }
                                }
                            }
                        },
                        text = {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 350.dp)
                            ) {
                                if (waitingList.isEmpty()) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Filled.FormatListBulleted, contentDescription = null, tint = CleanOutline, modifier = Modifier.size(48.dp))
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Text("Sua fila de reprodução está vazia.", color = CleanTextSecondary, fontSize = 12.sp)
                                        Text("Adicione episódios para ouvir em sequência.", color = CleanTextSecondary.copy(0.7f), fontSize = 10.sp)
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("${waitingList.size} episódios na fila", color = CleanTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        TextButton(onClick = { viewModel.shuffleWaitingList() }) {
                                            Text("Embaralhar", color = CleanPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    
                                    LazyColumn(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f, fill = false)
                                    ) {
                                        items(waitingList.size) { idx ->
                                            val qEpisode = waitingList[idx]
                                            Card(
                                                colors = CardDefaults.cardColors(containerColor = CleanBackground),
                                                border = BorderStroke(1.dp, CleanOutline.copy(0.12f)),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    AsyncImage(
                                                        model = qEpisode.creatorAvatar,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(36.dp).clip(RoundedCornerShape(6.dp)),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(qEpisode.title, color = CleanTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                        Text(qEpisode.creatorName, color = CleanTextSecondary, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    }
                                                    IconButton(
                                                        onClick = { viewModel.removeFromWaitingList(qEpisode) },
                                                        modifier = Modifier.size(28.dp)
                                                    ) {
                                                        Icon(Icons.Filled.Close, contentDescription = "Remover", tint = CleanLiveRed, modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            Button(onClick = { showQueuePopup = false }) {
                                Text("OK")
                            }
                        },
                        containerColor = CleanSurface,
                        shape = RoundedCornerShape(20.dp)
                    )
                }

                if (showCreatorProfileDialog) {
                    CreatorPodcastProfileDialog(
                        creatorEpisode = episode,
                        viewModel = viewModel,
                        onDismiss = { showCreatorProfileDialog = false },
                        onPlayEpisode = { ep -> viewModel.playEpisode(ep) },
                        onListenFull = { _ -> viewModel.playEpisode(episode, forceFull = true) }
                    )
                }
            }
        }
    }
}

// --- SCREEN 3: LOW LATENCY AUDIO LIVE STREAM SCREEN ---
@Composable
fun LiveStreamScreen(viewModel: CastViewModel) {
    val liveRoom by viewModel.liveRoom.collectAsStateWithLifecycle()
    var chatText by remember { mutableStateOf("") }
    val context = LocalContext.current
    val scrollState = rememberScrollState()

    // Auto scroll chat to bottom
    LaunchedEffect(liveRoom.chatMessages.size) {
        if (liveRoom.chatMessages.isNotEmpty()) {
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
            .statusBarsPadding()
    ) {
        // Upper room stats card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = CleanSurface),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, if (liveRoom.isStreaming) CleanLiveRed else CleanOutline.copy(0.3f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (liveRoom.isStreaming) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(CleanLiveRed)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("AO VIVO (ÁUDIO)", color = CleanLiveRed, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color.Gray)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("DISCUSSAO OFFLINE", color = Color.Gray, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.People, contentDescription = "People", tint = CleanPrimary, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("${liveRoom.viewerCount} ouvintes", color = CleanTextSecondary, fontSize = 12.sp)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        liveRoom.title,
                        color = CleanTextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("Canal: ${liveRoom.hostName}", color = CleanPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = { viewModel.toggleLiveStream() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (liveRoom.isStreaming) CleanLiveRed else CleanPrimary
                    ),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.testTag("join_live_stream_button")
                ) {
                    Text(
                        if (liveRoom.isStreaming) "Sair" else "Entrar",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }

        if (!liveRoom.isStreaming) {
            // Offline Intro screen
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .clip(CircleShape)
                        .background(CleanPurpleContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = "Mic info", tint = CleanPrimary, modifier = Modifier.size(48.dp))
                }
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    "Transmissões de Baixa Latência",
                    color = CleanTextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "Participe de salas de debate por voz em tempo real enquanto trabalha ou estuda. Troque ideias com especialistas e outros ouvintes focados sem distrações de vídeo.",
                    color = CleanTextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp
                )
                Spacer(modifier = Modifier.height(24.dp))
                Button(
                    onClick = { viewModel.toggleLiveStream() },
                    colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Participar do Debate de Hoje", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        } else {
            // Connected Live Room View
            Text(
                "PALCO PRINCIPAL",
                color = CleanPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )

            // Audio Speakers Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Host Card
                SpeakerWidget(
                    name = "Host (CastFlow)",
                    isSpeaking = true,
                    avatarUrl = "https://images.unsplash.com/photo-1618005182384-a83a8bd57fbe?auto=format&fit=crop&w=150&q=80",
                    isHost = true
                )

                // User Speaker Card
                if (liveRoom.isUserSpeaking) {
                    SpeakerWidget(
                        name = "Você",
                        isSpeaking = true,
                        avatarUrl = "https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=150&q=80",
                        isHost = false
                    )
                } else {
                    // Ask to talk widget card
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(80.dp)
                            .clickable { viewModel.requestToSpeak() }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .border(1.dp, CleanOutline, CircleShape)
                                .background(CleanSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Add mic", tint = CleanPrimary)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Subir ao Palco", color = CleanTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Action toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { viewModel.requestToSpeak() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (liveRoom.isUserSpeaking) CleanLiveRed else CleanPurpleContainer
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("request_talk_btn")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            if (liveRoom.isUserSpeaking) Icons.Filled.MicOff else Icons.Filled.Mic,
                            contentDescription = "Mic toggle",
                            tint = if (liveRoom.isUserSpeaking) Color.White else CleanPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            if (liveRoom.isUserSpeaking) "Desativar Microfone" else "Pedir para Falar (Voz)",
                            color = if (liveRoom.isUserSpeaking) Color.White else CleanPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }

                var showShareDialog by remember { mutableStateOf(false) }

                Button(
                    onClick = { showShareDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("share_room_btn")
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Share, contentDescription = "Share", tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Partilhar Link", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                    }
                }

                if (showShareDialog) {
                    ShareLiveRoomDialog(
                        roomTitle = liveRoom.title,
                        onDismiss = { showShareDialog = false }
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Low-latency Chat log area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(CleanSurface)
                    .padding(16.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Text(
                        "CHAT DA SALA EM TEMPO REAL",
                        color = CleanTextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(scrollState)
                    ) {
                        liveRoom.chatMessages.forEach { msg ->
                            if (msg.isSystem) {
                                Text(
                                    text = "[SISTEMA] ${msg.message}",
                                    color = CleanPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            } else {
                                Row(modifier = Modifier.padding(vertical = 4.dp)) {
                                    Text(
                                        text = "${msg.sender}: ",
                                        color = CleanTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                    Text(
                                        text = msg.message,
                                        color = CleanTextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Send bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = chatText,
                            onValueChange = { chatText = it },
                            placeholder = { Text("Envie uma mensagem no chat...", fontSize = 12.sp) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("live_chat_input_text"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CleanPrimary,
                                unfocusedBorderColor = CleanOutline
                            ),
                            shape = RoundedCornerShape(12.dp),
                            maxLines = 1
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                if (chatText.isNotBlank()) {
                                    viewModel.sendLiveChatMessage(chatText)
                                    chatText = ""
                                }
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(CleanPrimary)
                                .testTag("live_chat_send_btn")
                        ) {
                            Icon(Icons.Filled.Send, contentDescription = "Send", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SpeakerWidget(
    name: String,
    isSpeaking: Boolean,
    avatarUrl: String,
    isHost: Boolean
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(85.dp)
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .border(
                    2.dp,
                    if (isSpeaking) CleanPrimary else Color.Transparent,
                    CircleShape
                )
        ) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = "Speaker",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            if (isHost) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .clip(RoundedCornerShape(4.dp))
                        .background(CleanPrimary)
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text("Host", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            name,
            color = CleanTextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

// --- SCREEN 4: FAVORITES & SAVED EPISODES ---
@Composable
fun FavoritesScreen(
    viewModel: CastViewModel,
    onPlayEpisode: (PodcastEpisode) -> Unit
) {
    val offlineEpisodes by viewModel.offlineEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val isSummarizing by viewModel.isSummarizing.collectAsStateWithLifecycle()
    var showSummaryDialog by remember { mutableStateOf<PodcastEpisode?>(null) }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        // Header Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(CleanPurpleContainer)
                .padding(24.dp)
        ) {
            Column {
                Text(
                    text = "Favoritos & Salvos",
                    color = CleanPrimary,
                    fontWeight = FontWeight.Black,
                    fontSize = 22.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Acesse aqui os episódios ou cortes que você marcou como favoritos para ouvir a qualquer hora.",
                    color = CleanTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                text = "SUA COLEÇÃO (${offlineEpisodes.size})",
                color = CleanPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 12.dp)
            )

            if (offlineEpisodes.isEmpty()) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CleanSurface),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, CleanOutline.copy(0.3f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Filled.BookmarkBorder,
                            contentDescription = "Sem favoritos",
                            tint = CleanOutline,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "Nenhum episódio favoritado",
                            color = CleanTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Sempre que estiver ouvindo um corte e gostar dele, clique no botão de salvar (marcador) na barra de ações abaixo do play para acessá-lo facilmente por aqui!",
                            color = CleanTextSecondary,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            lineHeight = 18.sp
                        )
                    }
                }
            } else {
                offlineEpisodes.forEach { episode ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        colors = CardDefaults.cardColors(containerColor = CleanSurface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, CleanOutline.copy(0.3f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // Creator avatar or indicator
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(CleanPrimary.copy(0.1f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (episode.creatorAvatar.isNotEmpty()) {
                                        AsyncImage(
                                            model = episode.creatorAvatar,
                                            contentDescription = "Avatar",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Icon(
                                            Icons.Filled.MusicNote,
                                            contentDescription = "Podcast",
                                            tint = CleanPrimary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = episode.topic.uppercase(),
                                        color = CleanPrimary,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = episode.title,
                                        color = CleanTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = episode.creatorName,
                                        color = CleanTextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Filled.AccessTime,
                                        contentDescription = "Duração",
                                        tint = CleanTextSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = episode.cutDuration,
                                        color = CleanTextSecondary,
                                        fontSize = 11.sp
                                    )

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Icon(
                                        Icons.Filled.CloudDone,
                                        contentDescription = "Disponível",
                                        tint = CleanSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Offline",
                                        color = CleanSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Remove favorite
                                    IconButton(
                                        onClick = {
                                            viewModel.toggleSaveOffline(episode.id)
                                            Toast.makeText(context, "Removido dos favoritos!", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Bookmark,
                                            contentDescription = "Remover favorito",
                                            tint = CleanPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    // View AI Summary
                                    IconButton(
                                        onClick = {
                                            if (episode.summaryText == null) {
                                                viewModel.generateSummary(episode)
                                            }
                                            showSummaryDialog = episode
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.AutoAwesome,
                                            contentDescription = "Resumo IA",
                                            tint = if (episode.summaryText != null) CleanGold else CleanTextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }

                                    // Play Button
                                    Button(
                                        onClick = { onPlayEpisode(episode) },
                                        colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Filled.PlayArrow,
                                                contentDescription = "Ouvir",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Ouvir",
                                                color = Color.White,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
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
    }

    if (showSummaryDialog != null) {
        val activeSummEpisode = offlineEpisodes.find { it.id == showSummaryDialog!!.id } ?: showSummaryDialog!!
        SummaryOverlay(
            episode = activeSummEpisode,
            isSummarizing = isSummarizing == activeSummEpisode.id,
            onDismiss = { showSummaryDialog = null },
            onSaveOffline = {
                viewModel.toggleSaveOffline(activeSummEpisode.id)
                Toast.makeText(context, "Alterado estado de salvamento!", Toast.LENGTH_SHORT).show()
            },
            onGenerateSummary = {
                viewModel.generateSummary(activeSummEpisode)
            }
        )
    }
}

// --- SCREEN 5: CREATOR STUDIO & METRICS ---
@Composable
fun CreatorDashboardScreen(viewModel: CastViewModel) {
    val creatorStats by viewModel.creatorMetrics.collectAsStateWithLifecycle(initialValue = emptyList())
    
    var selectedCreatorId by remember { mutableStateOf("CastFlow Labs") }
    var selectedYoutubeUrl by remember { mutableStateOf("") }
    var cutStartText by remember { mutableStateOf("01:00") }
    var cutEndText by remember { mutableStateOf("03:30") }
    var cutTitleText by remember { mutableStateOf("") }
    
    val context = LocalContext.current

    val activeStats = creatorStats.find { it.creatorId == selectedCreatorId } ?: CreatorPerformance(
        creatorId = "CastFlow Labs", creatorName = "CastFlow Labs", totalListens = 1500, completionRate = 0.78f, averageListeningTime = 120, totalEarnedTips = 250, followerCount = 1200
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        // Title Bar
        Text(
            text = "Estúdio de Criação & Desempenho",
            color = CleanTextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            modifier = Modifier.padding(16.dp)
        )

        // Metrics Row Cards
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricSmallCard(
                    title = "Ouvintes Únicos",
                    value = "${activeStats.totalListens}",
                    icon = Icons.Filled.TrendingUp,
                    modifier = Modifier.weight(1f)
                )
                MetricSmallCard(
                    title = "Taxa de Retenção",
                    value = "${(activeStats.completionRate * 100).toInt()}%",
                    icon = Icons.Filled.PieChart,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricSmallCard(
                    title = "Engajamento",
                    value = "${activeStats.totalEarnedTips * 4} pts",
                    icon = Icons.Filled.Star,
                    modifier = Modifier.weight(1f)
                )
                MetricSmallCard(
                    title = "Seguidores Ativos",
                    value = "${activeStats.followerCount}",
                    icon = Icons.Filled.Favorite,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Tool: YouTube cut generator simulator (Creator cut simulator tools)
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            colors = CardDefaults.cardColors(containerColor = CleanSurface),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, CleanOutline.copy(0.3f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "CRIAR NOVO CORTE (IMPORTAR YOUTUBE)",
                    color = CleanPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Text(
                    "Criação simplificada: Insira uma URL de vídeo educativo e marque o trecho mais relevante de 2 a 5 minutos.",
                    color = CleanTextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                OutlinedTextField(
                    value = selectedYoutubeUrl,
                    onValueChange = { selectedYoutubeUrl = it },
                    label = { Text("Link do YouTube (ex: https://youtube.com/...)") },
                    placeholder = { Text("Cole o link aqui") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CleanPrimary,
                        unfocusedBorderColor = CleanOutline
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = cutTitleText,
                    onValueChange = { cutTitleText = it },
                    label = { Text("Título Curto Atraente") },
                    placeholder = { Text("Ex: Segredo Neurocientífico do Foco") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = CleanPrimary,
                        unfocusedBorderColor = CleanOutline
                    )
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = cutStartText,
                        onValueChange = { cutStartText = it },
                        label = { Text("Início (MM:SS)") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CleanPrimary,
                            unfocusedBorderColor = CleanOutline
                        )
                    )
                    OutlinedTextField(
                        value = cutEndText,
                        onValueChange = { cutEndText = it },
                        label = { Text("Fim (MM:SS)") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CleanPrimary,
                            unfocusedBorderColor = CleanOutline
                        )
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        if (selectedYoutubeUrl.isBlank() || cutTitleText.isBlank()) {
                            Toast.makeText(context, "Preencha todos os campos para simular o corte!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Corte criado com sucesso! Em instantes a IA do Gemini gerará o resumo educativo automático.", Toast.LENGTH_LONG).show()
                            selectedYoutubeUrl = ""
                            cutTitleText = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.ContentCut, contentDescription = "Cut icon", tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Processar & Publicar Corte", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun MetricSmallCard(
    title: String,
    value: String,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = CleanSurface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, CleanOutline.copy(0.3f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Icon(icon, contentDescription = title, tint = CleanPrimary, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.height(12.dp))
            Text(title, color = CleanTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(2.dp))
            Text(value, color = CleanTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Black)
        }
    }
}

// --- SCREEN 6: PROFILE & CUSTOM THEMED PLAYLISTS ---
@Composable
fun ProfileStatCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    iconTint: Color = CleanPrimary
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(4.dp),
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
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = value,
                    fontWeight = FontWeight.Black,
                    fontSize = 14.sp,
                    color = CleanTextPrimary
                )
                Text(
                    text = label,
                    fontSize = 10.sp,
                    color = CleanTextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun ThemeSelectorCard(
    theme: AppTheme,
    title: String,
    description: String,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    val themeBg = when (theme) {
        AppTheme.POCKET_DARK -> Color(0xFF0F0F11)
        AppTheme.POCKET_LIGHT -> Color(0xFFF8F9FA)
        AppTheme.COSMIC_NAVY -> Color(0xFF0A1128)
        AppTheme.FOREST_WARM -> Color(0xFF0B1411)
        AppTheme.AMOLED_BLACK -> Color(0xFF000000)
    }

    val themeAccent = when (theme) {
        AppTheme.POCKET_DARK -> Color(0xFFFF5A5F)
        AppTheme.POCKET_LIGHT -> Color(0xFFFF5A5F)
        AppTheme.COSMIC_NAVY -> Color(0xFF00D2FF)
        AppTheme.FOREST_WARM -> Color(0xFFFFB300)
        AppTheme.AMOLED_BLACK -> Color(0xFFFF2A5F)
    }

    val themeSurface = when (theme) {
        AppTheme.POCKET_DARK -> Color(0xFF1B1B1F)
        AppTheme.POCKET_LIGHT -> Color(0xFFFFFFFF)
        AppTheme.COSMIC_NAVY -> Color(0xFF14224A)
        AppTheme.FOREST_WARM -> Color(0xFF172C26)
        AppTheme.AMOLED_BLACK -> Color(0xFF121212)
    }

    Card(
        modifier = Modifier
            .width(150.dp)
            .padding(4.dp)
            .clickable { onSelect() },
        colors = CardDefaults.cardColors(containerColor = CleanSurface),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) CleanPrimary else CleanOutline.copy(alpha = 0.2f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(themeBg)
                    .padding(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(themeAccent)
                    )
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(themeSurface)
                    )
                }
                
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = "Selected",
                        tint = CleanPrimary,
                        modifier = Modifier
                            .size(16.dp)
                            .align(Alignment.TopEnd)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(6.dp))
            
            Text(
                text = title,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = CleanTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            
            Text(
                text = description,
                fontSize = 9.sp,
                color = CleanTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

data class ProfileBlock(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color
)

@Composable
fun ProfileBlockTile(
    block: ProfileBlock,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("profile_block_${block.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) block.color.copy(alpha = 0.15f) else CleanSurface
        ),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) block.color else CleanOutline.copy(alpha = 0.15f)
        )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isSelected) block.color else block.color.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = block.icon,
                    contentDescription = block.title,
                    tint = if (isSelected) Color.White else block.color,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = block.title,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = CleanTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = block.subtitle,
                fontSize = 9.sp,
                color = CleanTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ProfilePlaylistScreen(
    viewModel: CastViewModel,
    onPlayEpisode: (PodcastEpisode) -> Unit
) {
    val playlists by viewModel.playlists.collectAsStateWithLifecycle(initialValue = emptyList())
    val episodes by viewModel.allEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val offlineEpisodes by viewModel.offlineEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val storageLimitMB by viewModel.storageLimitMB.collectAsStateWithLifecycle(initialValue = 1000)
    val selectedTopics by viewModel.selectedTopics.collectAsStateWithLifecycle()
    val waitingList by viewModel.waitingList.collectAsStateWithLifecycle(initialValue = emptyList())
    val userStatsState by viewModel.userStats.collectAsStateWithLifecycle(initialValue = null)

    val listeningHistory by viewModel.listeningHistory.collectAsStateWithLifecycle(initialValue = emptyList())
    val generatedTranscripts by viewModel.generatedTranscripts.collectAsStateWithLifecycle(initialValue = emptyMap())
    val isTranscribing by viewModel.isTranscribing.collectAsStateWithLifecycle()
    val collectionFolders by viewModel.collectionFolders.collectAsStateWithLifecycle()
    val savedFeeds by viewModel.savedRssFeeds.collectAsStateWithLifecycle(initialValue = emptyList())

    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var newPlaylistTheme by remember { mutableStateOf("Tecnologia") }
    var showLiveStream by remember { mutableStateOf(false) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var showAddFeedToFolderDialog by remember { mutableStateOf(false) }
    var activeFolderForAddFeed by remember { mutableStateOf<com.example.ui.viewmodel.CollectionFolder?>(null) }

    // Active block selector state for the top block grid
    var activeBlock by remember { mutableStateOf("themes") }

    var isStatsExpanded by remember { mutableStateOf(true) }
    var isThemesExpanded by remember { mutableStateOf(true) }
    var isPlaylistsExpanded by remember { mutableStateOf(true) }
    var isDownloadsExpanded by remember { mutableStateOf(true) }
    var isQueueExpanded by remember { mutableStateOf(true) }
    var isHistoryExpanded by remember { mutableStateOf(true) }
    var isTranscriptsExpanded by remember { mutableStateOf(true) }
    var isFoldersExpanded by remember { mutableStateOf(true) }

    val context = LocalContext.current

    val topicsList = listOf("Tecnologia", "Produtividade", "Ciência", "Negócios", "Educação")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
    ) {
        // --- 1. BANNER PROFILE CARD (Pocket Casts style) ---
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(CleanPurpleContainer)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(CleanPrimary, CleanPrimary.copy(alpha = 0.5f))
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "JC",
                        color = Color.White,
                        fontWeight = FontWeight.Black,
                        fontSize = 24.sp
                    )
                }
                
                Spacer(modifier = Modifier.width(16.dp))
                
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "João Cussondama",
                            color = CleanTextPrimary,
                            fontWeight = FontWeight.Black,
                            fontSize = 18.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Premium",
                            tint = CleanPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = "joaocussondama@gmail.com",
                        color = CleanTextSecondary,
                        fontSize = 11.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = CleanPrimary.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, CleanPrimary.copy(alpha = 0.3f))
                    ) {
                        Text(
                            text = "Ovinte Premium",
                            color = CleanPrimary,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            // Gamified Progress Bar
            val nextLevelPoints = (userStatsState?.level ?: 3) * 500
            val currentPoints = userStatsState?.totalPoints ?: 450
            val progress = (currentPoints.toFloat() / nextLevelPoints.toFloat()).coerceIn(0f, 1f)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Próximo Nível",
                        color = CleanTextSecondary,
                        fontSize = 10.sp
                    )
                    Text(
                        text = "$currentPoints / $nextLevelPoints XP",
                        color = CleanPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = CleanPrimary,
                    trackColor = CleanOutline.copy(alpha = 0.15f)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // --- 2. LIVE RADIO STATION SHORTCUT ---
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clickable { showLiveStream = true },
            colors = CardDefaults.cardColors(containerColor = CleanSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(CleanLiveRed.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Filled.Mic, contentDescription = "Ao Vivo", tint = CleanLiveRed)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Rádio Educativa Ao Vivo",
                        fontWeight = FontWeight.Bold,
                        color = CleanTextPrimary,
                        fontSize = 14.sp
                    )
                    Text(
                        "Converse em tempo real com outros ouvintes",
                        color = CleanTextSecondary,
                        fontSize = 11.sp
                    )
                }
                Icon(Icons.Filled.ChevronRight, contentDescription = "Entrar", tint = CleanTextSecondary)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // --- 3. TOP INTERACTIVE BLOCKS GRID ---
        val profileBlocks = remember {
            listOf(
                ProfileBlock("themes", "Temas", "Aparência", Icons.Filled.Palette, CleanPrimary),
                ProfileBlock("stats", "Estatísticas", "Progresso", Icons.Filled.Equalizer, CleanGold),
                ProfileBlock("playlists", "Playlists", "Minhas Listas", Icons.Filled.PlaylistPlay, Color(0xFF4CAF50)),
                ProfileBlock("downloads", "Downloads", "Ficheiros", Icons.Filled.Download, Color(0xFFFF9800)),
                ProfileBlock("history", "Histórico", "Ouvidos", Icons.Filled.History, Color(0xFF9C27B0)),
                ProfileBlock("transcripts", "Transcrições", "IA Texto", Icons.Filled.TextFields, Color(0xFF00BCD4))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = "PAINEL DE RECURSOS",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = CleanPrimary,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                profileBlocks.take(3).forEach { block ->
                    Box(modifier = Modifier.weight(1f)) {
                        ProfileBlockTile(
                            block = block,
                            isSelected = activeBlock == block.id,
                            onClick = { activeBlock = block.id }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                profileBlocks.drop(3).forEach { block ->
                    Box(modifier = Modifier.weight(1f)) {
                        ProfileBlockTile(
                            block = block,
                            isSelected = activeBlock == block.id,
                            onClick = { activeBlock = block.id }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // SECTION: THEMES (Exclusive theme switcher)
        if (activeBlock == "themes") {
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(containerColor = CleanSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Palette, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Temas do Aplicativo", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 14.sp)
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CleanOutline.copy(0.15f)))
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Escolha um tema visual exclusivo inspirado no Pocket Casts para personalizar toda a interface do aplicativo imediatamente:",
                        color = CleanTextSecondary,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            ThemeSelectorCard(
                                theme = AppTheme.POCKET_DARK,
                                title = "Pocket Dark",
                                description = "Carvão escuro clássico",
                                isSelected = currentAppTheme == AppTheme.POCKET_DARK,
                                onSelect = { viewModel.selectTheme(AppTheme.POCKET_DARK) }
                            )
                        }
                        item {
                            ThemeSelectorCard(
                                theme = AppTheme.POCKET_LIGHT,
                                title = "Pocket Light",
                                description = "Branco limpo minimalista",
                                isSelected = currentAppTheme == AppTheme.POCKET_LIGHT,
                                onSelect = { viewModel.selectTheme(AppTheme.POCKET_LIGHT) }
                            )
                        }
                        item {
                            ThemeSelectorCard(
                                theme = AppTheme.COSMIC_NAVY,
                                title = "Cosmic Navy",
                                description = "Azul profundo espacial",
                                isSelected = currentAppTheme == AppTheme.COSMIC_NAVY,
                                onSelect = { viewModel.selectTheme(AppTheme.COSMIC_NAVY) }
                            )
                        }
                        item {
                            ThemeSelectorCard(
                                theme = AppTheme.FOREST_WARM,
                                title = "Forest Warm",
                                description = "Verde botânico e dourado",
                                isSelected = currentAppTheme == AppTheme.FOREST_WARM,
                                onSelect = { viewModel.selectTheme(AppTheme.FOREST_WARM) }
                            )
                        }
                        item {
                            ThemeSelectorCard(
                                theme = AppTheme.AMOLED_BLACK,
                                title = "AMOLED Black",
                                description = "Preto puro economiza bateria",
                                isSelected = currentAppTheme == AppTheme.AMOLED_BLACK,
                                onSelect = { viewModel.selectTheme(AppTheme.AMOLED_BLACK) }
                            )
                        }
                    }
                }
            }
        }
        }

        // SECTION: STATISTICS
        if (activeBlock == "stats") {
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(containerColor = CleanSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Equalizer, contentDescription = null, tint = CleanGold, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Estatísticas de Audição", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 14.sp)
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CleanOutline.copy(0.15f)))
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f)) {
                            ProfileStatCard(
                                icon = Icons.Filled.Headset,
                                value = "${userStatsState?.todayMinutesListened?.toInt() ?: 12} min",
                                label = "Tempo Ouvido"
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            ProfileStatCard(
                                icon = Icons.Filled.Bolt,
                                value = "${userStatsState?.streakDays ?: 3} dias",
                                label = "Sequência Ativa",
                                iconTint = Color(0xFFFF9800)
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.weight(1f)) {
                            ProfileStatCard(
                                icon = Icons.Filled.Star,
                                value = "Nível ${userStatsState?.level ?: 3}",
                                label = "Nível do Ovinte",
                                iconTint = CleanGold
                            )
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            ProfileStatCard(
                                icon = Icons.Filled.CheckCircle,
                                value = "${playlists.size + offlineEpisodes.size + 4} episódios",
                                label = "Ouvidos",
                                iconTint = Color(0xFF4CAF50)
                            )
                        }
                    }
                }
            }
        }
        }

        // SECTION: PLAYLISTS
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(containerColor = CleanSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isPlaylistsExpanded = !isPlaylistsExpanded }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Folder, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Playlists Personalizadas (${playlists.size})", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 14.sp)
                    }
                    Icon(
                        imageVector = if (isPlaylistsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = CleanTextSecondary
                    )
                }
                if (isPlaylistsExpanded) {
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CleanOutline.copy(0.15f)))
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "PLAYLISTS CRIADAS",
                                color = CleanPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(onClick = { showCreatePlaylistDialog = true }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Add, contentDescription = "Add", modifier = Modifier.size(16.dp))
                                    Text("Nova Playlist", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }

                        if (playlists.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Filled.FolderOpen, contentDescription = "Vazio", tint = CleanOutline, modifier = Modifier.size(32.dp))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    "Nenhuma playlist criada.",
                                    color = CleanTextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            playlists.forEach { playlist ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    colors = CardDefaults.cardColors(containerColor = CleanBackground),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column {
                                            Text(playlist.name, color = CleanTextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Text("Tópico: ${playlist.theme}", color = CleanPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        IconButton(onClick = { viewModel.deletePlaylist(playlist) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Deletar", tint = CleanLiveRed.copy(0.7f), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }



        // SECTION: OFFLINE DOWNLOADS
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(containerColor = CleanSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isDownloadsExpanded = !isDownloadsExpanded }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Trechos Salvos Offline (${offlineEpisodes.size})", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 14.sp)
                    }
                    Icon(
                        imageVector = if (isDownloadsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = CleanTextSecondary
                    )
                }
                if (isDownloadsExpanded) {
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CleanOutline.copy(0.15f)))
                    Column(modifier = Modifier.padding(16.dp)) {
                        // --- GERENCIADOR DE ARMAZENAMENTO (Storage Manager) ---
                        val usedMB = offlineEpisodes.size * 15.2f
                        val usageRatio = (usedMB / storageLimitMB.toFloat()).coerceIn(0f, 1f)
                        
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CleanBackground, RoundedCornerShape(12.dp))
                                .border(BorderStroke(1.dp, CleanOutline.copy(0.15f)), RoundedCornerShape(12.dp))
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.PieChart, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Uso do Armazenamento", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 12.sp)
                                }
                                if (offlineEpisodes.isNotEmpty()) {
                                    TextButton(
                                        onClick = { viewModel.clearAllOfflineEpisodes() },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) {
                                        Text("Limpar Tudo", color = CleanLiveRed, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { usageRatio },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = if (usageRatio > 0.85f) CleanLiveRed else CleanPrimary,
                                trackColor = CleanOutline.copy(alpha = 0.15f)
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = String.format(java.util.Locale.US, "%.1f MB de %d MB usados", usedMB, storageLimitMB),
                                    color = CleanTextSecondary,
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "${offlineEpisodes.size} episódios",
                                    color = CleanTextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("LIMITE DE ARMAZENAMENTO:", color = CleanPrimary, fontWeight = FontWeight.Bold, fontSize = 9.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(200, 500, 1000, 2000).forEach { limit ->
                                    val isSelected = storageLimitMB == limit
                                    val labelText = if (limit >= 1000) "${limit / 1000} GB" else "$limit MB"
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { viewModel.setStorageLimitMB(limit) },
                                        color = if (isSelected) CleanPrimary else CleanSurface,
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, if (isSelected) CleanPrimary else CleanOutline.copy(0.2f))
                                    ) {
                                        Text(
                                            text = labelText,
                                            color = if (isSelected) Color.White else CleanTextPrimary,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                        
                        Spacer(modifier = Modifier.height(12.dp))

                        if (offlineEpisodes.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Filled.FileDownloadOff, contentDescription = "Vazio", tint = CleanOutline, modifier = Modifier.size(32.dp))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    "Nenhum episódio salvo offline.",
                                    color = CleanTextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            offlineEpisodes.forEach { episode ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clickable { onPlayEpisode(episode) },
                                    colors = CardDefaults.cardColors(containerColor = CleanBackground),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.FileDownloadDone, contentDescription = "Saved", tint = CleanPrimary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                episode.title,
                                                color = CleanTextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text("Canal: ${episode.creatorName}", color = CleanTextSecondary, fontSize = 11.sp)
                                        }
                                        Icon(Icons.Filled.PlayArrow, contentDescription = "Tocar", tint = CleanPrimary, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // SECTION: PLAYBACK QUEUE (Fila)
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(containerColor = CleanSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isQueueExpanded = !isQueueExpanded }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.QueueMusic, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Fila de Espera (${waitingList.size})", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 14.sp)
                    }
                    Icon(
                        imageVector = if (isQueueExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = CleanTextSecondary
                    )
                }
                if (isQueueExpanded) {
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CleanOutline.copy(0.15f)))
                    Column(modifier = Modifier.padding(16.dp)) {
                        if (waitingList.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Filled.QueuePlayNext, contentDescription = "Fila vazia", tint = CleanOutline, modifier = Modifier.size(32.dp))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    "Fila de reprodução vazia.",
                                    color = CleanTextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            waitingList.forEach { episode ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clickable { onPlayEpisode(episode) },
                                    colors = CardDefaults.cardColors(containerColor = CleanBackground),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.QueuePlayNext, contentDescription = "Queue item", tint = CleanPrimary, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                episode.title,
                                                color = CleanTextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text("Canal: ${episode.creatorName}", color = CleanTextSecondary, fontSize = 11.sp)
                                        }
                                        IconButton(onClick = { viewModel.removeFromWaitingList(episode) }, modifier = Modifier.size(32.dp)) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Remover", tint = CleanLiveRed.copy(0.7f), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { viewModel.shuffleWaitingList() }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Shuffle, contentDescription = "Embaralhar", tint = CleanPrimary, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Embaralhar fila", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = CleanPrimary)
                                    }
                                }
                                TextButton(
                                    onClick = { viewModel.clearWaitingList() }
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.ClearAll, contentDescription = "Limpar", modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Limpar fila", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = CleanLiveRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // SECTION: LISTENING HISTORY (Histórico)
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(containerColor = CleanSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isHistoryExpanded = !isHistoryExpanded }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Histórico de Ouvidos (${listeningHistory.size})", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 14.sp)
                    }
                    Icon(
                        imageVector = if (isHistoryExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = CleanTextSecondary
                    )
                }
                if (isHistoryExpanded) {
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CleanOutline.copy(0.15f)))
                    Column(modifier = Modifier.padding(16.dp)) {
                        if (listeningHistory.isEmpty()) {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Filled.HistoryToggleOff, contentDescription = "Vazio", tint = CleanOutline, modifier = Modifier.size(32.dp))
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    "Nenhum episódio no histórico ainda.",
                                    color = CleanTextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        } else {
                            listeningHistory.forEach { episode ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clickable { onPlayEpisode(episode) },
                                    colors = CardDefaults.cardColors(containerColor = CleanBackground),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.Headset, contentDescription = "History item", tint = CleanPrimary, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                episode.title,
                                                color = CleanTextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text("Canal: ${episode.creatorName}", color = CleanTextSecondary, fontSize = 11.sp)
                                        }
                                        Icon(Icons.Filled.PlayArrow, contentDescription = "Tocar", tint = CleanPrimary, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                onClick = { viewModel.clearListeningHistory() },
                                modifier = Modifier.align(Alignment.End)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Limpar", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Limpar histórico", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = CleanLiveRed)
                                }
                            }
                        }
                    }
                }
            }
        }

        // SECTION: AI TRANSCRIPTS (Transcrições)
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(containerColor = CleanSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isTranscriptsExpanded = !isTranscriptsExpanded }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Description, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Transcrições Inteligentes com IA", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 14.sp)
                    }
                    Icon(
                        imageVector = if (isTranscriptsExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = CleanTextSecondary
                    )
                }
                if (isTranscriptsExpanded) {
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CleanOutline.copy(0.15f)))
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Gere transcrições textuais completas e com marcações de tempo instantaneamente utilizando IA a partir de qualquer episódio estudado:",
                            color = CleanTextSecondary,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )

                        val availableEpisodes = episodes.take(6)
                        if (availableEpisodes.isEmpty()) {
                            Text("Inscreva-se em canais para carregar episódios transcrevíveis.", color = CleanTextSecondary, fontSize = 12.sp)
                        } else {
                            availableEpisodes.forEach { episode ->
                                val hasTranscript = generatedTranscripts.containsKey(episode.id)
                                val isTranscribingThis = isTranscribing == episode.id

                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    colors = CardDefaults.cardColors(containerColor = CleanBackground),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, CleanOutline.copy(0.12f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    episode.title,
                                                    color = CleanTextPrimary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text("Tema: ${episode.topic}", color = CleanPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Button(
                                                onClick = {
                                                    if (!hasTranscript && !isTranscribingThis) {
                                                        viewModel.generateTranscript(episode)
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = if (hasTranscript) CleanPrimary.copy(alpha = 0.15f) else CleanPrimary
                                                ),
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.height(28.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                                            ) {
                                                Text(
                                                    text = if (hasTranscript) "Ver Transcrição" else "Gerar IA",
                                                    color = if (hasTranscript) CleanPrimary else Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }

                                        if (isTranscribingThis) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Column {
                                                Text("IA transcrevendo áudio... aguarde", color = CleanPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                                Spacer(modifier = Modifier.height(4.dp))
                                                LinearProgressIndicator(
                                                    modifier = Modifier.fillMaxWidth().height(3.dp),
                                                    color = CleanPrimary
                                                )
                                            }
                                        }

                                        if (hasTranscript) {
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(CleanSurface)
                                                    .border(1.dp, CleanOutline.copy(0.15f), RoundedCornerShape(8.dp))
                                                    .padding(10.dp)
                                            ) {
                                                Text(
                                                    text = generatedTranscripts[episode.id] ?: "",
                                                    color = CleanTextPrimary,
                                                    fontSize = 11.sp,
                                                    lineHeight = 16.sp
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
        }

        // SECTION: COLLECTION FOLDERS (Pastas)
        Card(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            colors = CardDefaults.cardColors(containerColor = CleanSurface),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { isFoldersExpanded = !isFoldersExpanded }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.FolderSpecial, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text("Organizar Coleção em Pastas", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 14.sp)
                    }
                    Icon(
                        imageVector = if (isFoldersExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = null,
                        tint = CleanTextSecondary
                    )
                }
                if (isFoldersExpanded) {
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CleanOutline.copy(0.15f)))
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "MINHAS PASTAS",
                                color = CleanPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(onClick = { showCreateFolderDialog = true }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.CreateNewFolder, contentDescription = "Add Folder", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Nova Pasta", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }

                        if (collectionFolders.isEmpty()) {
                            Text("Nenhuma pasta de coleção criada.", color = CleanTextSecondary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
                        } else {
                            collectionFolders.forEach { folder ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    colors = CardDefaults.cardColors(containerColor = CleanBackground),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Filled.FolderZip, contentDescription = "Folder icon", tint = CleanPrimary, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(folder.name, color = CleanTextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            }
                                            Row {
                                                IconButton(
                                                    onClick = {
                                                        activeFolderForAddFeed = folder
                                                        showAddFeedToFolderDialog = true
                                                    },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Filled.AddCircle, contentDescription = "Add feed to folder", tint = CleanPrimary, modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(
                                                    onClick = { viewModel.deleteFolder(folder.id) },
                                                    modifier = Modifier.size(28.dp)
                                                ) {
                                                    Icon(Icons.Filled.Delete, contentDescription = "Deletar pasta", tint = CleanLiveRed.copy(0.7f), modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }

                                        if (folder.feedUrls.isEmpty()) {
                                            Text(
                                                "Pasta vazia. Adicione canais inscritos para organizar.",
                                                color = CleanTextSecondary,
                                                fontSize = 11.sp,
                                                modifier = Modifier.padding(top = 4.dp, start = 26.dp)
                                            )
                                        } else {
                                            Spacer(modifier = Modifier.height(4.dp))
                                            folder.feedUrls.forEach { feedUrl ->
                                                val matchingFeed = savedFeeds.find { it.feedUrl == feedUrl }
                                                val displayName = matchingFeed?.title ?: feedUrl.substringAfter("://").take(30) + "..."
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(vertical = 2.dp, horizontal = 26.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        displayName,
                                                        color = CleanTextPrimary,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    IconButton(
                                                        onClick = { viewModel.removeFeedFromFolder(folder.id, feedUrl) },
                                                        modifier = Modifier.size(20.dp)
                                                    ) {
                                                        Icon(Icons.Filled.RemoveCircleOutline, contentDescription = "Remover", tint = CleanLiveRed.copy(0.8f), modifier = Modifier.size(14.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(40.dp))
    }

    // Folder creation dialog
    if (showCreateFolderDialog) {
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            title = { Text("Criar Nova Pasta", fontWeight = FontWeight.Bold, color = CleanTextPrimary) },
            text = {
                Column {
                    Text("Defina um nome para agrupar e organizar seus canais de podcast favoritos:", fontSize = 11.sp, color = CleanTextSecondary)
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = newFolderName,
                        onValueChange = { newFolderName = it },
                        placeholder = { Text("ex: Programação Funcional") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newFolderName.isNotBlank()) {
                            viewModel.createFolder(newFolderName)
                            newFolderName = ""
                            showCreateFolderDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)
                ) {
                    Text("Criar", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Add Feed To Folder Dialog
    if (showAddFeedToFolderDialog && activeFolderForAddFeed != null) {
        val folder = activeFolderForAddFeed!!
        AlertDialog(
            onDismissRequest = { showAddFeedToFolderDialog = false },
            title = { Text("Adicionar Canal à Pasta", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text("Adicione um dos seus canais inscritos à pasta \"${folder.name}\":", fontSize = 11.sp, color = CleanTextSecondary)
                    Spacer(modifier = Modifier.height(12.dp))
                    if (savedFeeds.isEmpty()) {
                        Text("Inscreva-se em podcasts primeiro para organizá-los.", color = CleanLiveRed, fontSize = 12.sp)
                    } else {
                        Column(
                            modifier = Modifier.heightIn(max = 200.dp).verticalScroll(rememberScrollState())
                        ) {
                            savedFeeds.forEach { feed ->
                                val isAlreadyInFolder = folder.feedUrls.contains(feed.feedUrl)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (!isAlreadyInFolder) {
                                                viewModel.addFeedToFolder(folder.id, feed.feedUrl)
                                                showAddFeedToFolderDialog = false
                                            }
                                        }
                                        .padding(vertical = 10.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        feed.title,
                                        color = if (isAlreadyInFolder) CleanTextSecondary else CleanTextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isAlreadyInFolder) {
                                        Text("Já adicionado", color = CleanPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    } else {
                                        Icon(Icons.Filled.Add, contentDescription = "Add", tint = CleanPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(CleanOutline.copy(0.1f)))
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showAddFeedToFolderDialog = false }) {
                    Text("Fechar")
                }
            }
        )
    }

    // Playlist creation dialog
    if (showCreatePlaylistDialog) {
            AlertDialog(
                onDismissRequest = { showCreatePlaylistDialog = false },
                title = { Text("Nova Playlist de Estudos") },
                text = {
                    Column {
                        OutlinedTextField(
                            value = newPlaylistName,
                            onValueChange = { newPlaylistName = it },
                            label = { Text("Nome da Playlist") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Selecione o Tópico Principal", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CleanPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyRow {
                            items(topicsList) { topic ->
                                val isSelected = newPlaylistTheme == topic
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { newPlaylistTheme = topic },
                                    label = { Text(topic) },
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (newPlaylistName.isNotBlank()) {
                                viewModel.createPlaylist(newPlaylistName, newPlaylistTheme, emptyList())
                                newPlaylistName = ""
                                showCreatePlaylistDialog = false
                                Toast.makeText(context, "Playlist criada com sucesso!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)
                    ) {
                        Text("Criar")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showCreatePlaylistDialog = false }) {
                        Text("Cancelar")
                    }
                }
            )
        }

        if (showLiveStream) {
            androidx.compose.ui.window.Dialog(
                onDismissRequest = { showLiveStream = false },
                properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
            ) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CleanSurface)
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Transmissão Ao Vivo", fontWeight = FontWeight.Bold, color = CleanTextPrimary, fontSize = 16.sp)
                            IconButton(onClick = { showLiveStream = false }) {
                                Icon(Icons.Filled.Close, contentDescription = "Fechar", tint = CleanTextPrimary)
                            }
                        }
                        Box(modifier = Modifier.weight(1f)) {
                            LiveStreamScreen(viewModel = viewModel)
                        }
                    }
                }
            }
        }
}

// --- OVERLAYS AND SHEETS ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryOverlay(
    episode: PodcastEpisode,
    isSummarizing: Boolean,
    onDismiss: () -> Unit,
    onSaveOffline: () -> Unit,
    onGenerateSummary: () -> Unit
) {
    val context = LocalContext.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CleanBackground,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
        ) {
            // Header Title
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(CleanPurpleContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            tint = CleanPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Resumo Inteligente por IA",
                            color = CleanTextPrimary,
                            fontWeight = FontWeight.Black,
                            fontSize = 17.sp
                        )
                        Text(
                            text = episode.title,
                            color = CleanTextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row {
                    if (episode.summaryText != null) {
                        IconButton(
                            onClick = {
                                val clip = android.content.ClipData.newPlainText("Resumo IA", episode.summaryText)
                                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "Resumo copiado!", Toast.LENGTH_SHORT).show()
                            }
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copiar", tint = CleanPrimary)
                        }
                    }
                    IconButton(
                        onClick = onSaveOffline,
                        modifier = Modifier.testTag("save_offline_btn")
                    ) {
                        Icon(
                            if (episode.isSavedForOffline) Icons.Filled.FileDownloadDone else Icons.Outlined.FileDownload,
                            contentDescription = "Salvar Offline",
                            tint = CleanPrimary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (isSummarizing) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    colors = CardDefaults.cardColors(containerColor = CleanSurface),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = CleanPrimary)
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "O Gemini está a sintetizar os tópicos do áudio...",
                            color = CleanTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "A extrair os momentos decisivos para uma leitura agradável",
                            color = CleanTextSecondary,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                if (episode.summaryText != null) {
                    val rawLines = episode.summaryText!!.split("\n").filter { it.isNotBlank() }

                    // Card 1: Visão Geral / Síntese
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CleanSurface),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.15f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("📌", fontSize = 16.sp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "SÍNTESE EXECUTIVA",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = CleanPrimary,
                                    letterSpacing = 1.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = rawLines.firstOrNull() ?: episode.summaryText!!,
                                color = CleanTextPrimary,
                                fontSize = 14.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Card 2: Pontos Chave & Destaques
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CleanSurface),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.15f))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("💡", fontSize = 16.sp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "PONTOS-CHAVE & INSIGHTS",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    color = CleanPrimary,
                                    letterSpacing = 1.sp
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))

                            val keyPoints = if (rawLines.size > 1) rawLines.drop(1) else listOf(episode.summaryText!!)
                            keyPoints.forEachIndexed { idx, line ->
                                Row(
                                    modifier = Modifier.padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Surface(
                                        color = CleanPurpleContainer,
                                        shape = CircleShape,
                                        modifier = Modifier.size(20.dp).padding(top = 2.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "${idx + 1}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = CleanPrimary
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = line.removePrefix("-").removePrefix("•").trim(),
                                        color = CleanTextPrimary,
                                        fontSize = 13.sp,
                                        lineHeight = 20.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Ainda não gerou o resumo inteligente deste episódio.",
                            color = CleanTextSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )
                        Button(
                            onClick = onGenerateSummary,
                            colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(0.85f).height(48.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.AutoAwesome, contentDescription = "Gerar", tint = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Gerar Resumo por IA com Gemini", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RssCurationScreen(
    viewModel: CastViewModel,
    onPlayEpisode: (PodcastEpisode) -> Unit,
    onListenFull: (String) -> Unit
) {
    val curatedFeeds by viewModel.curatedRssFeeds.collectAsStateWithLifecycle()
    val savedFeeds by viewModel.savedRssFeeds.collectAsStateWithLifecycle()
    val rssEpisodes by viewModel.rssEpisodes.collectAsStateWithLifecycle()
    val isLoadingRss by viewModel.isLoadingRss.collectAsStateWithLifecycle()
    val rssError by viewModel.rssError.collectAsStateWithLifecycle()
    val selectedRssFeedUrl by viewModel.selectedRssFeedUrl.collectAsStateWithLifecycle()
    val offlineEpisodes by viewModel.offlineEpisodes.collectAsStateWithLifecycle(initialValue = emptyList())
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val isSearchingNetwork by viewModel.isSearchingNetwork.collectAsStateWithLifecycle()

    var activeSubTab by remember { mutableStateOf("discover") } // "discover" or "library"
    var isGridView by remember { mutableStateOf(true) }
    var customUrlText by remember { mutableStateOf("") }
    var channelSearchQuery by remember { mutableStateOf("") }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var isRssInputExpanded by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(channelSearchQuery) {
        if (channelSearchQuery.isNotBlank()) {
            delay(600)
            viewModel.searchPodcastsOnNetwork(channelSearchQuery.trim())
        } else {
            viewModel.searchPodcastsOnNetwork("")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
            .statusBarsPadding()
    ) {
        if (selectedRssFeedUrl == null || selectedRssFeedUrl == "") {
            // MAIN FEED CATALOG & SUBSCRIPTION VIEW (Pocket Casts Redesign)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Header Row (Sleek Collapsible Search & Action Buttons)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isSearchExpanded) {
                        Text(
                            "Descobrir",
                            color = CleanTextPrimary,
                            fontWeight = FontWeight.Black,
                            fontSize = 24.sp
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            IconButton(
                                onClick = { isSearchExpanded = true },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(CleanSurface)
                                    .size(40.dp)
                                    .testTag("collapsed_discover_search")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Search,
                                    contentDescription = "Pesquisar",
                                    tint = CleanPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { isRssInputExpanded = !isRssInputExpanded },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isRssInputExpanded) CleanPrimary.copy(alpha = 0.15f) else CleanSurface)
                                    .size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AddLink,
                                    contentDescription = "Adicionar RSS",
                                    tint = CleanPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    } else {
                        // Wide Sleek Search field taking up the entire row
                        OutlinedTextField(
                            value = channelSearchQuery,
                            onValueChange = { channelSearchQuery = it },
                            placeholder = { Text("Pesquisar no catálogo...", fontSize = 12.sp, color = CleanTextSecondary.copy(0.7f)) },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Pesquisar", tint = CleanPrimary, modifier = Modifier.size(16.dp)) },
                            trailingIcon = {
                                IconButton(
                                    onClick = { 
                                        channelSearchQuery = ""
                                        isSearchExpanded = false
                                    }
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "Fechar", tint = CleanTextSecondary, modifier = Modifier.size(16.dp))
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CleanPrimary,
                                unfocusedBorderColor = CleanOutline.copy(0.25f),
                                focusedContainerColor = CleanSurface,
                                unfocusedContainerColor = CleanSurface
                            ),
                            shape = RoundedCornerShape(22.dp),
                            singleLine = true
                        )
                    }
                }

                // Add Custom RSS Feed Bar (Collapsible/Sleek)
                if (isRssInputExpanded) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                        colors = CardDefaults.cardColors(containerColor = CleanSurface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, CleanOutline.copy(0.2f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                "ADICIONAR FEED RSS PERSONALIZADO",
                                color = CleanPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = customUrlText,
                                    onValueChange = { customUrlText = it },
                                    placeholder = { Text("Cole a URL do Feed RSS...", fontSize = 12.sp) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("custom_rss_input"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = CleanPrimary,
                                        unfocusedBorderColor = CleanOutline
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    singleLine = true
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = {
                                        if (customUrlText.isNotBlank()) {
                                            viewModel.addCustomRssFeed(customUrlText.trim())
                                            customUrlText = ""
                                            isRssInputExpanded = false
                                            Toast.makeText(context, "Buscando feed...", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Por favor insira uma URL válida", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Buscar", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // Compact Search Row was consolidated into the collapsible Header above

                // Featured highlight carousel (Tiles highlighting podcasts to subscribe)
                if (channelSearchQuery.isBlank()) {
                    Text(
                        "RECOMENDADOS PARA VOCÊ",
                        color = CleanPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 8.dp, top = 4.dp)
                    )
                    
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                    ) {
                        val featuredList = curatedFeeds.take(5)
                        items(featuredList.size) { idx ->
                            val feed = featuredList[idx]
                            val isSubscribed = savedFeeds.any { it.feedUrl == feed.feedUrl }
                            Card(
                                modifier = Modifier
                                    .width(145.dp)
                                    .clickable { viewModel.selectRssFeed(feed.feedUrl) },
                                colors = CardDefaults.cardColors(containerColor = CleanSurface),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, CleanOutline.copy(0.12f))
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1.1f)
                                    ) {
                                        AsyncImage(
                                            model = feed.imageUrl,
                                            contentDescription = feed.title,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(10.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(4.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.Black.copy(0.6f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = feed.category,
                                                color = Color.White,
                                                fontSize = 8.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = feed.title,
                                        color = CleanTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = feed.description,
                                        color = CleanTextSecondary,
                                        fontSize = 9.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(bottom = 6.dp)
                                    )
                                    Button(
                                        onClick = {
                                            if (isSubscribed) {
                                                viewModel.removeSavedRssChannel(feed.feedUrl)
                                            } else {
                                                viewModel.saveRssChannel(feed)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isSubscribed) CleanPrimary.copy(alpha = 0.15f) else CleanPrimary
                                        ),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(26.dp),
                                        contentPadding = PaddingValues(0.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isSubscribed) Icons.Filled.Check else Icons.Filled.Add,
                                                contentDescription = null,
                                                tint = if (isSubscribed) CleanPrimary else Color.White,
                                                modifier = Modifier.size(10.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (isSubscribed) "Inscrito" else "Inscrever",
                                                color = if (isSubscribed) CleanPrimary else Color.White,
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Category quick search chips (Stylized in grids like Pocket Casts)
                if (channelSearchQuery.isBlank()) {
                    Text(
                        "CATEGORIAS EM DESTAQUE",
                        color = CleanPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                    val categories = listOf(
                        "💻 Tecnologia" to "Technology",
                        "🎙️ Entrevistas" to "Interviews",
                        "📰 Notícias" to "News",
                        "🎭 Comédia" to "Comedy",
                        "📈 Negócios" to "Business",
                        "🏛️ Política" to "Politics",
                        "🧠 Ciência" to "Science",
                        "🎬 Cinema" to "Movies",
                        "📚 História" to "History"
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 20.dp)
                    ) {
                        items(categories.size) { index ->
                            val (label, searchQueryValue) = categories[index]
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(CleanSurface)
                                    .border(1.dp, CleanOutline.copy(0.3f), RoundedCornerShape(12.dp))
                                    .clickable { channelSearchQuery = searchQueryValue }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = CleanTextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                // Subscribed row quick access
                if (channelSearchQuery.isBlank() && savedFeeds.isNotEmpty()) {
                    Text(
                        "MINHAS INSCRIÇÕES",
                        color = CleanPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 20.dp)
                    ) {
                        items(savedFeeds.size) { index ->
                            val feed = savedFeeds[index]
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(76.dp)
                                    .clickable { viewModel.selectRssFeed(feed.feedUrl) }
                            ) {
                                AsyncImage(
                                    model = feed.imageUrl,
                                    contentDescription = feed.title,
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, CleanPrimary.copy(alpha = 0.6f), CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = feed.title,
                                    color = CleanTextPrimary,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // If user is searching, show results dynamically
                if (channelSearchQuery.isNotBlank()) {
                    // Local filtered results
                    val localMatches = (curatedFeeds + savedFeeds).distinctBy { it.feedUrl }.filter {
                        it.title.contains(channelSearchQuery, ignoreCase = true) ||
                        it.description.contains(channelSearchQuery, ignoreCase = true)
                    }

                    if (localMatches.isNotEmpty()) {
                        Text(
                            "PODCASTS SUGERIDOS E SALVOS (${localMatches.size})",
                            color = CleanPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                        localMatches.forEach { feed ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .clickable { viewModel.selectRssFeed(feed.feedUrl) },
                                colors = CardDefaults.cardColors(containerColor = CleanSurface),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, CleanOutline.copy(0.1f))
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    AsyncImage(
                                        model = feed.imageUrl,
                                        contentDescription = feed.title,
                                        modifier = Modifier.size(52.dp).clip(RoundedCornerShape(8.dp)),
                                        contentScale = ContentScale.Crop
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(feed.title, color = CleanTextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text(feed.category, color = CleanPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }

                    // Network directory search results (iTunes Directory API!)
                    Text(
                        "DIRETÓRIO GLOBAL DE PODCASTS (POCKET CASTS)",
                        color = CleanPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)
                    )

                    if (isSearchingNetwork) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(color = CleanPrimary, modifier = Modifier.size(24.dp))
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Consultando catálogo global...", color = CleanTextSecondary, fontSize = 12.sp)
                        }
                    } else if (searchResults.isEmpty()) {
                        Text(
                            "Nenhum resultado adicional encontrado no catálogo global.",
                            color = CleanTextSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        // Display search results in a neat grid or list (Grid with 3 columns for pure Pocket Casts look)
                        val chunkedSearch = searchResults.chunked(3)
                        chunkedSearch.forEach { rowFeeds ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowFeeds.forEach { feed ->
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { viewModel.selectRssFeed(feed.feedUrl) },
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Card(
                                            colors = CardDefaults.cardColors(containerColor = CleanSurface),
                                            shape = RoundedCornerShape(12.dp),
                                            border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
                                        ) {
                                            AsyncImage(
                                                model = feed.imageUrl,
                                                contentDescription = feed.title,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1f)
                                                    .clip(RoundedCornerShape(12.dp)),
                                                contentScale = ContentScale.Crop
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            feed.title,
                                            color = CleanTextPrimary,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                                val missing = 3 - rowFeeds.size
                                if (missing > 0) {
                                    repeat(missing) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Standard Discovery Tabs (Discover vs Library)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(CleanSurface)
                                .padding(4.dp)
                        ) {
                            val tabs = listOf("discover" to "Descobrir", "library" to "Biblioteca")
                            tabs.forEach { (tabId, label) ->
                                val isSelected = activeSubTab == tabId
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) CleanPrimary else Color.Transparent)
                                        .clickable { activeSubTab = tabId }
                                        .padding(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = if (isSelected) Color.White else CleanTextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = { isGridView = !isGridView },
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(CleanSurface)
                                .size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isGridView) Icons.Filled.List else Icons.Filled.GridView,
                                contentDescription = "Alternar Visualização",
                                tint = CleanPrimary,
                                modifier = Modifier.size(20.dp)
                              )
                          }
                      }

                      val baseFeedsList = if (activeSubTab == "discover") curatedFeeds else savedFeeds
                      if (baseFeedsList.isEmpty()) {
                          Column(
                              modifier = Modifier
                                  .fillMaxWidth()
                                  .padding(vertical = 40.dp),
                              horizontalAlignment = Alignment.CenterHorizontally,
                              verticalArrangement = Arrangement.Center
                          ) {
                              Icon(
                                  imageVector = if (activeSubTab == "discover") Icons.Filled.Explore else Icons.Filled.LibraryMusic,
                                  contentDescription = "Vazio",
                                  tint = CleanOutline,
                                  modifier = Modifier.size(56.dp)
                              )
                              Spacer(modifier = Modifier.height(12.dp))
                              Text(
                                  text = if (activeSubTab == "discover") "Nenhum feed disponível." else "Sua biblioteca de inscrições está vazia.",
                                  color = CleanTextSecondary,
                                  fontSize = 13.sp,
                                  fontWeight = FontWeight.Medium,
                                  textAlign = TextAlign.Center
                              )
                              if (activeSubTab == "library") {
                                  Spacer(modifier = Modifier.height(16.dp))
                                  Button(
                                      onClick = { activeSubTab = "discover" },
                                      colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                                      shape = RoundedCornerShape(10.dp)
                                  ) {
                                      Text("Explorar Canais", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                  }
                              }
                          }
                      } else {
                          if (isGridView) {
                              // Render as a high-density 3-column album arts grid (Authentic Pocket Casts Look!)
                              val chunkedRows = baseFeedsList.chunked(3)
                              chunkedRows.forEach { rowFeeds ->
                                  Row(
                                      modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                                      horizontalArrangement = Arrangement.spacedBy(10.dp)
                                  ) {
                                      rowFeeds.forEach { feed ->
                                          Column(
                                              modifier = Modifier
                                                  .weight(1f)
                                                  .clickable { viewModel.selectRssFeed(feed.feedUrl) },
                                              horizontalAlignment = Alignment.CenterHorizontally
                                          ) {
                                              Box(
                                                  modifier = Modifier
                                                      .fillMaxWidth()
                                                      .aspectRatio(1f)
                                              ) {
                                                  Card(
                                                      colors = CardDefaults.cardColors(containerColor = CleanSurface),
                                                      shape = RoundedCornerShape(12.dp),
                                                      border = BorderStroke(1.dp, CleanOutline.copy(0.15f))
                                                  ) {
                                                      AsyncImage(
                                                          model = feed.imageUrl,
                                                          contentDescription = feed.title,
                                                          modifier = Modifier.fillMaxSize(),
                                                          contentScale = ContentScale.Crop
                                                      )
                                                  }
                                                  
                                                  // Small clean label on top-right of suggestions
                                                  Box(
                                                      modifier = Modifier
                                                          .padding(4.dp)
                                                          .align(Alignment.TopEnd)
                                                          .clip(RoundedCornerShape(4.dp))
                                                          .background(CleanPrimary.copy(alpha = 0.85f))
                                                          .padding(horizontal = 4.dp, vertical = 1.dp)
                                                  ) {
                                                      val simpleCat = if (feed.category.contains("Portugal")) "PT" else if (feed.category.contains("Angola")) "AO" else "CAST"
                                                      Text(simpleCat, color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Black)
                                                  }
                                              }
                                              Spacer(modifier = Modifier.height(4.dp))
                                              Text(
                                                  feed.title,
                                                  color = CleanTextPrimary,
                                                  fontWeight = FontWeight.Bold,
                                                  fontSize = 11.sp,
                                                  maxLines = 1,
                                                  overflow = TextOverflow.Ellipsis,
                                                  textAlign = TextAlign.Center,
                                                  modifier = Modifier.fillMaxWidth()
                                              )
                                              Spacer(modifier = Modifier.height(1.dp))
                                              Text(
                                                  feed.category.replace("🇵🇹 ", "").replace("🇦🇴 ", ""),
                                                  color = CleanTextSecondary,
                                                  fontSize = 9.sp,
                                                  maxLines = 1,
                                                  overflow = TextOverflow.Ellipsis,
                                                  textAlign = TextAlign.Center,
                                                  modifier = Modifier.fillMaxWidth()
                                              )
                                          }
                                      }
                                      val missing = 3 - rowFeeds.size
                                      if (missing > 0) {
                                          repeat(missing) {
                                              Spacer(modifier = Modifier.weight(1f))
                                          }
                                      }
                                  }
                              }
                          } else {
                            baseFeedsList.forEach { feed ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp)
                                        .clickable { viewModel.selectRssFeed(feed.feedUrl) },
                                    colors = CardDefaults.cardColors(containerColor = CleanSurface),
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, CleanOutline.copy(0.2f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = feed.imageUrl,
                                            contentDescription = feed.title,
                                            modifier = Modifier
                                                .size(68.dp)
                                                .clip(RoundedCornerShape(12.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                        Spacer(modifier = Modifier.width(16.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(CleanPurpleContainer)
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(feed.category, color = CleanPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                feed.title,
                                                color = CleanTextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 14.sp
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                feed.description,
                                                color = CleanTextSecondary,
                                                fontSize = 11.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                                lineHeight = 15.sp
                                            )
                                        }
                                        if (activeSubTab == "library") {
                                            IconButton(
                                                onClick = {
                                                    viewModel.removeSavedRssChannel(feed.feedUrl)
                                                    Toast.makeText(context, "Inscrição removida!", Toast.LENGTH_SHORT).show()
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Delete,
                                                    contentDescription = "Desinscrever",
                                                    tint = CleanLiveRed.copy(alpha = 0.8f)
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
        } else {
            // DETAILED VIEW FOR SELECTED CHANNEL EPISODES
            val savedFeedsState by viewModel.savedRssFeeds.collectAsStateWithLifecycle()
            val searchResultsState by viewModel.searchResults.collectAsStateWithLifecycle()
            val selectedFeed = curatedFeeds.find { it.feedUrl == selectedRssFeedUrl } 
                ?: savedFeedsState.find { it.feedUrl == selectedRssFeedUrl }
                ?: searchResultsState.find { it.feedUrl == selectedRssFeedUrl }
                ?: if (rssEpisodes.isNotEmpty()) {
                    RssChannel(
                        title = rssEpisodes.first().creatorName,
                        description = "Canal carregado via diretório global.",
                        feedUrl = selectedRssFeedUrl ?: "",
                        imageUrl = rssEpisodes.first().creatorAvatar,
                        category = "Podcast"
                    )
                } else null

            // Channel Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.selectRssFeed("") /* clear selection */ }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar", tint = CleanTextPrimary)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    "Voltar aos Canais",
                    color = CleanTextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            if (selectedFeed != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = CleanSurface),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, CleanOutline.copy(0.3f))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(
                            model = selectedFeed.imageUrl,
                            contentDescription = selectedFeed.title,
                            modifier = Modifier
                                .size(88.dp)
                                .clip(RoundedCornerShape(16.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(CleanPurpleContainer)
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(selectedFeed.category, color = CleanPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                selectedFeed.title,
                                color = CleanTextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                selectedFeed.description,
                                color = CleanTextSecondary,
                                fontSize = 11.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 15.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            
                            val isFeedSaved = savedFeedsState.any { it.feedUrl == selectedFeed.feedUrl }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Start
                            ) {
                                Button(
                                    onClick = {
                                        if (isFeedSaved) {
                                            viewModel.removeSavedRssChannel(selectedFeed.feedUrl)
                                            Toast.makeText(context, "Inscrição removida com sucesso", Toast.LENGTH_SHORT).show()
                                        } else {
                                            viewModel.saveRssChannel(selectedFeed)
                                            Toast.makeText(context, "Inscrito na biblioteca com sucesso!", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isFeedSaved) CleanOutline.copy(alpha = 0.3f) else CleanPrimary
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isFeedSaved) Icons.Filled.Check else Icons.Filled.Add,
                                        contentDescription = "Inscrição",
                                        modifier = Modifier.size(16.dp),
                                        tint = if (isFeedSaved) CleanTextPrimary else Color.White
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (isFeedSaved) "Inscrito" else "Inscrever-se",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isFeedSaved) CleanTextPrimary else Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Episode List or Status Indicators
            if (isLoadingRss) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = CleanPrimary)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Carregando feed XML do podcast em tempo real...", color = CleanTextPrimary, fontSize = 13.sp)
                }
            } else if (rssError != null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Filled.Warning, contentDescription = "Erro", tint = CleanLiveRed, modifier = Modifier.size(48.dp))
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(rssError ?: "", color = CleanTextPrimary, fontSize = 13.sp, textAlign = TextAlign.Center)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(rssEpisodes) { episode ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = CleanSurface),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, CleanOutline.copy(0.2f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    ) {
                                        AsyncImage(
                                            model = episode.creatorAvatar,
                                            contentDescription = episode.title,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                        val isDownloaded = episode.isSavedForOffline || offlineEpisodes.any { it.id == episode.id && it.isSavedForOffline }
                                        if (isDownloaded) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(0xFF2E7D32)) // Forest Green
                                                    .padding(2.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.FileDownloadDone,
                                                    contentDescription = "Baixado",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(10.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            episode.title,
                                            color = CleanTextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            episode.description,
                                            color = CleanTextSecondary,
                                            fontSize = 11.sp,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis,
                                            lineHeight = 15.sp
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Schedule, contentDescription = "Time", tint = CleanPrimary, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(episode.fullDuration, color = CleanTextSecondary, fontSize = 11.sp)
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        val isFavorited = offlineEpisodes.any { it.id == episode.id }
                                        IconButton(
                                            onClick = {
                                                viewModel.toggleSaveOfflineWithEpisode(episode)
                                                val msg = if (isFavorited) "Removido dos favoritos!" else "Salvo na sua biblioteca de favoritos!"
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isFavorited) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                                contentDescription = "Favorito",
                                                tint = if (isFavorited) CleanPrimary else CleanTextSecondary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }

                                        OutlinedButton(
                                            onClick = { onPlayEpisode(episode) },
                                            shape = RoundedCornerShape(8.dp),
                                            border = BorderStroke(1.dp, CleanPrimary),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(containerColor = CleanSurface)
                                        ) {
                                            Icon(Icons.Filled.PlayArrow, contentDescription = "Play", tint = CleanPrimary, modifier = Modifier.size(14.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Ouvir Snippet", color = CleanPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }

                                        Button(
                                            onClick = {
                                                viewModel.playEpisode(episode, forceFull = true)
                                                onListenFull(episode.id)
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)
                                        ) {
                                            Text("Ouvir Completo", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ShareLiveRoomDialog(roomTitle: String, onDismiss: () -> Unit) {
    var showWebSimulator by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val shareUrl = "https://castflow-web.github.io/live?room=${roomTitle.replace(" ", "_")}"

    if (showWebSimulator) {
        AlertDialog(
            onDismissRequest = { showWebSimulator = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
            modifier = Modifier.fillMaxSize().padding(16.dp),
            confirmButton = {
                Button(
                    onClick = { showWebSimulator = false },
                    colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)
                ) {
                    Text("Voltar para o App", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Language, contentDescription = "Web", tint = CleanPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("CastFlow Web Player Simulator", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Box(modifier = Modifier.fillMaxSize().border(1.dp, CleanOutline, RoundedCornerShape(12.dp))) {
                    androidx.compose.ui.viewinterop.AndroidView(
                        factory = { ctx ->
                            android.webkit.WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.mediaPlaybackRequiresUserGesture = false
                                webChromeClient = android.webkit.WebChromeClient()
                                webViewClient = android.webkit.WebViewClient()
                                loadUrl("file:///android_asset/web_player.html")
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        )
    } else {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = {
                Text(
                    "Partilhar Sala nas Redes Sociais",
                    color = CleanPrimary,
                    fontWeight = FontWeight.Black,
                    fontSize = 18.sp
                )
            },
            text = {
                Column {
                    Text(
                        "Gere um link para que qualquer pessoa assista e participe do debate ao vivo diretamente do browser do celular ou computador, sem necessitar do aplicativo!",
                        color = CleanTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = CleanBackground),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CleanOutline)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                "LINK DA SALA:",
                                color = CleanPrimary,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                shareUrl,
                                color = CleanTextPrimary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                        val clip = android.content.ClipData.newPlainText("CastFlow Live Room Link", shareUrl)
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, "Link copiado para a área de transferência!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)
                ) {
                    Text("Copiar Link", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showWebSimulator = true },
                        border = BorderStroke(1.dp, CleanPrimary)
                    ) {
                        Text("Ver Versão Web", color = CleanPrimary)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Cancelar", color = CleanTextSecondary)
                    }
                }
            }
        )
    }
}
