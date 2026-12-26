package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Radio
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.RadioStationEntity
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel

@Composable
fun RadiosScreen(
    viewModel: CastViewModel,
    onBack: () -> Unit,
    onNavigateToRadioDetails: (String) -> Unit
) {
    val context = LocalContext.current
    val allRadios by viewModel.allRadios.collectAsStateWithLifecycle()
    val subscribedRadios by viewModel.subscribedRadios.collectAsStateWithLifecycle()
    val searchQuery by viewModel.radioSearchQuery.collectAsStateWithLifecycle()
    val selectedRegion by viewModel.selectedRadioRegion.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.selectedRadioCategory.collectAsStateWithLifecycle()
    val activeEpisode by viewModel.activeEpisode.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val isLoadingAudio by viewModel.isLoadingAudio.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(if (subscribedRadios.isNotEmpty()) 0 else 1) }
    var isGridView by rememberSaveable { mutableStateOf(true) }
    var favoritesOnly by rememberSaveable { mutableStateOf(false) }
    var showSearchBar by rememberSaveable { mutableStateOf(searchQuery.isNotBlank()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }

    val regions = remember(allRadios) { allRadios.map { it.region }.distinct().sorted() }
    val categories = remember(allRadios) { allRadios.map { it.category }.distinct().sorted() }
    val hasActiveFilterSheet = selectedRegion != null || selectedCategory != null

    val filteredSubscribed = remember(subscribedRadios, selectedRegion, selectedCategory) {
        subscribedRadios.filter { radio ->
            (selectedRegion == null || radio.region == selectedRegion) &&
                (selectedCategory == null || radio.category == selectedCategory)
        }
    }

    val filteredExploreCount = remember(allRadios, favoritesOnly, searchQuery, selectedRegion, selectedCategory) {
        allRadios.count { radio ->
            (!favoritesOnly || radio.isSubscribed) &&
                (selectedRegion == null || radio.region == selectedRegion) &&
                (selectedCategory == null || radio.category == selectedCategory) &&
                (searchQuery.isBlank() ||
                    radio.name.contains(searchQuery, true) ||
                    radio.category.contains(searchQuery, true) ||
                    radio.region.contains(searchQuery, true))
        }
    }

    val activeRadioEntity = remember(activeEpisode, allRadios) {
        val url = activeEpisode?.audioUrl
        if (url.isNullOrBlank()) null else allRadios.firstOrNull { it.streamUrl == url }
    }
    val isAnyRadioActive = activeRadioEntity != null ||
        activeEpisode?.topic.equals("Rádio", ignoreCase = true)

    val handlePlayToggle: (RadioStationEntity) -> Unit = { radio ->
        if (activeEpisode?.audioUrl == radio.streamUrl) {
            viewModel.togglePlayPause()
        } else {
            viewModel.playRadio(radio.name, radio.streamUrl)
        }
    }

    val handleToggleSubscribe: (RadioStationEntity) -> Unit = { radio ->
        val next = !radio.isSubscribed
        viewModel.toggleRadioSubscription(radio.id, next)
        Toast.makeText(
            context,
            if (next) "${radio.name} guardada nas suas rádios" else "${radio.name} removida das suas rádios",
            Toast.LENGTH_SHORT
        ).show()
    }

    val resetAllFilters: () -> Unit = {
        favoritesOnly = false
        showSearchBar = false
        viewModel.updateRadioSearchQuery("")
        viewModel.setRadioRegionFilter(null)
        viewModel.setRadioCategoryFilter(null)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CleanBackground)
            .statusBarsPadding()
            .testTag("radios_screen")
    ) {
        RadiosTopBar(
            totalRadios = allRadios.size,
            hasLivePlayback = isAnyRadioActive && isPlaying,
            hasActiveFilters = hasActiveFilterSheet,
            hasFavorites = subscribedRadios.isNotEmpty(),
            favoritesOnly = favoritesOnly,
            isGridView = isGridView,
            isSearchActive = showSearchBar || searchQuery.isNotBlank(),
            onBack = onBack,
            onAddClick = { showAddDialog = true },
            onFiltersClick = { showFilterSheet = true },
            onFavoritesClick = {
                favoritesOnly = !favoritesOnly
                if (favoritesOnly) {
                    selectedTab = 1
                }
            },
            onSearchClick = {
                val next = !(showSearchBar || searchQuery.isNotBlank())
                showSearchBar = next
                if (next) {
                    selectedTab = 1
                } else {
                    viewModel.updateRadioSearchQuery("")
                }
            },
            onToggleView = { isGridView = !isGridView }
        )

        if (isAnyRadioActive) {
            RadioNowPlayingHero(
                radio = activeRadioEntity,
                fallbackTitle = activeEpisode?.title.orEmpty().ifBlank { "Rádio em direto" },
                isPlaying = isPlaying,
                isLoading = isLoadingAudio,
                onTogglePlayPause = { viewModel.togglePlayPause() },
                onToggleSubscribe = activeRadioEntity?.let { r -> { handleToggleSubscribe(r) } },
                onOpenDetails = activeRadioEntity?.let { r -> { onNavigateToRadioDetails(r.id) } }
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            shape = RoundedCornerShape(14.dp),
            color = CleanSurface,
            border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.25f))
        ) {
            Row(modifier = Modifier.fillMaxWidth().padding(4.dp)) {
                val tabs = listOf(
                    "As Minhas (${subscribedRadios.size})",
                    "Explorar (${allRadios.size})"
                )
                tabs.forEachIndexed { index, label ->
                    val selected = selectedTab == index
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) CleanPrimary else Color.Transparent)
                            .clickable {
                                selectedTab = index
                                if (index == 0) favoritesOnly = false
                            }
                            .testTag("radios_tab_$index"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) Color.White else CleanTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        RadiosActiveFilterStrip(
            favoritesOnly = favoritesOnly,
            selectedRegion = selectedRegion,
            selectedCategory = selectedCategory,
            onClearFavorites = { favoritesOnly = false },
            onClearRegion = { viewModel.setRadioRegionFilter(null) },
            onClearCategory = { viewModel.setRadioCategoryFilter(null) },
            onResetAll = resetAllFilters
        )

        if (selectedTab == 0) {
            if (filteredSubscribed.isEmpty()) {
                RadiosEmptyState(
                    title = if (hasActiveFilterSheet) "Sem favoritas neste filtro" else "Sem rádios guardadas",
                    subtitle = if (hasActiveFilterSheet) {
                        "Limpe os filtros de País e Categoria para ver todas as suas rádios."
                    } else {
                        "Explore estações de Angola, Portugal, Brasil e PALOP ou adicione o seu stream."
                    },
                    primaryLabel = if (hasActiveFilterSheet) "Ver todas" else "Explorar catálogo",
                    onPrimaryClick = {
                        if (hasActiveFilterSheet) {
                            viewModel.setRadioRegionFilter(null)
                            viewModel.setRadioCategoryFilter(null)
                        } else {
                            selectedTab = 1
                        }
                    },
                    secondaryLabel = "Adicionar URL",
                    onSecondaryClick = { showAddDialog = true }
                )
            } else if (isGridView) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 110.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredSubscribed, key = { "sub_grid_${it.id}" }) { radio ->
                        ModernRadioGridCard(
                            radio = radio,
                            isActive = activeEpisode?.audioUrl == radio.streamUrl,
                            isPlaying = isPlaying,
                            onDetails = { onNavigateToRadioDetails(radio.id) },
                            onPlayToggle = { handlePlayToggle(radio) },
                            onToggleSubscribe = { handleToggleSubscribe(radio) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 110.dp)
                ) {
                    items(filteredSubscribed, key = { "sub_list_${it.id}" }) { radio ->
                        ModernRadioListRow(
                            radio = radio,
                            isActive = activeEpisode?.audioUrl == radio.streamUrl,
                            isPlaying = isPlaying,
                            onDetails = { onNavigateToRadioDetails(radio.id) },
                            onPlayToggle = { handlePlayToggle(radio) },
                            onToggleSubscribe = { handleToggleSubscribe(radio) }
                        )
                    }
                }
            }
        } else {
            RadioCatalogSection(
                allRadios = allRadios,
                searchQuery = searchQuery,
                selectedRegion = selectedRegion,
                selectedCategory = selectedCategory,
                favoritesOnly = favoritesOnly,
                isGridView = isGridView,
                showSearchBar = showSearchBar,
                activeAudioUrl = activeEpisode?.audioUrl,
                isPlaying = isPlaying,
                onSearchQueryChange = { viewModel.updateRadioSearchQuery(it) },
                onCloseSearch = {
                    viewModel.updateRadioSearchQuery("")
                    showSearchBar = false
                },
                onSelectRegion = { viewModel.setRadioRegionFilter(it) },
                onSelectCategory = { viewModel.setRadioCategoryFilter(it) },
                onClearAllFilters = resetAllFilters,
                onNavigateToRadioDetails = onNavigateToRadioDetails,
                onPlayRadio = handlePlayToggle,
                onToggleSubscribe = handleToggleSubscribe
            )
        }
    }

    if (showFilterSheet) {
        RadiosFilterSheet(
            regions = regions,
            categories = categories,
            selectedRegion = selectedRegion,
            selectedCategory = selectedCategory,
            resultCount = if (selectedTab == 0) filteredSubscribed.size else filteredExploreCount,
            onSelectRegion = { viewModel.setRadioRegionFilter(it) },
            onSelectCategory = { viewModel.setRadioCategoryFilter(it) },
            onClearAll = {
                viewModel.setRadioRegionFilter(null)
                viewModel.setRadioCategoryFilter(null)
            },
            onDismiss = { showFilterSheet = false }
        )
    }

    if (showAddDialog) {
        AddCustomRadioDialog(
            onConfirm = { name, streamUrl ->
                viewModel.addCustomRadio(name, streamUrl)
                showAddDialog = false
                selectedTab = 0
                Toast.makeText(context, "$name adicionada às suas rádios", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showAddDialog = false }
        )
    }
}

@Composable
private fun RadiosEmptyState(
    title: String,
    subtitle: String,
    primaryLabel: String,
    onPrimaryClick: () -> Unit,
    secondaryLabel: String,
    onSecondaryClick: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(CleanSurface)
                    .border(0.5.dp, CleanOutline.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Radio,
                    contentDescription = null,
                    tint = CleanPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                color = CleanTextPrimary
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = CleanTextSecondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPrimaryClick,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(primaryLabel, fontWeight = FontWeight.Bold, color = Color.White)
                }
                OutlinedButton(
                    onClick = onSecondaryClick,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.35f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(secondaryLabel, color = CleanTextPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
