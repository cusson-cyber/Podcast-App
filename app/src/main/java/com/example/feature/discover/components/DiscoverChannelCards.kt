package com.example.feature.discover.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastChannel
import com.example.ui.components.PodcastCoverImage
import com.example.ui.theme.IndustrialYouTube

@Composable
fun FreshnessBadge(pubDateMs: Long) {
    val now = System.currentTimeMillis()
    val diff = now - pubDateMs
    val oneDay = 24 * 60 * 60 * 1000L
    val sevenDays = 7 * oneDay

    val (text, color) = when {
        diff < oneDay -> "Novo hoje" to MaterialTheme.colorScheme.tertiary
        diff < sevenDays -> "Recente" to MaterialTheme.colorScheme.secondaryContainer
        else -> return
    }

    Surface(
        color = color,
        shape = RoundedCornerShape(4.dp),
        modifier = Modifier.padding(top = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 10.sp,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            color = if (diff < oneDay) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onSecondaryContainer
        )
    }
}

@Composable
fun CuratedPodcastCard(
    channel: PodcastChannel,
    isSubscribed: Boolean,
    onPodcastClick: (PodcastChannel) -> Unit,
    onToggleSubscription: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(140.dp)
            .padding(4.dp)
            .clickable { onPodcastClick(channel) }
    ) {
        Box(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
            PodcastCoverImage(
                imageUrl = channel.displayImageUrl,
                contentDescription = "${channel.title} artwork",
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp)),
                contentScale = ContentScale.Crop
            )

            IconButton(
                onClick = onToggleSubscription,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(48.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSubscribed) Color.DarkGray.copy(alpha = 0.8f)
                            else IndustrialYouTube
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSubscribed) Icons.Default.Check else Icons.Default.Add,
                        contentDescription = if (isSubscribed) "Remover subscrição" else "Subscrever",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = channel.title,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = channel.category,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ChannelItem(
    channel: PodcastChannel,
    isSubscribed: Boolean,
    onPodcastClick: (PodcastChannel) -> Unit,
    onToggleSubscription: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable { onPodcastClick(channel) },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PodcastCoverImage(
                imageUrl = channel.displayImageUrl,
                contentDescription = "${channel.title} artwork",
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp)),
                contentScale = ContentScale.Crop
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = channel.category,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (channel.description.startsWith("Por ")) {
                    Text(
                        text = channel.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FreshnessBadge(channel.lastEpisodePubDateMs)
            }
            IconButton(
                onClick = onToggleSubscription,
                modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = if (isSubscribed) Color.Transparent else IndustrialYouTube,
                    contentColor = if (isSubscribed) MaterialTheme.colorScheme.primary else Color.White
                )
            ) {
                Icon(
                    imageVector = if (isSubscribed) Icons.Default.Check else Icons.Default.Add,
                    contentDescription = if (isSubscribed) "Remover subscrição" else "Subscrever"
                )
            }
        }
    }
}

@Composable
fun TrendingItem(
    rank: Int,
    channel: PodcastChannel,
    isSubscribed: Boolean,
    onPodcastClick: (PodcastChannel) -> Unit,
    onToggleSubscription: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "#$rank",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(40.dp).padding(start = 16.dp),
            textAlign = TextAlign.Center
        )
        ChannelItem(channel, isSubscribed, onPodcastClick, onToggleSubscription)
    }
}
