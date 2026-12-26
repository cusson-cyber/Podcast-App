package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.data.rss.UrlSanitizer
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary

@Composable
fun PodcastCoverImage(
    imageUrl: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallbackTitle: String? = null,
    onImageSuccess: ((android.graphics.drawable.Drawable) -> Unit)? = null,
    onImageError: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val sanitizedUrl = UrlSanitizer.sanitizeUrl(imageUrl).takeIf { it.isNotBlank() }

    if (sanitizedUrl != null) {
        SubcomposeAsyncImage(
            model = ImageRequest.Builder(context)
                .data(sanitizedUrl)
                .crossfade(true)
                .allowHardware(onImageSuccess == null)
                .build(),
            contentDescription = contentDescription,
            modifier = modifier,
            contentScale = contentScale,
            onSuccess = { state ->
                onImageSuccess?.invoke(state.result.drawable)
            },
            onError = {
                onImageError?.invoke()
            },
            loading = {
                PodcastArtworkPlaceholder(
                    title = fallbackTitle,
                    contentDescription = contentDescription,
                    modifier = Modifier.fillMaxSize()
                )
            },
            error = {
                PodcastArtworkPlaceholder(
                    title = fallbackTitle,
                    contentDescription = contentDescription,
                    modifier = Modifier.fillMaxSize()
                )
            }
        )
    } else {
        PodcastArtworkPlaceholder(
            title = fallbackTitle,
            contentDescription = contentDescription,
            modifier = modifier
        )
    }
}

@Composable
fun PodcastArtworkPlaceholder(
    title: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier
) {
    val paletteColors = listOf(
        CleanSurface,
        CleanPrimary.copy(alpha = 0.25f)
    )
    Box(
        modifier = modifier.background(Brush.linearGradient(paletteColors)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.Podcasts,
                contentDescription = contentDescription,
                tint = CleanPrimary.copy(alpha = 0.85f),
                modifier = Modifier.size(30.dp)
            )
            if (!title.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = title,
                    color = CleanTextPrimary.copy(alpha = 0.9f),
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
