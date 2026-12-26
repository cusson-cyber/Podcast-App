package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.CategoryVerticalItem
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.viewmodel.CastViewModel

@Composable
internal fun PodcastsTabTopicsRow(
    viewModel: CastViewModel,
    categories: List<String>,
    selectedCategory: String,
    selectedFolderId: String?,
    onClearFilters: () -> Unit,
    onSelectCategory: (String) -> Unit,
    onNavigateToRadios: () -> Unit,
    onNavigateToLiveRoom: () -> Unit
) {
    val activeEpisode by viewModel.activeEpisode.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val allRadios by viewModel.allRadios.collectAsStateWithLifecycle()
    val activeLiveRoom by viewModel.activeLiveRoom.collectAsStateWithLifecycle()
    val activeRooms by viewModel.activeRooms.collectAsStateWithLifecycle()

    val playingRadioName = remember(activeEpisode, isPlaying, allRadios) {
        val ep = activeEpisode
        if (isPlaying && ep != null) {
            val matched = allRadios.firstOrNull { it.streamUrl == ep.audioUrl }
            when {
                matched != null -> matched.name
                ep.topic.equals("Rádio", ignoreCase = true) -> ep.title
                else -> null
            }
        } else {
            null
        }
    }

    val activeRoomsCount = remember(activeRooms, activeLiveRoom) {
        val streaming = activeRooms.count { it.isStreaming }
        when {
            streaming > 0 -> streaming
            activeLiveRoom?.isStreaming == true -> 1
            else -> 0
        }
    }

    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 2.dp)
            .testTag("podcasts_topics_row"),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item(key = "cat_all") {
            CategoryVerticalItem(
                category = "Tudo",
                isSelected = selectedFolderId == null && selectedCategory == "Todos",
                onClick = onClearFilters
            )
        }

        item(key = "shortcut_radios") {
            PodcastsQuickAccessChip(
                label = "Rádios",
                icon = Icons.Default.Radio,
                accentColor = CleanPrimary,
                isActive = !playingRadioName.isNullOrBlank(),
                badgeCount = 0,
                accessibilityLabel = if (!playingRadioName.isNullOrBlank()) {
                    "Abrir Rádios, a reproduzir $playingRadioName"
                } else {
                    "Abrir Rádios"
                },
                testTag = "podcasts_radios_shortcut",
                onClick = onNavigateToRadios
            )
        }

        item(key = "shortcut_live_room") {
            PodcastsQuickAccessChip(
                label = "Sala ao vivo",
                icon = Icons.Default.Groups,
                accentColor = CleanLiveRed,
                isActive = activeRoomsCount > 0,
                badgeCount = activeRoomsCount,
                accessibilityLabel = if (activeRoomsCount > 0) {
                    "Abrir Sala ao vivo, $activeRoomsCount ativa"
                } else {
                    "Abrir Sala ao vivo"
                },
                testTag = "podcasts_live_room_shortcut",
                onClick = onNavigateToLiveRoom
            )
        }

        if (categories.any { it != "Todos" }) {
            item(key = "topics_divider") {
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(20.dp)
                        .background(CleanOutline.copy(alpha = 0.3f))
                )
            }
        }

        items(categories.distinct().filter { it != "Todos" }, key = { "cat_$it" }) { category ->
            CategoryVerticalItem(
                category = category,
                isSelected = selectedCategory.equals(category, ignoreCase = true),
                onClick = { onSelectCategory(category) }
            )
        }
    }
}

@Composable
private fun PodcastsQuickAccessChip(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    isActive: Boolean,
    badgeCount: Int,
    accessibilityLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = accessibilityLabel
                role = Role.Button
            }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.height(36.dp),
            shape = RoundedCornerShape(18.dp),
            color = accentColor.copy(alpha = if (isActive) 0.20f else 0.11f),
            border = BorderStroke(
                width = if (isActive) 1.25.dp else 1.dp,
                color = accentColor.copy(alpha = if (isActive) 0.70f else 0.32f)
            )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isActive) accentColor else CleanTextPrimary,
                    maxLines = 1,
                    softWrap = false
                )
                if (isActive) {
                    PulsingShortcutDot(color = accentColor)
                    if (badgeCount > 0) {
                        Text(
                            text = "$badgeCount",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Black,
                            color = accentColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PulsingShortcutDot(color: Color) {
    val infiniteTransition = rememberInfiniteTransition(label = "podcast_shortcut_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.2f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "pulse_scale"
    )
    Box(
        modifier = Modifier
            .size(6.dp)
            .graphicsLayer {
                scaleX = pulse
                scaleY = pulse
            }
            .clip(CircleShape)
            .background(color)
    )
}
