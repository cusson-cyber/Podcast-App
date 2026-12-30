package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.database.Bookmark
import com.example.ui.components.BookmarkItemCard
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@Composable
internal fun ProfileHeroHeader(
    topArtUrl: String?,
    topPodcastName: String?,
    avatarUrl: String?,
    userName: String?,
    streakDays: Int,
    isDark: Boolean,
    onOpenSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(190.dp)
    ) {
        // Layer 1: Base background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CleanBackground)
        )

        // Layer 2: Artwork ambient
        if (topArtUrl != null) {
            AsyncImage(
                model = topArtUrl,
                contentDescription = null,
                modifier = Modifier
                    .size(140.dp)
                    .graphicsLayer(
                        rotationZ = -8f,
                        scaleX = 1.6f,
                        scaleY = 1.6f,
                        alpha = if (isDark) 0.25f else 0.2f
                    )
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(24.dp))
                    .blur(1.dp),
                contentScale = ContentScale.Crop
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(CleanPrimary.copy(alpha = 0.28f), Color.Transparent),
                            center = Offset(0.5f, 0.6f),
                            radius = 0.55f
                        )
                    )
            )
        }

        // Layer 3: Noise texture overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                color = Color.White.copy(alpha = 0.02f),
                blendMode = BlendMode.Overlay
            )
        }

        // Layer 4: Bottom fade to background
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(80.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, CleanBackground)
                    )
                )
        )

        // Layer 5: Top row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "LYDRACAST",
                fontSize = 11.sp,
                color = CleanTextPrimary.copy(alpha = if (isDark) 0.3f else 0.2f),
                fontWeight = FontWeight.Black,
                letterSpacing = 2.5.sp
            )

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Definições",
                    modifier = Modifier.size(20.dp),
                    tint = CleanTextSecondary
                )
            }
        }

        // Layer 6: Center content
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Avatar with ring and streak
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .border(2.dp, CleanPrimary.copy(alpha = 0.4f), RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        modifier = Modifier.size(66.dp),
                        shape = RoundedCornerShape(20.dp),
                        color = CleanSurface,
                        border = BorderStroke(2.dp, CleanPrimary.copy(alpha = 0.6f))
                    ) {
                        if (avatarUrl != null) {
                            AsyncImage(
                                model = avatarUrl,
                                contentDescription = "Avatar",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = null,
                                    modifier = Modifier.size(30.dp),
                                    tint = CleanPrimary
                                )
                            }
                        }
                    }
                }

                // Streak badge
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 8.dp, y = (-4).dp),
                    shape = RoundedCornerShape(8.dp),
                    color = com.example.ui.theme.CleanGold,
                    border = BorderStroke(1.5.dp, CleanBackground),
                    shadowElevation = 4.dp
                ) {
                    Text(
                        text = "🔥 $streakDays",
                        fontSize = 11.sp,
                        color = CleanBackground,
                        fontWeight = FontWeight.Black,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = userName ?: "Visitante",
                fontSize = 18.sp,
                color = CleanTextPrimary,
                fontWeight = FontWeight.Bold
            )

            topPodcastName?.let { topName ->
                Surface(
                    modifier = Modifier.padding(top = 6.dp),
                    color = CleanPrimary.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(0.5.dp, CleanPrimary.copy(alpha = 0.3f))
                ) {
                    Text(
                        text = "MAIS OUVIDO: ${topName.uppercase()}",
                        fontSize = 11.sp,
                        color = CleanPrimary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
internal fun ProfileStatsRow(
    totalHoursListened: String,
    daysListened: Int,
    favoriteCount: Int,
    isDark: Boolean,
    cardColor: Color,
    borderColor: Color,
    cardElevation: Dp
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ProfileStatCard(
            value = totalHoursListened,
            label = "Total ouvido",
            isDark = isDark,
            surfaceColor = cardColor,
            borderColor = borderColor,
            elevation = cardElevation,
            modifier = Modifier.weight(1f)
        )
        ProfileStatCard(
            value = daysListened.toString(),
            label = "Dias ouvidos",
            isDark = isDark,
            surfaceColor = cardColor,
            borderColor = borderColor,
            elevation = cardElevation,
            modifier = Modifier.weight(1f)
        )
        ProfileStatCard(
            value = favoriteCount.toString(),
            label = "Favoritos",
            isDark = isDark,
            surfaceColor = cardColor,
            borderColor = borderColor,
            elevation = cardElevation,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
internal fun ProfileBookmarksSection(
    bookmarks: List<Bookmark>,
    cardColor: Color,
    borderColor: Color,
    cardElevation: Dp,
    onShowAllBookmarks: () -> Unit,
    onPlayBookmark: (Bookmark) -> Unit,
    onEditBookmark: (Bookmark) -> Unit,
    onShareBookmark: (Bookmark) -> Unit,
    onDeleteBookmark: (Bookmark) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Bookmark,
                    contentDescription = null,
                    tint = CleanPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Marcadores & Notas (${bookmarks.size})",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary
                )
            }
            if (bookmarks.isNotEmpty()) {
                TextButton(
                    onClick = onShowAllBookmarks,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = "Ver todos",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = CleanPrimary
                    )
                }
            }
        }

        if (bookmarks.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = cardColor,
                border = BorderStroke(0.5.dp, borderColor),
                shadowElevation = cardElevation
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.BookmarkBorder,
                        contentDescription = null,
                        tint = CleanPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Guarde momentos no Player ou no detalhe do episódio para consultar e partilhar notas aqui.",
                        fontSize = 12.sp,
                        color = CleanTextSecondary,
                        lineHeight = 17.sp
                    )
                }
            }
        } else {
            bookmarks.take(3).forEach { bookmark ->
                BookmarkItemCard(
                    bookmark = bookmark,
                    showEpisodeHeader = true,
                    onPlayAtBookmark = { onPlayBookmark(bookmark) },
                    onEdit = { onEditBookmark(bookmark) },
                    onShare = { onShareBookmark(bookmark) },
                    onDelete = { onDeleteBookmark(bookmark) }
                )
            }
        }
    }
}
