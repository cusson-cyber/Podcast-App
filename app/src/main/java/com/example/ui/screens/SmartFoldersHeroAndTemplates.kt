package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SmartFolderPrefsHelper
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialAI
import com.example.ui.viewmodel.SmartFolderTemplateSpec

@Composable
internal fun SmartFoldersSummaryHero(
    folderCount: Int,
    organizedPodcastCount: Int,
    totalUnplayed: Int,
    totalRemainingMs: Long,
    onCreateDynamic: () -> Unit,
    onCreateManual: () -> Unit,
    onAutoGroup: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = CleanSurface,
        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            CleanPrimary.copy(alpha = 0.11f),
                            IndustrialAI.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "$folderCount pastas · $organizedPodcastCount shows",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = CleanTextPrimary
                    )
                    val remain = SmartFolderPrefsHelper.formatDurationSummary(totalRemainingMs)
                    Text(
                        text = "$totalUnplayed episódios por ouvir · $remain",
                        style = MaterialTheme.typography.bodySmall,
                        color = CleanTextSecondary
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickFolderHeroActionPill(
                    label = "Dinâmica",
                    icon = Icons.Filled.Tune,
                    tint = IndustrialAI,
                    testTag = "smart_folders_new_dynamic_btn",
                    modifier = Modifier.weight(1f),
                    onClick = onCreateDynamic
                )
                QuickFolderHeroActionPill(
                    label = "Manual",
                    icon = Icons.Filled.CreateNewFolder,
                    tint = CleanPrimary,
                    testTag = "smart_folders_new_manual_btn",
                    modifier = Modifier.weight(1f),
                    onClick = onCreateManual
                )
                QuickFolderHeroActionPill(
                    label = "Auto",
                    icon = Icons.Filled.AutoAwesome,
                    tint = CleanTextPrimary,
                    testTag = "smart_folders_auto_group_btn",
                    modifier = Modifier.weight(1f),
                    onClick = onAutoGroup
                )
            }
        }
    }
}

@Composable
private fun QuickFolderHeroActionPill(
    label: String,
    icon: ImageVector,
    tint: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.24f)),
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = tint,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun SmartFoldersTemplatesStrip(
    templates: List<SmartFolderTemplateSpec>,
    existingTitles: Set<String>,
    onApplyTemplate: (SmartFolderTemplateSpec) -> Unit
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 2.dp)
    ) {
        items(templates, key = { it.id }) { spec ->
            val exists = spec.title.lowercase() in existingTitles
            val accent = SmartFolderPrefsHelper.resolveColor(spec.colorKey, isDynamic = true)
            val icon = SmartFolderPrefsHelper.resolveIcon(spec.iconKey, isDynamic = true)
            Surface(
                onClick = { if (!exists) onApplyTemplate(spec) },
                shape = RoundedCornerShape(16.dp),
                color = if (exists) CleanSurface else accent.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, if (exists) CleanOutline.copy(alpha = 0.3f) else accent.copy(alpha = 0.35f)),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("smart_folder_template_${spec.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    Column {
                        Text(
                            text = if (exists) "${spec.title} ✓" else spec.title,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = CleanTextPrimary
                        )
                        Text(
                            text = spec.subtitle,
                            fontSize = 10.sp,
                            color = CleanTextSecondary
                        )
                    }
                }
            }
        }
    }
}
