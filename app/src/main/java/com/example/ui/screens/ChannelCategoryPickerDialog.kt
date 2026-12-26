package com.example.ui.screens

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import com.example.data.ChannelCategoryOverride
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastPlaybackProfileEntity
import com.example.feature.foryou.CategoryMapper
import com.example.ui.components.PodcastPlaybackProfileDialog
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSecondary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.viewmodel.CastViewModel

@Composable
internal fun ChannelDetailsDialogsHost(
    viewModel: CastViewModel,
    context: Context,
    channel: PodcastChannel?,
    resolvedProfileFeedUrl: String,
    channelProfile: PodcastPlaybackProfileEntity?,
    isInLibrary: Boolean,
    originalChannelCategory: String,
    activeCategoryOverride: ChannelCategoryOverride?,
    showProfileDialog: Boolean,
    showCategoryDialog: Boolean,
    onDismissProfile: () -> Unit,
    onDismissCategory: () -> Unit
) {
    if (showProfileDialog) {
        val defaultSpeed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
        val defaultIntro by viewModel.skipIntroMs.collectAsStateWithLifecycle(initialValue = 0L)
        val defaultOutro by viewModel.skipOutroMs.collectAsStateWithLifecycle(initialValue = 0L)
        val inboxEpisodes by viewModel.triage.inboxEpisodes.collectAsStateWithLifecycle()
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        val pendingInboxCount = remember(inboxEpisodes, resolvedProfileFeedUrl) {
            inboxEpisodes.count { it.feedUrl == resolvedProfileFeedUrl }
        }
        PodcastPlaybackProfileDialog(
            podcastTitle = channel?.title.orEmpty(),
            existingProfile = channelProfile,
            defaultSpeed = defaultSpeed,
            defaultSkipIntroMs = defaultIntro,
            defaultSkipOutroMs = defaultOutro,
            pendingInboxCount = pendingInboxCount,
            onSave = { sp, intro, outro ->
                viewModel.savePodcastPlaybackProfile(resolvedProfileFeedUrl, sp, intro, outro)
                Toast.makeText(context, "Perfil de reprodução guardado", Toast.LENGTH_SHORT).show()
            },
            onSaveWithAutomation = { sp, intro, outro, routing, autoArchive, applyToPending ->
                viewModel.savePodcastPlaybackProfile(
                    feedUrl = resolvedProfileFeedUrl,
                    speed = sp,
                    skipIntroMs = intro,
                    skipOutroMs = outro,
                    routing = routing.storageValue,
                    autoArchive = autoArchive
                )
                if (applyToPending) {
                    scope.launch {
                        val count = viewModel.triage.applyRoutingRuleToPendingInbox(resolvedProfileFeedUrl, routing)
                        if (count > 0) {
                            Toast.makeText(context, "$count episódios atualizados", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
                Toast.makeText(context, "Perfil e automação guardados", Toast.LENGTH_SHORT).show()
            },
            onResetToGlobal = {
                viewModel.deletePodcastPlaybackProfile(resolvedProfileFeedUrl)
                Toast.makeText(context, "Perfil reposto para global", Toast.LENGTH_SHORT).show()
            },
            onDismiss = onDismissProfile
        )
    }

    if (showCategoryDialog && isInLibrary) {
        channel?.let { ch ->
            ChannelCategoryPickerDialog(
                podcastTitle = ch.title,
                currentCategory = ch.category,
                originalCategory = originalChannelCategory,
                hasOverride = activeCategoryOverride != null,
                onSelectCategory = { newCategory ->
                    if (activeCategoryOverride != null &&
                        originalChannelCategory.isNotBlank() &&
                        newCategory.equals(originalChannelCategory, ignoreCase = true)
                    ) {
                        viewModel.clearChannelCategoryOverride(ch)
                    } else {
                        viewModel.setChannelCategoryOverride(ch, newCategory, originalChannelCategory)
                    }
                    Toast.makeText(context, "Categoria alterada para $newCategory", Toast.LENGTH_SHORT).show()
                    onDismissCategory()
                },
                onRestoreOriginal = {
                    viewModel.clearChannelCategoryOverride(ch)
                    Toast.makeText(context, "Categoria original restaurada", Toast.LENGTH_SHORT).show()
                    onDismissCategory()
                },
                onDismiss = onDismissCategory
            )
        }
    }
}

@Composable
internal fun ChannelCategoryPickerDialog(
    podcastTitle: String,
    currentCategory: String,
    originalCategory: String,
    hasOverride: Boolean,
    onSelectCategory: (String) -> Unit,
    onRestoreOriginal: () -> Unit,
    onDismiss: () -> Unit
) {
    val categoryOptions = remember(currentCategory, originalCategory) {
        buildList {
            addAll(CategoryMapper.all)
            if (originalCategory.isNotBlank() &&
                none { it.equals(originalCategory, ignoreCase = true) }
            ) {
                add(originalCategory)
            }
            if (currentCategory.isNotBlank() &&
                none { it.equals(currentCategory, ignoreCase = true) }
            ) {
                add(currentCategory)
            }
        }.distinct()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CleanSurface,
        modifier = Modifier.testTag("channel_category_picker_dialog"),
        title = {
            Column {
                Text(
                    text = "Alterar categoria",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary
                )
                if (podcastTitle.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = podcastTitle,
                        fontSize = 12.sp,
                        color = CleanTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (originalCategory.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (hasOverride) {
                            "Original: $originalCategory"
                        } else {
                            "Atual: $originalCategory"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = CleanPrimary
                    )
                }
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categoryOptions, key = { it }) { category ->
                    val isSelected = category.equals(currentCategory, ignoreCase = true)
                    Surface(
                        onClick = { onSelectCategory(category) },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) CleanSecondary else CleanSurface,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) CleanPrimary else CleanOutline.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("channel_category_option_$category")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = category,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) CleanPrimary else CleanTextPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selecionado",
                                    tint = CleanPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("channel_category_cancel_btn")
            ) {
                Text("Fechar", color = CleanTextSecondary, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = if (hasOverride) {
            {
                TextButton(
                    onClick = onRestoreOriginal,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("channel_category_restore_btn")
                ) {
                    Text("Restaurar original", color = CleanPrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            null
        }
    )
}
