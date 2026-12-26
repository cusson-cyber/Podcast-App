package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
internal fun RadiosTopBar(
    totalRadios: Int,
    hasLivePlayback: Boolean,
    hasActiveFilters: Boolean,
    hasFavorites: Boolean,
    favoritesOnly: Boolean,
    isGridView: Boolean,
    isSearchActive: Boolean = false,
    onBack: () -> Unit,
    onAddClick: () -> Unit,
    onFiltersClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onSearchClick: () -> Unit = {},
    onToggleView: () -> Unit
) {
    val subtleBorder = CleanOutline.copy(alpha = 0.25f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("radios_top_bar")
    ) {
        val isCompactWidth = maxWidth < 380.dp

        if (isCompactWidth) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadiosHeaderIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Voltar",
                        isCircular = true,
                        isActive = false,
                        showDot = false,
                        borderColor = subtleBorder,
                        onClick = onBack,
                        testTag = "radios_back_button"
                    )
                    Spacer(Modifier.width(6.dp))
                    RadiosTitleBlock(
                        totalRadios = totalRadios,
                        hasLivePlayback = hasLivePlayback,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadiosActionCluster(
                        hasActiveFilters = hasActiveFilters,
                        hasFavorites = hasFavorites,
                        favoritesOnly = favoritesOnly,
                        isGridView = isGridView,
                        isSearchActive = isSearchActive,
                        borderColor = subtleBorder,
                        onAddClick = onAddClick,
                        onFiltersClick = onFiltersClick,
                        onFavoritesClick = onFavoritesClick,
                        onSearchClick = onSearchClick,
                        onToggleView = onToggleView
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadiosHeaderIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Voltar",
                        isCircular = true,
                        isActive = false,
                        showDot = false,
                        borderColor = subtleBorder,
                        onClick = onBack,
                        testTag = "radios_back_button"
                    )
                    Spacer(Modifier.width(4.dp))
                    RadiosTitleBlock(
                        totalRadios = totalRadios,
                        hasLivePlayback = hasLivePlayback,
                        modifier = Modifier.weight(1f)
                    )
                }
                RadiosActionCluster(
                    hasActiveFilters = hasActiveFilters,
                    hasFavorites = hasFavorites,
                    favoritesOnly = favoritesOnly,
                    isGridView = isGridView,
                    isSearchActive = isSearchActive,
                    borderColor = subtleBorder,
                    onAddClick = onAddClick,
                    onFiltersClick = onFiltersClick,
                    onFavoritesClick = onFavoritesClick,
                    onSearchClick = onSearchClick,
                    onToggleView = onToggleView
                )
            }
        }
    }
}

@Composable
private fun RadiosTitleBlock(
    totalRadios: Int,
    hasLivePlayback: Boolean,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(end = 4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Rádios",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.4).sp,
                color = CleanTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (hasLivePlayback) CleanPrimary else CleanPrimary.copy(alpha = 0.45f))
            )
        }
        Text(
            text = "$totalRadios estações globais",
            fontSize = 11.sp,
            color = CleanTextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RadiosActionCluster(
    hasActiveFilters: Boolean,
    hasFavorites: Boolean,
    favoritesOnly: Boolean,
    isGridView: Boolean,
    isSearchActive: Boolean,
    borderColor: Color,
    onAddClick: () -> Unit,
    onFiltersClick: () -> Unit,
    onFavoritesClick: () -> Unit,
    onSearchClick: () -> Unit,
    onToggleView: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(verticalAlignment = Alignment.CenterVertically) {
        RadiosHeaderIconButton(
            icon = Icons.Rounded.Add,
            contentDescription = "Adicionar rádio personalizada",
            isCircular = true,
            isActive = false,
            showDot = false,
            borderColor = borderColor,
            onClick = onAddClick,
            testTag = "radios_add_custom_button"
        )
        RadiosHeaderIconButton(
            icon = Icons.Rounded.Tune,
            contentDescription = "Filtros de país e categoria",
            isCircular = false,
            isActive = hasActiveFilters,
            showDot = hasActiveFilters,
            borderColor = borderColor,
            onClick = onFiltersClick,
            testTag = "radios_filters_button"
        )
        RadiosHeaderIconButton(
            icon = if (favoritesOnly || hasFavorites) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = if (favoritesOnly) "Mostrar todas as rádios" else "Filtrar rádios favoritas",
            isCircular = false,
            isActive = favoritesOnly,
            showDot = hasFavorites || favoritesOnly,
            borderColor = borderColor,
            onClick = onFavoritesClick,
            testTag = "radios_favorites_button"
        )
        Box {
            RadiosHeaderIconButton(
                icon = Icons.Rounded.MoreVert,
                contentDescription = "Mais opções",
                isCircular = false,
                isActive = menuExpanded || isSearchActive,
                showDot = isSearchActive,
                borderColor = borderColor,
                onClick = { menuExpanded = true },
                testTag = "radios_more_menu_button"
            )
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = CleanSurface,
                border = BorderStroke(0.5.dp, borderColor),
                shape = RoundedCornerShape(14.dp)
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (isSearchActive) "Ocultar pesquisa" else "Pesquisar",
                            color = CleanTextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = if (isSearchActive) CleanPrimary else CleanTextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onSearchClick()
                    },
                    modifier = Modifier.testTag("radios_menu_search_item")
                )
                HorizontalDivider(thickness = 0.5.dp, color = CleanOutline.copy(alpha = 0.2f))
                DropdownMenuItem(
                    text = {
                        Text(
                            text = if (isGridView) "Ver em lista" else "Ver em grelha",
                            color = CleanTextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                            contentDescription = null,
                            tint = CleanTextPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onToggleView()
                    },
                    modifier = Modifier.testTag("radios_menu_toggle_view_item")
                )
            }
        }
    }
}

@Composable
private fun RadiosHeaderIconButton(
    icon: ImageVector,
    contentDescription: String,
    isCircular: Boolean,
    isActive: Boolean,
    showDot: Boolean,
    borderColor: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val shape = if (isCircular) CircleShape else RoundedCornerShape(12.dp)
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp).testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(shape)
                .background(if (isActive) CleanPrimary.copy(alpha = 0.14f) else CleanSurface)
                .border(
                    width = if (isActive) 1.dp else 0.5.dp,
                    color = if (isActive) CleanPrimary else borderColor,
                    shape = shape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isActive) CleanPrimary else CleanTextPrimary,
                modifier = Modifier.size(19.dp)
            )
            if (showDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(CleanPrimary)
                )
            }
        }
    }
}

@Composable
internal fun RadiosActiveFilterStrip(
    favoritesOnly: Boolean,
    selectedRegion: String?,
    selectedCategory: String?,
    onClearFavorites: () -> Unit,
    onClearRegion: () -> Unit,
    onClearCategory: () -> Unit,
    onResetAll: () -> Unit
) {
    if (!favoritesOnly && selectedRegion == null && selectedCategory == null) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .testTag("radios_active_filter_strip"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (favoritesOnly) {
                ActiveFilterTag(label = "Favoritas", onRemove = onClearFavorites)
            }
            if (selectedRegion != null) {
                ActiveFilterTag(label = selectedRegion, onRemove = onClearRegion)
            }
            if (selectedCategory != null) {
                ActiveFilterTag(label = selectedCategory, onRemove = onClearCategory)
            }
        }
        TextButton(
            onClick = onResetAll,
            modifier = Modifier.heightIn(min = 48.dp).testTag("radios_reset_all_filters_button")
        ) {
            Text(
                text = "Ver todas",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = CleanPrimary
            )
        }
    }
}

@Composable
private fun ActiveFilterTag(
    label: String,
    onRemove: () -> Unit
) {
    Surface(
        onClick = onRemove,
        shape = RoundedCornerShape(8.dp),
        color = CleanPrimary.copy(alpha = 0.12f),
        border = BorderStroke(0.5.dp, CleanPrimary.copy(alpha = 0.5f)),
        modifier = Modifier.minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = CleanPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remover filtro $label",
                tint = CleanPrimary,
                modifier = Modifier.size(12.dp)
            )
        }
    }
}
