package com.example.feature.foryou

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForYouFiltersPickerSheet(
    durationFilter: ForYouDurationFilter,
    languageFilter: ForYouLanguageFilter,
    countryFilter: ForYouCountryFilter,
    isUsingExternal: Boolean,
    pillPalette: ForYouArtworkPillPalette = rememberForYouPillPalette(),
    onDurationSelected: (ForYouDurationFilter) -> Unit,
    onLanguageSelected: (ForYouLanguageFilter) -> Unit,
    onCountrySelected: (ForYouCountryFilter) -> Unit,
    onForceExternalSearch: () -> Unit,
    mutedCount: Int = 0,
    onOpenMutedShows: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CleanBackground,
        dragHandle = { BottomSheetDefaults.DragHandle(color = pillPalette.inactiveIconTint.copy(alpha = 0.6f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("foryou_filters_picker_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Filtros e Catálogo Externo",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = CleanTextPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (countryFilter != ForYouCountryFilter.ALL ||
                    languageFilter != ForYouLanguageFilter.ALL ||
                    durationFilter != ForYouDurationFilter.ALL
                ) {
                    Surface(
                        onClick = {
                            onCountrySelected(ForYouCountryFilter.ALL)
                            onLanguageSelected(ForYouLanguageFilter.ALL)
                            onDurationSelected(ForYouDurationFilter.ALL)
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("foryou_clear_filters_btn"),
                        shape = RoundedCornerShape(24.dp),
                        color = pillPalette.inactiveContainer,
                        border = BorderStroke(1.dp, pillPalette.inactiveBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Limpar",
                                color = pillPalette.inactiveIconTint,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Combine país, idioma e duração ou pesquise diretamente fora do LydraCast.",
                style = MaterialTheme.typography.bodySmall,
                color = CleanTextSecondary
            )
            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "País",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = pillPalette.inactiveIconTint
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("foryou_country_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ForYouCountryFilter.values().forEach { country ->
                    ForYouQuickFilterPill(
                        label = country.label,
                        isSelected = countryFilter == country,
                        pillPalette = pillPalette,
                        onClick = { onCountrySelected(country) },
                        modifier = Modifier
                            .widthIn(min = 84.dp)
                            .testTag("foryou_country_option_${country.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Idioma",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = pillPalette.inactiveIconTint
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("foryou_language_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ForYouLanguageFilter.values().forEach { lang ->
                    ForYouQuickFilterPill(
                        label = lang.label,
                        isSelected = languageFilter == lang,
                        pillPalette = pillPalette,
                        onClick = { onLanguageSelected(lang) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("foryou_lang_option_${lang.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "Duração",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = pillPalette.inactiveIconTint
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .testTag("foryou_duration_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ForYouDurationFilter.values().forEach { dur ->
                    ForYouQuickFilterPill(
                        label = dur.label,
                        isSelected = durationFilter == dur,
                        pillPalette = pillPalette,
                        onClick = { onDurationSelected(dur) },
                        modifier = Modifier
                            .widthIn(min = 84.dp)
                            .testTag("foryou_dur_option_${dur.name}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Surface(
                onClick = {
                    onForceExternalSearch()
                    onDismiss()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .testTag("foryou_force_external_btn"),
                shape = RoundedCornerShape(24.dp),
                color = if (isUsingExternal) pillPalette.selectedOptionContainer else pillPalette.inactiveContainer,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isUsingExternal) pillPalette.activeBorder else pillPalette.inactiveBorder
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = null,
                        tint = pillPalette.inactiveIconTint,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Forçar busca fora do LydraCast",
                            fontWeight = FontWeight.Bold,
                            color = CleanTextPrimary,
                            fontSize = 14.sp,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.basicMarquee()
                        )
                        Text(
                            text = "Pesquisar diretórios globais e Apple Podcasts independentemente do acervo local.",
                            style = MaterialTheme.typography.bodySmall,
                            color = CleanTextSecondary,
                            fontSize = 11.sp,
                            maxLines = 2
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                onClick = {
                    onDismiss()
                    onOpenMutedShows()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("foryou_muted_shows_btn"),
                shape = RoundedCornerShape(16.dp),
                color = pillPalette.inactiveContainer,
                border = BorderStroke(1.dp, pillPalette.inactiveBorder)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VisibilityOff,
                        contentDescription = null,
                        tint = pillPalette.inactiveIconTint,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (mutedCount > 0) "Canais ocultos ($mutedCount)" else "Canais ocultos",
                        fontWeight = FontWeight.SemiBold,
                        color = CleanTextPrimary,
                        fontSize = 13.5.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Gerir",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = pillPalette.inactiveIconTint
                    )
                }
            }
        }
    }
}
