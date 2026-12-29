package com.example.feature.discover.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.feature.discover.DiscoveryCategoryMode

@Composable
fun DiscoverTodosPopoverMenu(
    expanded: Boolean,
    activeMode: DiscoveryCategoryMode,
    selectedCategory: String,
    selectedCategoryKeys: Set<String>,
    onDismiss: () -> Unit,
    onSelectMixed: () -> Unit,
    onSelectExpanded: () -> Unit,
    onOpenMultiPicker: () -> Unit
) {
    val isMixedActive = selectedCategory == "Todos" && activeMode == DiscoveryCategoryMode.MIXED
    val isExpandedActive = activeMode == DiscoveryCategoryMode.EXPANDED
    val isMultiActive = activeMode == DiscoveryCategoryMode.MULTI && selectedCategoryKeys.isNotEmpty()

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("discover_todos_popover")
    ) {
        DropdownMenuItem(
            text = { Text("Todas as categorias (misto)") },
            leadingIcon = { Icon(Icons.Default.Shuffle, contentDescription = null) },
            trailingIcon = if (isMixedActive) {
                { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
            } else null,
            onClick = {
                onDismiss()
                onSelectMixed()
            },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("discover_todos_opt_mixed")
        )
        DropdownMenuItem(
            text = { Text("Ver todas (expandido)") },
            leadingIcon = { Icon(Icons.Default.GridView, contentDescription = null) },
            trailingIcon = if (isExpandedActive) {
                { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
            } else null,
            onClick = {
                onDismiss()
                onSelectExpanded()
            },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("discover_todos_opt_expanded")
        )
        DropdownMenuItem(
            text = {
                Text(
                    if (isMultiActive) "Selecionar categorias (${selectedCategoryKeys.size})"
                    else "Selecionar categorias"
                )
            },
            leadingIcon = { Icon(Icons.Default.Checklist, contentDescription = null) },
            trailingIcon = if (isMultiActive) {
                { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
            } else null,
            onClick = {
                onDismiss()
                onOpenMultiPicker()
            },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("discover_todos_opt_multi")
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverTodosBottomSheet(
    startInMultiSelect: Boolean,
    activeMode: DiscoveryCategoryMode,
    selectedCategory: String,
    selectedCategoryKeys: Set<String>,
    categoryOptions: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onSelectMixed: () -> Unit,
    onSelectExpanded: () -> Unit,
    onApplyMulti: (Set<String>) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var inMulti by remember(startInMultiSelect) { mutableStateOf(startInMultiSelect) }
    var draftKeys by remember(selectedCategoryKeys) { mutableStateOf(selectedCategoryKeys) }

    LaunchedEffect(startInMultiSelect) {
        inMulti = startInMultiSelect
    }

    val isMixedActive = selectedCategory == "Todos" && activeMode == DiscoveryCategoryMode.MIXED
    val isExpandedActive = activeMode == DiscoveryCategoryMode.EXPANDED
    val isMultiActive = activeMode == DiscoveryCategoryMode.MULTI && selectedCategoryKeys.isNotEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (inMulti && !startInMultiSelect) {
                    IconButton(
                        onClick = { inMulti = false },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                }
                Text(
                    text = if (inMulti) "Selecionar categorias" else "Todos",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            HorizontalDivider(modifier = Modifier.padding(bottom = 8.dp))

            if (!inMulti) {
                TodosOptionRow(
                    title = "Todas as categorias (misto)",
                    subtitle = "Intercala categorias na região ativa",
                    selected = isMixedActive,
                    icon = Icons.Default.Shuffle,
                    testTag = "discover_todos_opt_mixed",
                    onClick = {
                        onSelectMixed()
                        onDismiss()
                    }
                )
                TodosOptionRow(
                    title = "Ver todas (expandido)",
                    subtitle = "Grelha completa em vez das linhas horizontais",
                    selected = isExpandedActive,
                    icon = Icons.Default.GridView,
                    testTag = "discover_todos_opt_expanded",
                    onClick = {
                        onSelectExpanded()
                        onDismiss()
                    }
                )
                TodosOptionRow(
                    title = "Selecionar categorias",
                    subtitle = if (isMultiActive) "${selectedCategoryKeys.size} selecionada(s)" else "Filtrar várias categorias em conjunto",
                    selected = isMultiActive,
                    icon = Icons.Default.Checklist,
                    testTag = "discover_todos_opt_multi",
                    onClick = { inMulti = true }
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                ) {
                    items(categoryOptions, key = { it.first }) { (key, name) ->
                        val checked = draftKeys.contains(key)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    draftKeys = if (checked) draftKeys - key else draftKeys + key
                                }
                                .padding(horizontal = 4.dp)
                                .testTag("discover_todos_cat_$key"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    draftKeys = if (isChecked) draftKeys + key else draftKeys - key
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { draftKeys = emptySet() },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("discover_todos_multi_clear")
                    ) {
                        Text("Limpar")
                    }
                    Button(
                        onClick = {
                            onApplyMulti(draftKeys)
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("discover_todos_multi_apply")
                    ) {
                        Text(if (draftKeys.isNotEmpty()) "Aplicar (${draftKeys.size})" else "Aplicar")
                    }
                }
            }
        }
    }
}

@Composable
private fun TodosOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
