package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
internal fun ChannelFloatingTopBar(
    showMoreMenu: Boolean,
    onBack: () -> Unit,
    onOpenMore: () -> Unit,
    onDismissMore: () -> Unit,
    onRefresh: () -> Unit,
    onShare: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = onBack,
            shape = CircleShape,
            color = CleanSurface.copy(alpha = 0.90f),
            border = BorderStroke(0.5.dp, CleanOutline),
            modifier = Modifier.testTag("channel_back_button")
        ) {
            Box(
                modifier = Modifier.size(40.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Voltar",
                    tint = CleanTextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Box {
            Surface(
                onClick = onOpenMore,
                shape = CircleShape,
                color = CleanSurface.copy(alpha = 0.90f),
                border = BorderStroke(0.5.dp, CleanOutline),
                modifier = Modifier.testTag("channel_more_button")
            ) {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreHoriz,
                        contentDescription = "Mais opções",
                        tint = CleanTextPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            DropdownMenu(
                expanded = showMoreMenu,
                onDismissRequest = onDismissMore,
                containerColor = CleanSurface
            ) {
                DropdownMenuItem(
                    text = { Text("Atualizar episódios", color = CleanTextPrimary) },
                    onClick = onRefresh,
                    leadingIcon = {
                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = CleanPrimary)
                    }
                )
                DropdownMenuItem(
                    text = { Text("Partilhar canal", color = CleanTextPrimary) },
                    onClick = onShare,
                    leadingIcon = {
                        Icon(Icons.Filled.Share, contentDescription = null, tint = CleanPrimary)
                    }
                )
            }
        }
    }
}

@Composable
internal fun ChannelDetailsErrorState(
    errorMessage: String,
    isSubscribed: Boolean,
    isRemovingPodcast: Boolean,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onRemovePodcast: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Filled.ErrorOutline,
            contentDescription = null,
            tint = CleanLiveRed,
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = errorMessage,
            color = CleanTextPrimary,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = onBack,
                border = BorderStroke(1.dp, CleanOutline),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("channel_error_back_button")
            ) {
                Text("Voltar", color = CleanTextPrimary)
            }
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CleanPrimary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("channel_retry_button")
            ) {
                Text("Tentar novamente")
            }
        }
        if (isSubscribed) {
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = onRemovePodcast,
                enabled = !isRemovingPodcast,
                border = BorderStroke(1.dp, CleanLiveRed.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = CleanLiveRed),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("channel_remove_podcast_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Remover podcast",
                    tint = CleanLiveRed,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isRemovingPodcast) "A remover..." else "Remover podcast",
                    color = CleanLiveRed,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
internal fun EmptyChannelEpisodesState(
    title: String,
    subtitle: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Filled.Podcasts,
            contentDescription = null,
            tint = CleanTextSecondary.copy(alpha = 0.55f),
            modifier = Modifier.size(44.dp)
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = CleanTextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = subtitle,
            fontSize = 13.sp,
            color = CleanTextSecondary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))
        OutlinedButton(
            onClick = onAction,
            border = BorderStroke(1.dp, CleanPrimary),
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text(actionLabel, color = CleanPrimary, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
internal fun ChannelAboutSection(
    description: String,
    websiteUrl: String,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = CleanSurface,
            border = BorderStroke(0.75.dp, CleanOutline)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = description.ifBlank { "Sem descrição disponível." },
                    fontSize = 13.sp,
                    color = CleanTextSecondary,
                    lineHeight = 20.sp,
                    maxLines = if (isExpanded) Int.MAX_VALUE else 5,
                    overflow = TextOverflow.Ellipsis
                )
                if (description.length > 200) {
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = onToggleExpand,
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = if (isExpanded) "Mostrar menos" else "Mostrar mais",
                            color = CleanPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Surface(
            onClick = {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(websiteUrl))
                    context.startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(context, "Não foi possível abrir o link", Toast.LENGTH_SHORT).show()
                }
            },
            color = CleanSurface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(0.75.dp, CleanOutline),
            modifier = Modifier.testTag("channel_official_website_button")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Language,
                    contentDescription = null,
                    tint = CleanPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Website oficial",
                    color = CleanTextPrimary,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = CleanTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun EpisodeFilterAndSortBar(
    selectedFilter: EpisodeStatusFilter,
    archivedCount: Int,
    sortOrder: EpisodeSortOrder,
    onSelectFilter: (EpisodeStatusFilter) -> Unit,
    onToggleSort: () -> Unit
) {
    val visibleFilters = remember(archivedCount) {
        if (archivedCount > 0) EpisodeStatusFilter.entries
        else EpisodeStatusFilter.entries.filter { it != EpisodeStatusFilter.ARCHIVED }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        visibleFilters.forEach { filter ->
            val isSelected = filter == selectedFilter
            val pillLabel = if (filter == EpisodeStatusFilter.ARCHIVED) {
                "${filter.label} ($archivedCount)"
            } else {
                filter.label
            }
            Surface(
                onClick = { onSelectFilter(filter) },
                shape = RoundedCornerShape(999.dp),
                color = if (isSelected) CleanSecondary else CleanSurface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isSelected) CleanPrimary.copy(alpha = 0.45f) else CleanOutline
                ),
                modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
            ) {
                Text(
                    text = pillLabel,
                    fontSize = 11.sp,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (isSelected) CleanPrimary else CleanTextSecondary,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }

        Surface(
            onClick = onToggleSort,
            shape = RoundedCornerShape(999.dp),
            color = CleanSurface,
            border = BorderStroke(1.dp, CleanOutline),
            modifier = Modifier.testTag("channel_sort_button")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Sort,
                    contentDescription = "Ordenar episódios",
                    tint = CleanPrimary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = sortOrder.label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = CleanTextPrimary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}
