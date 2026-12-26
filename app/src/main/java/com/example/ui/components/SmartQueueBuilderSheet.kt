package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.api.SmartQueuePlanResult
import com.example.data.database.PodcastEpisode
import com.example.ui.theme.*

private val quickQueuePresets = listOf(
    "25 min de ciência em português",
    "20 min de notícias de hoje",
    "45 min de história e tecnologia",
    "Episódios curtos para viagem"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SmartQueueBuilderSheet(
    plan: SmartQueuePlanResult?,
    previewEpisodes: List<PodcastEpisode>,
    isLoading: Boolean,
    onGeneratePlan: (String) -> Unit,
    onApplyToQueue: (replaceExisting: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var prompt by remember { mutableStateOf("") }
    var replaceExisting by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = CleanSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.82f)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = IndustrialAI)
                    Column {
                        Text("Construtor de Fila IA", fontSize = 18.sp, fontWeight = FontWeight.Black, color = CleanTextPrimary)
                        Text("Descreve a duração, idioma ou tema pretendido", fontSize = 12.sp, color = CleanTextSecondary)
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar", tint = CleanTextSecondary)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                quickQueuePresets.forEach { preset ->
                    SuggestionChip(
                        onClick = {
                            prompt = preset
                            onGeneratePlan(preset)
                        },
                        enabled = !isLoading,
                        label = { Text(preset, fontSize = 11.sp) }
                    )
                }
            }

            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("smart_queue_prompt_input"),
                placeholder = { Text("Ex: 30 min de tecnologia em português...") },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = !replaceExisting,
                    onClick = { replaceExisting = false },
                    label = { Text("Inserir a seguir", fontSize = 12.sp) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
                FilterChip(
                    selected = replaceExisting,
                    onClick = { replaceExisting = true },
                    label = { Text("Substituir fila", fontSize = 12.sp) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }

            Button(
                onClick = { onGeneratePlan(prompt.ifBlank { "30 min de destaques recentes" }) },
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("smart_queue_generate_button"),
                colors = ButtonDefaults.buttonColors(containerColor = IndustrialAI),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("A montar fila inteligente...", fontWeight = FontWeight.Bold, color = Color.White)
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Gerar Sugestão de Fila", fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            if (plan != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CleanBackground,
                    border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(plan.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = CleanTextPrimary)
                        Text(plan.reasoning, fontSize = 12.sp, color = CleanTextSecondary)
                    }
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(previewEpisodes.distinctBy { it.id }, key = { it.id }) { ep ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = CleanBackground,
                        border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.16f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AsyncImage(
                                model = ep.creatorAvatar,
                                contentDescription = ep.title,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ep.title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = CleanTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${ep.creatorName} · ${ep.fullDuration}", fontSize = 11.sp, color = CleanTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            if (previewEpisodes.isNotEmpty()) {
                Button(
                    onClick = {
                        onApplyToQueue(replaceExisting)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("smart_queue_apply_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = IndustrialPlay),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text("Aplicar ${previewEpisodes.size} episódios à fila", fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}

@Composable
fun SmartQueueBuilderHost(
    viewModel: com.example.ui.viewmodel.CastViewModel,
    visible: Boolean,
    onDismiss: () -> Unit
) {
    if (!visible) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val plan by viewModel.smartQueuePlan.collectAsState()
    val preview by viewModel.smartQueuePreviewEpisodes.collectAsState()
    val isLoading by viewModel.isBuildingSmartQueue.collectAsState()

    SmartQueueBuilderSheet(
        plan = plan,
        previewEpisodes = preview,
        isLoading = isLoading,
        onGeneratePlan = { prompt -> viewModel.generateSmartQueuePreview(prompt) },
        onApplyToQueue = { replace ->
            val added = viewModel.applySmartQueuePreview(replace)
            android.widget.Toast.makeText(context, "$added episódios adicionados à fila", android.widget.Toast.LENGTH_SHORT).show()
            viewModel.clearSmartQueuePreview()
        },
        onDismiss = onDismiss
    )
}
