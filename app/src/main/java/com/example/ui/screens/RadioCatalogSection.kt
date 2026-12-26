package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.RadioStationEntity
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@Composable
internal fun RadioCatalogSection(
    allRadios: List<RadioStationEntity>,
    searchQuery: String,
    selectedRegion: String?,
    selectedCategory: String?,
    favoritesOnly: Boolean = false,
    isGridView: Boolean,
    showSearchBar: Boolean = false,
    activeAudioUrl: String? = null,
    isPlaying: Boolean = false,
    onSearchQueryChange: (String) -> Unit,
    onCloseSearch: (() -> Unit)? = null,
    onSelectRegion: (String?) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onClearAllFilters: (() -> Unit)? = null,
    onNavigateToRadioDetails: (String) -> Unit,
    onPlayRadio: (RadioStationEntity) -> Unit,
    onToggleSubscribe: (RadioStationEntity) -> Unit = {}
) {
    val filteredByFavorites = remember(allRadios, favoritesOnly) {
        if (favoritesOnly) allRadios.filter { it.isSubscribed } else allRadios
    }

    val filteredByQuery = remember(filteredByFavorites, searchQuery) {
        if (searchQuery.isBlank()) filteredByFavorites
        else filteredByFavorites.filter {
            it.name.contains(searchQuery, true) ||
                it.category.contains(searchQuery, true) ||
                it.region.contains(searchQuery, true)
        }
    }

    val filteredByRegion = remember(filteredByQuery, selectedRegion) {
        if (selectedRegion != null) filteredByQuery.filter { it.region == selectedRegion }
        else filteredByQuery
    }

    val finalFiltered = remember(filteredByRegion, selectedCategory) {
        if (selectedCategory != null) filteredByRegion.filter { it.category == selectedCategory }
        else filteredByRegion
    }

    val groupedRadios = remember(finalFiltered) { finalFiltered.groupBy { it.region } }
    val hasActiveFilters = favoritesOnly ||
        searchQuery.isNotBlank() ||
        selectedRegion != null ||
        selectedCategory != null

    Column(modifier = Modifier.fillMaxSize()) {
        if (showSearchBar || searchQuery.isNotBlank()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("radio_search_input"),
                placeholder = {
                    Text(
                        text = if (favoritesOnly) "Pesquisar nas favoritas..." else "Pesquisar estação, país ou categoria...",
                        fontSize = 13.sp,
                        color = CleanTextSecondary
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = CleanTextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                },
                trailingIcon = {
                    IconButton(
                        onClick = {
                            if (searchQuery.isNotEmpty()) {
                                onSearchQueryChange("")
                            } else {
                                onCloseSearch?.invoke()
                            }
                        },
                        modifier = Modifier.size(48.dp).testTag("radio_search_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = if (searchQuery.isNotEmpty()) "Limpar pesquisa" else "Fechar pesquisa",
                            tint = CleanTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = CleanSurface,
                    unfocusedContainerColor = CleanSurface,
                    focusedBorderColor = CleanPrimary,
                    unfocusedBorderColor = CleanOutline.copy(alpha = 0.25f),
                    focusedTextColor = CleanTextPrimary,
                    unfocusedTextColor = CleanTextPrimary
                )
            )
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("radio_catalog_list"),
            contentPadding = PaddingValues(bottom = 110.dp)
        ) {

        if (!hasActiveFilters) {
            item(key = "featured_carousel") {
                FeaturedRadiosCarousel(
                    radios = allRadios,
                    activeAudioUrl = activeAudioUrl,
                    isPlaying = isPlaying,
                    onDetails = { onNavigateToRadioDetails(it.id) },
                    onPlayToggle = onPlayRadio
                )
            }
        }

        if (finalFiltered.isEmpty()) {
            item(key = "empty_state") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Radio,
                        contentDescription = null,
                        tint = CleanTextSecondary.copy(alpha = 0.35f),
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = if (favoritesOnly) "Sem rádios favoritas" else "Nenhuma estação encontrada",
                        fontWeight = FontWeight.Bold,
                        color = CleanTextPrimary
                    )
                    Text(
                        text = if (favoritesOnly) {
                            "Guarde estações ou ajuste os filtros para vê-las aqui."
                        } else {
                            "Tente ajustar a pesquisa ou os filtros de País e Categoria."
                        },
                        fontSize = 12.sp,
                        color = CleanTextSecondary,
                        textAlign = TextAlign.Center
                    )
                    if (hasActiveFilters) {
                        TextButton(
                            onClick = {
                                if (onClearAllFilters != null) {
                                    onClearAllFilters()
                                } else {
                                    onSearchQueryChange("")
                                    onSelectRegion(null)
                                    onSelectCategory(null)
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = if (favoritesOnly) "Ver todas" else "Limpar filtros",
                                color = CleanPrimary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        groupedRadios.forEach { (region, radios) ->
            item(key = "header_$region") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = region.uppercase(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.2.sp,
                            color = CleanTextSecondary
                        )
                        Text(
                            text = "${radios.size}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = CleanPrimary
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        thickness = 0.5.dp,
                        color = CleanOutline.copy(alpha = 0.16f)
                    )
                    Spacer(Modifier.height(6.dp))
                }
            }

            if (isGridView) {
                radios.chunked(2).forEachIndexed { rowIdx, rowItems ->
                    item(key = "grid_${region}_$rowIdx") {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { radio ->
                                Box(Modifier.weight(1f)) {
                                    ModernRadioGridCard(
                                        radio = radio,
                                        isActive = activeAudioUrl == radio.streamUrl,
                                        isPlaying = isPlaying,
                                        onDetails = { onNavigateToRadioDetails(radio.id) },
                                        onPlayToggle = { onPlayRadio(radio) },
                                        onToggleSubscribe = { onToggleSubscribe(radio) }
                                    )
                                }
                            }
                            if (rowItems.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            } else {
                items(radios, key = { "list_${it.id}" }) { radio ->
                    ModernRadioListRow(
                        radio = radio,
                        isActive = activeAudioUrl == radio.streamUrl,
                        isPlaying = isPlaying,
                        onDetails = { onNavigateToRadioDetails(radio.id) },
                        onPlayToggle = { onPlayRadio(radio) },
                        onToggleSubscribe = { onToggleSubscribe(radio) }
                    )
                }
            }
        }
    }
    }
}
