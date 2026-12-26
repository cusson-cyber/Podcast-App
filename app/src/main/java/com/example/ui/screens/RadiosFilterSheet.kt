package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun RadiosFilterSheet(
    regions: List<String>,
    categories: List<String>,
    selectedRegion: String?,
    selectedCategory: String?,
    resultCount: Int,
    onSelectRegion: (String?) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = CleanSurface,
        contentColor = CleanTextPrimary,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 6.dp)
                    .width(36.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(CleanOutline.copy(alpha = 0.35f))
            )
        }
    ) {
        RadiosFilterSheetContent(
            regions = regions,
            categories = categories,
            selectedRegion = selectedRegion,
            selectedCategory = selectedCategory,
            resultCount = resultCount,
            onSelectRegion = onSelectRegion,
            onSelectCategory = onSelectCategory,
            onClearAll = onClearAll,
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RadiosFilterSheetContent(
    regions: List<String>,
    categories: List<String>,
    selectedRegion: String?,
    selectedCategory: String?,
    resultCount: Int,
    onSelectRegion: (String?) -> Unit,
    onSelectCategory: (String?) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val activeCount = (if (selectedRegion != null) 1 else 0) + (if (selectedCategory != null) 1 else 0)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .testTag("radios_filter_sheet"),
        verticalArrangement = Arrangement.spacedBy(18.dp)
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
                Text(
                    text = "País e Categoria",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Black,
                    color = CleanTextPrimary
                )
                if (activeCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = CleanPrimary.copy(alpha = 0.14f),
                        border = BorderStroke(0.5.dp, CleanPrimary.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = "$activeCount",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = CleanPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            TextButton(
                onClick = onClearAll,
                enabled = activeCount > 0,
                modifier = Modifier.heightIn(min = 48.dp).testTag("radios_filter_clear_button")
            ) {
                Text(
                    text = "Limpar filtros",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (activeCount > 0) CleanPrimary else CleanTextSecondary.copy(alpha = 0.45f)
                )
            }
        }

        HorizontalDivider(thickness = 0.5.dp, color = CleanOutline.copy(alpha = 0.2f))

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "PAÍS / REGIÃO",
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp,
                color = CleanTextSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MinimalFilterOptionChip(
                    label = "Todos",
                    selected = selectedRegion == null,
                    onClick = { onSelectRegion(null) },
                    testTag = "filter_region_all"
                )
                regions.forEach { region ->
                    MinimalFilterOptionChip(
                        label = region,
                        selected = selectedRegion == region,
                        onClick = { onSelectRegion(if (selectedRegion == region) null else region) },
                        testTag = "filter_region_$region"
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "CATEGORIA",
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp,
                color = CleanTextSecondary
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MinimalFilterOptionChip(
                    label = "Todas",
                    selected = selectedCategory == null,
                    onClick = { onSelectCategory(null) },
                    testTag = "filter_category_all"
                )
                categories.forEach { category ->
                    MinimalFilterOptionChip(
                        label = category,
                        selected = selectedCategory == category,
                        onClick = { onSelectCategory(if (selectedCategory == category) null else category) },
                        testTag = "filter_category_$category"
                    )
                }
            }
        }

        Button(
            onClick = onDismiss,
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 10.dp)
                .heightIn(min = 48.dp)
                .testTag("radios_filter_apply_button")
        ) {
            Text(
                text = "Ver $resultCount estações",
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
    }
}

@Composable
private fun MinimalFilterOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) CleanPrimary else CleanBackground,
        border = BorderStroke(
            width = if (selected) 1.dp else 0.5.dp,
            color = if (selected) CleanPrimary else CleanOutline.copy(alpha = 0.25f)
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(testTag)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else CleanTextPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
        )
    }
}
