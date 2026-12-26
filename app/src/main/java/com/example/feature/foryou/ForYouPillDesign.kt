package com.example.feature.foryou

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppTheme
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.resolvedTheme

@Immutable
data class ForYouArtworkPillPalette(
    val activeContainer: Color,
    val activeContent: Color,
    val activeBorder: Color,
    val inactiveContainer: Color,
    val inactiveContent: Color,
    val inactiveSecondaryContent: Color,
    val inactiveIconTint: Color,
    val inactiveBorder: Color,
    val selectedOptionContainer: Color,
    val dragHighlightContainer: Color,
    val dragHighlightBorder: Color
)

@Composable
fun rememberForYouPillPalette(
    artworkBgColor: Color = CleanBackground,
    artworkAccentColor: Color = CleanPrimary
): ForYouArtworkPillPalette {
    val isLight = resolvedTheme == AppTheme.LIGHT
    val surfaceToken = CleanSurface
    val bgToken = CleanBackground
    val outlineToken = CleanOutline
    val primaryTextToken = CleanTextPrimary
    val secondaryTextToken = CleanTextSecondary
    val onPrimaryToken = MaterialTheme.colorScheme.onPrimary
    val darkInkToken = if (isLight) primaryTextToken else bgToken

    return remember(
        artworkBgColor,
        artworkAccentColor,
        isLight,
        surfaceToken,
        bgToken,
        outlineToken,
        primaryTextToken,
        secondaryTextToken,
        onPrimaryToken
    ) {
        val activeContainer = artworkAccentColor
        val activeContent = if (activeContainer.luminance() > 0.45f) darkInkToken else onPrimaryToken
        val inactiveContainer = lerp(surfaceToken, artworkBgColor, if (isLight) 0.40f else 0.48f)
        val inactiveBorder = lerp(outlineToken.copy(alpha = 0.45f), artworkAccentColor.copy(alpha = 0.58f), 0.42f)
        val selectedOptionContainer = lerp(inactiveContainer, artworkAccentColor, if (isLight) 0.18f else 0.24f)
        val dragHighlightContainer = lerp(inactiveContainer, artworkAccentColor, if (isLight) 0.24f else 0.30f)
        ForYouArtworkPillPalette(
            activeContainer = activeContainer,
            activeContent = activeContent,
            activeBorder = activeContainer,
            inactiveContainer = inactiveContainer,
            inactiveContent = primaryTextToken,
            inactiveSecondaryContent = secondaryTextToken,
            inactiveIconTint = artworkAccentColor,
            inactiveBorder = inactiveBorder,
            selectedOptionContainer = selectedOptionContainer,
            dragHighlightContainer = dragHighlightContainer,
            dragHighlightBorder = artworkAccentColor
        )
    }
}

@Composable
fun ForYouCategoryMenuButton(
    selectedCategory: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pillPalette: ForYouArtworkPillPalette = rememberForYouPillPalette()
) {
    val isAll = selectedCategory.isBlank() || selectedCategory.equals("Todos", ignoreCase = true)
    val label = if (isAll) "All categories" else selectedCategory
    val containerColor = if (isAll) pillPalette.inactiveContainer else pillPalette.activeContainer
    val borderColor = if (isAll) pillPalette.inactiveBorder else pillPalette.activeBorder
    val leadingTint = if (isAll) pillPalette.inactiveIconTint else pillPalette.activeContent
    val textColor = if (isAll) pillPalette.inactiveContent else pillPalette.activeContent
    val chevronTint = if (isAll) pillPalette.inactiveSecondaryContent else pillPalette.activeContent

    Surface(
        onClick = onClick,
        modifier = modifier
            .height(48.dp)
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("foryou_all_categories_btn"),
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        border = BorderStroke(width = 1.dp, color = borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.FilterList,
                contentDescription = null,
                tint = leadingTint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = textColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .basicMarquee()
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "Selecionar categoria",
                tint = chevronTint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun ForYouFiltersMenuButton(
    durationFilter: ForYouDurationFilter,
    languageFilter: ForYouLanguageFilter,
    countryFilter: ForYouCountryFilter = ForYouCountryFilter.ALL,
    isUsingExternal: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pillPalette: ForYouArtworkPillPalette = rememberForYouPillPalette()
) {
    val hasCustom = durationFilter != ForYouDurationFilter.ALL || languageFilter != ForYouLanguageFilter.ALL || countryFilter != ForYouCountryFilter.ALL || isUsingExternal
    val label = buildString {
        if (countryFilter != ForYouCountryFilter.ALL) append(countryFilter.label)
        if (languageFilter != ForYouLanguageFilter.ALL) {
            if (isNotEmpty()) append(" • ")
            append(languageFilter.label)
        }
        if (durationFilter != ForYouDurationFilter.ALL) {
            if (isNotEmpty()) append(" • ")
            append(durationFilter.label)
        }
        if (isUsingExternal) {
            if (isNotEmpty()) append(" • ")
            append("Externo")
        }
        if (isEmpty()) append("Filtros")
    }
    val containerColor = if (hasCustom) pillPalette.activeContainer else pillPalette.inactiveContainer
    val borderColor = if (hasCustom) pillPalette.activeBorder else pillPalette.inactiveBorder
    val leadingTint = if (hasCustom) pillPalette.activeContent else pillPalette.inactiveIconTint
    val textColor = if (hasCustom) pillPalette.activeContent else pillPalette.inactiveContent
    val chevronTint = if (hasCustom) pillPalette.activeContent else pillPalette.inactiveSecondaryContent

    Surface(
        onClick = onClick,
        modifier = modifier
            .height(48.dp)
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .testTag("foryou_filters_menu_btn"),
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        border = BorderStroke(width = 1.dp, color = borderColor)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Tune,
                contentDescription = null,
                tint = leadingTint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = textColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .weight(1f, fill = false)
                    .basicMarquee()
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = "Abrir filtros e origem",
                tint = chevronTint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun ForYouQuickFilterPill(
    label: String,
    isSelected: Boolean,
    pillPalette: ForYouArtworkPillPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .height(48.dp)
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp),
        shape = RoundedCornerShape(24.dp),
        color = if (isSelected) pillPalette.activeContainer else pillPalette.inactiveContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) pillPalette.activeBorder else pillPalette.inactiveBorder
        )
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            Text(
                text = label,
                color = if (isSelected) pillPalette.activeContent else pillPalette.inactiveContent,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.basicMarquee()
            )
        }
    }
}

@Composable
internal fun EmptyForYouCategoryState(
    selectedCategory: String,
    pillPalette: ForYouArtworkPillPalette,
    errorMessage: String? = null,
    onRetryExternal: (() -> Unit)? = null,
    onResetCategory: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp)
            .testTag("foryou_empty_category_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = pillPalette.inactiveIconTint,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Nenhum episódio em \"$selectedCategory\"",
            color = CleanTextPrimary,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = errorMessage ?: "Não foram encontrados episódios compatíveis na Biblioteca, Descobrir ou filtros atuais.",
            color = CleanTextSecondary,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (onRetryExternal != null) {
                OutlinedButton(
                    onClick = onRetryExternal,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, pillPalette.inactiveBorder),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = pillPalette.inactiveContainer),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("foryou_retry_external_btn")
                ) {
                    Text(
                        text = "Tentar repositório externo",
                        color = pillPalette.inactiveIconTint,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.basicMarquee()
                    )
                }
            }
            Button(
                onClick = onResetCategory,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("foryou_reset_category_btn"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = pillPalette.activeContainer,
                    contentColor = pillPalette.activeContent
                )
            ) {
                Text(
                    text = "All categories",
                    color = pillPalette.activeContent,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.basicMarquee()
                )
            }
        }
    }
}
