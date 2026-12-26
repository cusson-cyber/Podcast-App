package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.PodcastEpisode
import com.example.ui.components.PodcastCoverImage
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialPlay

/**
 * Right-pane standby screen shown in landscape split mode whenever the user enters
 * the "Para Você" (For You) tab, preventing two active players simultaneously while
 * keeping the main episode preserved and paused for quick return.
 */
@Composable
internal fun ForYouLandscapeStandbyPane(
    preservedEpisode: PodcastEpisode?,
    isCompactHeight: Boolean,
    onReturnToPlayer: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CleanBackground)
            .statusBarsPadding()
            .padding(horizontal = if (isCompactHeight) 20.dp else 32.dp, vertical = 16.dp)
            .testTag("foryou_landscape_standby_pane"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isCompactHeight) 12.dp else 18.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = CleanSurface,
                border = BorderStroke(0.5.dp, CleanTextSecondary.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(CleanPrimary)
                    )
                    Text(
                        text = if (preservedEpisode != null) "PLAYER PRINCIPAL PAUSADO" else "MODO PARA VOCÊ",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        color = CleanTextSecondary,
                        maxLines = 1
                    )
                }
            }

            if (preservedEpisode != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = CleanSurface,
                    border = BorderStroke(0.75.dp, CleanOutline),
                    tonalElevation = 0.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(if (isCompactHeight) 12.dp else 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            PodcastCoverImage(
                                imageUrl = preservedEpisode.creatorAvatar,
                                contentDescription = preservedEpisode.title,
                                modifier = Modifier
                                    .size(if (isCompactHeight) 56.dp else 72.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop,
                                fallbackTitle = preservedEpisode.title
                            )
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(CleanBackground.copy(alpha = 0.85f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PauseCircle,
                                    contentDescription = "Pausado",
                                    tint = IndustrialPlay,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Guardado no Player",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanPrimary,
                                maxLines = 1
                            )
                            Text(
                                text = preservedEpisode.title,
                                fontSize = if (isCompactHeight) 13.sp else 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = CleanTextPrimary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.basicMarquee()
                            )
                            Text(
                                text = preservedEpisode.creatorName.ifBlank { "LydraCast" },
                                fontSize = 12.sp,
                                color = CleanTextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            } else {
                Surface(
                    modifier = Modifier.size(if (isCompactHeight) 60.dp else 76.dp),
                    shape = RoundedCornerShape(22.dp),
                    color = CleanSurface,
                    border = BorderStroke(0.75.dp, CleanOutline)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Headphones,
                            contentDescription = null,
                            tint = CleanPrimary,
                            modifier = Modifier.size(if (isCompactHeight) 28.dp else 36.dp)
                        )
                    }
                }
            }

            Text(
                text = if (preservedEpisode != null) {
                    "O seu episódio continua guardado e em pausa enquanto explora o Para Você, para evitar dois players ativos ao mesmo tempo."
                } else {
                    "O feed Para Você está ativo no painel esquerdo. O player principal fica reservado para evitar áudio duplicado."
                },
                fontSize = if (isCompactHeight) 12.sp else 13.sp,
                color = CleanTextSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = onReturnToPlayer,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = IndustrialPlay),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("foryou_standby_return_to_player_btn")
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (preservedEpisode != null) "Voltar ao Player" else "Explorar Podcasts",
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1
                )
            }
        }
    }
}
