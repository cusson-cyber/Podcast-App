package com.example.feature.foryou

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.absoluteValue

@Composable
fun LoadingRecommendationView(
    onShowAboutApp: () -> Unit,
    isLandscape: Boolean,
    context: Context,
    haptic: HapticFeedback
) {
    val infiniteTransition = rememberInfiniteTransition(label = "loading")
    val alpha by infiniteTransition.animateFloat(
        initialValue = 0.4f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "alpha"
    )

    val dynamicPhrases = listOf(
        "💡 Smart Playlists para foco total.",
        "🎙️ Magic Mix via pesquisa por voz.",
        "🚀 Pastas Inteligentes na biblioteca.",
        "🔥 Streak de dias para consistência.",
        "📂 Organização local de regras."
    )
    var phraseIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15000)
            phraseIndex = (phraseIndex + 1) % dynamicPhrases.size
        }
    }

    val selectedPhrase = dynamicPhrases[phraseIndex]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .then(if (isLandscape) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(vertical = if (isLandscape) 8.dp else 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = if (isLandscape) Arrangement.Top else Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = if (isLandscape) 0.dp else 12.dp)
                .then(
                    if (isLandscape) {
                        Modifier.sizeIn(maxWidth = 190.dp, maxHeight = 190.dp).fillMaxWidth(0.65f).aspectRatio(1f)
                    } else {
                        Modifier.sizeIn(maxWidth = 420.dp, maxHeight = 420.dp).fillMaxWidth(0.92f).aspectRatio(1f)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxSize()
                    .shadow(24.dp, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = CleanSurface.copy(alpha = 0.1f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    CleanPrimary.copy(alpha = 0.05f),
                                    CleanPrimary.copy(alpha = 0.15f),
                                    CleanPrimary.copy(alpha = 0.05f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.graphicsLayer { this.alpha = alpha }
                    ) {
                        Icon(
                            Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = CleanPrimary.copy(alpha = 0.6f),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Text(
                            text = "Aguarde um pouquinho,\na buscar episódios personalizados...",
                            color = CleanTextPrimary,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            lineHeight = 22.sp
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .height(if (isLandscape) 2.dp else 4.dp)
                .clip(CircleShape)
                .background(CleanOutline.copy(alpha = 0.1f))
        )

        Spacer(modifier = Modifier.height(if (isLandscape) 4.dp else 12.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {}, enabled = false, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.ThumbDownOffAlt, null, tint = CleanTextSecondary.copy(alpha = 0.3f), modifier = Modifier.size(28.dp))
            }

            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = selectedPhrase,
                    color = CleanTextPrimary,
                    style = if (isLandscape) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    fontSize = if (isLandscape) 14.sp else 18.sp,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, velocity = 25.dp, initialDelayMillis = 1000)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Saiba mais sobre nós",
                    color = CleanPrimary,
                    style = if (isLandscape) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clickable { onShowAboutApp() }
                        .padding(vertical = 4.dp)
                )
            }

            IconButton(onClick = {}, enabled = false, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.FavoriteBorder, null, tint = CleanTextSecondary.copy(alpha = 0.3f), modifier = Modifier.size(28.dp))
            }
        }
    }
}

@Composable
fun RecommendationPager(
    pagerState: PagerState,
    filteredRecommendations: List<PodcastRecommendation>,
    isPlaying: Boolean,
    currentPos: Long,
    totalDur: Long,
    playbackProgress: Float,
    onNavigateToPodcast: (String) -> Unit,
    haptic: HapticFeedback,
    onDislike: (String, String) -> Unit,
    onToggleLike: (PodcastRecommendation) -> Unit,
    likedEpisodeIds: Set<String>,
    onShowDescription: (PodcastRecommendation) -> Unit,
    subscribedChannels: List<String> = emptyList(),
    onToggleSubscription: (PodcastRecommendation) -> Unit = {},
    onOpenFullPlayer: (PodcastEpisode) -> Unit = {},
    isSummarizing: String? = null,
    onGenerateSummary: (PodcastRecommendation) -> Unit = {},
    isLandscape: Boolean = false,
    accentColor: Color = CleanPrimary,
    activePreviewEpisodeId: String? = null,
    controls: @Composable (PodcastRecommendation) -> Unit = {}
) {
    val context = LocalContext.current

    HorizontalPager(
        state = pagerState,
        modifier = Modifier.fillMaxSize(),
        beyondViewportPageCount = 1,
        contentPadding = PaddingValues(horizontal = if (isLandscape) 20.dp else 0.dp),
        pageSpacing = 0.dp,
        key = { page ->
            val id = filteredRecommendations.getOrNull(page)?.id
            if (!id.isNullOrBlank()) id else "empty_$page"
        }
    ) { page ->
        val recommendation = filteredRecommendations.getOrNull(page) ?: return@HorizontalPager

        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue
                    val fraction = 1f - pageOffset.coerceIn(0f, 1f)
                    val scale = lerp(start = 0.85f, stop = 1.0f, fraction = fraction)
                    scaleX = scale
                    scaleY = scale
                    alpha = lerp(start = 0.5f, stop = 1.0f, fraction = fraction)
                }
                .padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .padding(horizontal = if (isLandscape) 0.dp else 12.dp),
                contentAlignment = Alignment.Center
            ) {
                val boundedW = if (maxWidth.value.isFinite()) maxWidth else 360.dp
                val boundedH = if (maxHeight.value.isFinite()) maxHeight else boundedW
                val maxCardW = when {
                    isLandscape -> minOf(boundedW * 0.72f, 240.dp)
                    boundedW >= 560.dp -> 440.dp
                    else -> boundedW * 0.94f
                }
                val cardSide = minOf(maxCardW, boundedH).coerceAtLeast(80.dp)
                Card(
                    modifier = Modifier.size(cardSide).shadow(24.dp, RoundedCornerShape(24.dp)).testTag("foryou_artwork_card"),
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = CleanSurface)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val imageModel = remember(recommendation.imageUrl) {
                            recommendation.imageUrl.takeIf { it.isNotBlank() }?.let { url ->
                                ImageRequest.Builder(context)
                                    .data(url)
                                    .size(720)
                                    .crossfade(false)
                                    .build()
                            }
                        }
                        AsyncImage(
                            model = imageModel,
                            contentDescription = recommendation.title.ifBlank { "Capa do episódio" },
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )

                        Column(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.Black.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f))
                            ) {
                                Text(
                                    text = recommendation.category.uppercase(),
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    letterSpacing = 0.5.sp
                                )
                            }
                            ForYouOriginAndReasonBadges(recommendation)
                        }

                        val isSubscribed = subscribedChannels.contains(recommendation.feedUrl) ||
                            (recommendation.feedUrl.isEmpty() && subscribedChannels.contains(recommendation.audio))
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(16.dp)
                                .size(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onToggleSubscription(recommendation)
                                },
                            color = Color.Black.copy(alpha = 0.5f)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isSubscribed) Icons.Default.CheckCircle else Icons.Default.Add,
                                    contentDescription = "Subscrever",
                                    tint = if (isSubscribed) CleanPrimary else Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        val isCardActive = activePreviewEpisodeId == recommendation.id
                        ForYouLiveCardAudioOverlay(
                            recommendation = recommendation,
                            isCardActive = isCardActive,
                            isPlaying = isPlaying,
                            accentColor = accentColor,
                            context = context
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 2.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                ForYouLiveCardTimeBadge(
                    recommendation = recommendation,
                    isCardActive = activePreviewEpisodeId == recommendation.id
                )
            }

            Spacer(modifier = Modifier.height(if (isLandscape) 2.dp else 6.dp))
            Row(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDislike(recommendation.author, recommendation.category)
                }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.ThumbDownOffAlt, null, tint = CleanTextSecondary, modifier = Modifier.size(28.dp))
                }

                Column(
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = recommendation.title,
                        color = CleanTextPrimary,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        fontSize = 20.sp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onShowDescription(recommendation) }
                            .basicMarquee(velocity = 40.dp, initialDelayMillis = 1500, iterations = Int.MAX_VALUE)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = recommendation.author.ifBlank { "Canal de Podcast" },
                        color = CleanPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val target = com.example.data.api.AppleIdAndUrlHelper.resolveChannelNavTarget(
                                    feedUrl = recommendation.feedUrl,
                                    creatorName = recommendation.author
                                )
                                if (target.isNotBlank()) onNavigateToPodcast(target)
                            }
                            .basicMarquee(velocity = 40.dp, initialDelayMillis = 1500, iterations = Int.MAX_VALUE)
                    )
                }

                val isLiked = recommendation.id.isNotBlank() && likedEpisodeIds.contains(recommendation.id)
                IconButton(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggleLike(recommendation)
                }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        null,
                        tint = if (isLiked) CleanPrimary else CleanTextSecondary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}

internal fun openYouTubeEpisode(context: Context, url: String, title: String, author: String) {
    try {
        val finalUrl = when {
            url.isNotBlank() && url.startsWith("http") -> url
            url.isNotBlank() -> "https://www.youtube.com/watch?v=$url"
            else -> "https://www.youtube.com/results?search_query=${Uri.encode("$title $author")}"
        }
        val ytIntent = Intent(Intent.ACTION_VIEW, Uri.parse(finalUrl)).apply {
            if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(ytIntent)
    } catch (e: Exception) {
        Toast.makeText(context, "Não foi possível abrir o YouTube", Toast.LENGTH_SHORT).show()
    }
}
