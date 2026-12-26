package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.RssChannel
import com.example.ui.components.PodcastCoverImage
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@Composable
internal fun PodcastChannelListCard(
    feed: RssChannel,
    progress: Float,
    hasNew: Boolean,
    unplayedCount: Int,
    isDraggingThis: Boolean,
    itemElevation: Dp,
    itemShape: RoundedCornerShape,
    cardBorder: BorderStroke,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .shadow(elevation = itemElevation, shape = itemShape, clip = false)
            .clip(itemShape)
            .clickable(onClick = onClick)
            .testTag("podcast_channel_card_${feed.feedUrl.hashCode()}"),
        shape = itemShape,
        color = CleanSurface,
        border = cardBorder
    ) {
        Row(
            modifier = Modifier
                .then(
                    if (isDraggingThis) {
                        Modifier.background(CleanPrimary.copy(alpha = 0.06f))
                    } else {
                        Modifier
                    }
                )
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PodcastCoverImage(
                imageUrl = feed.imageUrl,
                contentDescription = feed.title,
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Crop,
                fallbackTitle = feed.title
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = feed.title.ifBlank { "Podcast" },
                    color = CleanTextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (feed.category.isNotBlank()) {
                    Text(
                        text = feed.category,
                        color = CleanTextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                    color = CleanPrimary,
                    trackColor = CleanOutline.copy(alpha = 0.35f)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (hasNew) NewEpisodeBadge()
                if (unplayedCount > 0) UnplayedBadge(count = unplayedCount)
            }
        }
    }
}

@Composable
internal fun PodcastChannelGridCard(
    feed: RssChannel,
    progress: Float,
    hasNew: Boolean,
    unplayedCount: Int,
    itemElevation: Dp,
    itemShape: RoundedCornerShape,
    cardBorder: BorderStroke,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .padding(4.dp)
            .aspectRatio(1f)
            .shadow(elevation = itemElevation, shape = itemShape, clip = false)
            .clip(itemShape)
            .background(CleanSurface)
            .border(cardBorder, itemShape)
            .clickable(onClick = onClick)
            .testTag("podcast_channel_card_${feed.feedUrl.hashCode()}")
    ) {
        PodcastCoverImage(
            imageUrl = feed.imageUrl,
            contentDescription = feed.title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
            fallbackTitle = feed.title
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                    )
                )
        )

        Row(
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (hasNew) NewEpisodeBadge()
            if (unplayedCount > 0) UnplayedBadge(count = unplayedCount)
        }

        Column(
            modifier = Modifier.align(Alignment.BottomStart)
        ) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp)),
                color = CleanPrimary,
                trackColor = Color.White.copy(alpha = 0.2f)
            )
        }
    }
}

@Composable
fun NewEpisodeBadge() {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(CleanPrimary)
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        Text("NOVO", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun UnplayedBadge(count: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Red)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text = count.toString(), color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}
