package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel
import com.example.data.database.PodcastEpisode
import androidx.compose.foundation.pager.*
import com.example.ui.screens.podcast.components.CreatorPodcastProfileDialog
import com.example.ui.screens.podcast.components.SummaryOverlay

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FeedScreen(
    viewModel: CastViewModel,
    onListenFull: (String) -> Unit
) {
    val feedCuts by viewModel.feedEpisodes.collectAsStateWithLifecycle()
    val activeEpisode by com.example.data.FeedPlaybackManager.activeEpisode.collectAsStateWithLifecycle()
    val isPlaying by com.example.data.FeedPlaybackManager.isPlaying.collectAsStateWithLifecycle()
    val playbackProgress by com.example.data.FeedPlaybackManager.playbackProgress.collectAsStateWithLifecycle()
    val isLoadingAudio by com.example.data.FeedPlaybackManager.isLoadingAudio.collectAsStateWithLifecycle()
    
    val isSummarizing by viewModel.isSummarizing.collectAsStateWithLifecycle()
    val userStats by viewModel.userStats.collectAsStateWithLifecycle(initialValue = null)
    val selectedTopics by viewModel.selectedTopics.collectAsStateWithLifecycle()
    val selectedLanguages by viewModel.selectedLanguages.collectAsStateWithLifecycle()

    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    var isSearchExpanded by remember { mutableStateOf(false) }
    var showAllTopicsSheet by remember { mutableStateOf(false) }

    var showSummaryDialog by remember { mutableStateOf<PodcastEpisode?>(null) }
    var selectedCreatorProfile by remember { mutableStateOf<PodcastEpisode?>(null) }
    val context = LocalContext.current

    val pagerState = rememberPagerState(pageCount = { if (feedCuts.isEmpty()) 1 else feedCuts.size })
    var isUserScrolled by remember { mutableStateOf(false) }

    LaunchedEffect(pagerState.isScrollInProgress) {
        if (pagerState.isScrollInProgress) {
            isUserScrolled = true
        }
    }

    // Auto-play active episode when vertical page shifts, keeping it non-blocking
    LaunchedEffect(pagerState.currentPage) {
        if (feedCuts.isNotEmpty()) {
            if (pagerState.currentPage < feedCuts.size) {
                val ep = feedCuts[pagerState.currentPage]
                // Only trigger if we aren't already playing this episode
                if (com.example.data.FeedPlaybackManager.activeEpisode.value?.id != ep.id) {
                    com.example.data.FeedPlaybackManager.playEpisode(context, ep)
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (feedCuts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 110.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    CircularProgressIndicator(color = CleanPrimary)
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Nenhum podcast encontrado...",
                        color = CleanTextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Escolha outro tópico de interesse acima ou limpe os filtros.",
                        color = CleanTextSecondary,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    if (searchQuery.isNotBlank()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(onClick = { viewModel.updateSearchQuery("") }) {
                            Text("Limpar busca", color = CleanPrimary, fontWeight = FontWeight.Bold)
                        }
                    } else if (selectedTopics.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(onClick = { viewModel.clearTopicPreferences() }) {
                            Text("Limpar filtros de tópico", color = CleanPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            VerticalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val episode = feedCuts[page]
                val isThisActive = activeEpisode?.id == episode.id

                FeedPageItem(
                    episode = episode,
                    isCurrentlyPlaying = isThisActive && isPlaying,
                    progress = if (isThisActive) playbackProgress else 0f,
                    isLoading = isThisActive && isLoadingAudio,
                    selectedLanguages = selectedLanguages,
                    onToggleLanguage = { viewModel.toggleLanguagePreference(it) },
                    onPlayPauseToggle = {
                        if (isThisActive) {
                            com.example.data.FeedPlaybackManager.togglePlayPause()
                        } else {
                            com.example.data.FeedPlaybackManager.playEpisode(context, episode)
                        }
                    },
                    onLikeClick = { viewModel.toggleLike(episode.id) },
                    onShareClick = {
                        Toast.makeText(context, "Link do podcast copiado! Compartilhe onde quiser.", Toast.LENGTH_SHORT).show()
                    },
                    onSummaryClick = {
                        if (episode.summaryText == null) {
                            viewModel.generateSummary(episode)
                        }
                        showSummaryDialog = episode
                    },
                    onSaveClick = {
                        viewModel.toggleSaveOffline(episode.id)
                        val msg = if (episode.isSavedForOffline) "Removido dos favoritos!" else "Salvo na sua biblioteca de favoritos!"
                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    },
                    onListenFullClick = {
                        viewModel.playEpisode(episode, forceFull = true)
                        onListenFull(episode.id)
                    },
                    onSkipForward10s = { viewModel.skipForward10s() },
                    onSkipBackward10s = { viewModel.skipBackward10s() },
                    onRemoveClick = {
                        viewModel.deleteEpisode(episode)
                        Toast.makeText(context, "Conteúdo removido e não será recomendado.", Toast.LENGTH_SHORT).show()
                    },
                    onCreatorClick = { ep ->
                        selectedCreatorProfile = ep
                    },
                    onSeek = { progress -> viewModel.seekTo(progress) },
                    onPlayToPlayer = { viewModel.transferPlaybackFromFeed(episode) }
                )
            }
        }
        
        // Floating Top Search Bar Overlay & Topic filtering Row (highly compact and responsive)
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 2.dp)
        ) {
            if (!isSearchExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        // 1. Scrollable topics row in Feed tab
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            item {
                                val isSelected = selectedTopics.isEmpty()
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { viewModel.clearTopicPreferences() },
                                    label = { Text("Todos", fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CleanPrimary,
                                        selectedLabelColor = Color.White,
                                        containerColor = CleanSurface.copy(alpha = 0.9f),
                                        labelColor = CleanTextPrimary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = CleanOutline.copy(alpha = 0.15f),
                                        selectedBorderColor = CleanPrimary
                                    )
                                )
                            }
                            val quickTopics = listOf(
                                "Notícias", "Negócios", "Saúde", "Produtividade", "Tecnologia", 
                                "Ciência", "Educação", "Filosofia", "Engenharia", "Programação", 
                                "Sexualidade", "Leitura", "Política"
                            )
                            items(quickTopics) { topic ->
                                val isSelected = selectedTopics.contains(topic)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        viewModel.toggleTopicPreference(topic)
                                    },
                                    label = { Text(topic, fontWeight = FontWeight.Bold, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CleanPrimary,
                                        selectedLabelColor = Color.White,
                                        containerColor = CleanSurface.copy(alpha = 0.9f),
                                        labelColor = CleanTextPrimary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = CleanOutline.copy(alpha = 0.15f),
                                        selectedBorderColor = CleanPrimary
                                    )
                                )
                            }
                            item {
                                FilterChip(
                                    selected = false,
                                    onClick = { showAllTopicsSheet = true },
                                    label = { Text("Mais ⚙️", fontWeight = FontWeight.Black, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        containerColor = CleanSurface.copy(alpha = 0.9f),
                                        labelColor = CleanPrimary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = false,
                                        borderColor = CleanPrimary.copy(alpha = 0.4f),
                                        selectedBorderColor = CleanPrimary
                                    )
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { isSearchExpanded = true },
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(CleanSurface.copy(alpha = 0.85f))
                            .border(BorderStroke(1.dp, CleanOutline.copy(0.12f)), CircleShape)
                            .testTag("collapsed_search_bar")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = "Abrir pesquisa",
                            tint = CleanPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                // Expanded Full Search Card with Link Actions
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expanded_search_bar"),
                    colors = CardDefaults.cardColors(containerColor = CleanSurface),
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, CleanOutline.copy(0.3f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "Active search",
                                tint = CleanPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Pesquisa Real",
                                color = CleanTextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { isSearchExpanded = false },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Close search",
                                    tint = CleanTextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { viewModel.updateSearchQuery(it) },
                            placeholder = { Text("Palavra-chave, link RSS ou link YouTube...", fontSize = 13.sp) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_text_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = CleanPrimary,
                                unfocusedBorderColor = CleanOutline.copy(0.4f),
                                focusedContainerColor = CleanBackground,
                                unfocusedContainerColor = CleanBackground
                            ),
                            shape = RoundedCornerShape(12.dp),
                            trailingIcon = {
                                if (searchQuery.isNotBlank()) {
                                    IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                        Icon(Icons.Filled.Clear, contentDescription = "Clear text", tint = CleanTextSecondary)
                                    }
                                }
                            }
                        )

                        // Contextual Quick Actions for link imports (RSS / YouTube)
                        val queryTrimmed = searchQuery.trim()
                        val isYoutubeLink = queryTrimmed.contains("youtube.com", ignoreCase = true) || 
                                            queryTrimmed.contains("youtu.be", ignoreCase = true) ||
                                            (queryTrimmed.length in 11..12 && !queryTrimmed.contains("/") && queryTrimmed.isNotBlank() && queryTrimmed.none { it.isWhitespace() })
                        val isRssLink = queryTrimmed.startsWith("http", ignoreCase = true) && !isYoutubeLink

                        if (isYoutubeLink) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    viewModel.addAndPlayYoutubeVideo(queryTrimmed, context)
                                    isSearchExpanded = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDE3737)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Import YT", tint = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Importar & Tocar no YouTube", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        } else if (isRssLink) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    viewModel.addAndPlayRssFeed(queryTrimmed, context)
                                    isSearchExpanded = false
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.RssFeed, contentDescription = "Import RSS", tint = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Importar & Tocar Canal RSS", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }

                        if (searchQuery.isNotBlank() && !isYoutubeLink && !isRssLink) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Filtrando por: \"$searchQuery\"",
                                color = CleanPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(start = 4.dp)
                            )
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Insira um termo de busca, ou cole uma URL do YouTube ou canal RSS completo para iniciar a reprodução em tempo real!",
                                color = CleanTextSecondary,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Summary Dialog
        if (showSummaryDialog != null) {
            val activeSummEpisode = feedCuts.find { it.id == showSummaryDialog!!.id } ?: showSummaryDialog!!
            SummaryOverlay(
                episode = activeSummEpisode,
                isSummarizing = isSummarizing == activeSummEpisode.id,
                onDismiss = { showSummaryDialog = null },
                onSaveOffline = {
                    viewModel.toggleSaveOffline(activeSummEpisode.id)
                    Toast.makeText(context, "Resumo e episódio salvos offline para estudo contínuo!", Toast.LENGTH_SHORT).show()
                },
                onGenerateSummary = {
                    viewModel.generateSummary(activeSummEpisode)
                }
            )
        }

        // Expanded Topics Bottom Sheet
        if (showAllTopicsSheet) {
            ModalBottomSheet(
                onDismissRequest = { showAllTopicsSheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = CleanSurface,
                scrimColor = Color.Black.copy(alpha = 0.5f)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Tópicos & Categorias",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Black,
                                color = CleanTextPrimary
                            )
                            Text(
                                text = "Selecione um ou vários tópicos para personalizar seu feed",
                                fontSize = 12.sp,
                                color = CleanTextSecondary
                            )
                        }
                        if (selectedTopics.isNotEmpty()) {
                            TextButton(onClick = { viewModel.clearTopicPreferences() }) {
                                Text("Limpar Tudo", color = CleanPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    val taxonomy = listOf(
                        "🔬 CIÊNCIAS FUNDAMENTAIS E TECNOLOGIA" to listOf("Astronomia", "Biotecnologia", "Física", "Matemática", "Neurociência", "Química"),
                        "💻 TECNOLOGIA E INOVAÇÃO" to listOf("Big Data", "Blockchain", "Cibersegurança", "Computação", "Inteligência Artificial", "Internet das Coisas", "Programação", "Realidade Virtual", "Robótica", "Tecnologia Quântica"),
                        "🛠️ ENGENHARIA E CONSTRUÇÃO" to listOf("Construção", "Electricidade", "Engenharia"),
                        "🌍 GEOPOLÍTICA" to listOf("África", "Américas", "Ásia", "Geopolítica", "Médio Oriente", "Mundo"),
                        "📜 HUMANIDADES E CIÊNCIAS SOCIAIS" to listOf("Antropologia", "Arqueologia", "Demografia", "Filosofia", "Filosofia Política", "História", "Linguística", "Mitologia", "Psicologia", "Sociologia"),
                        "🎨 CULTURA, ARTE E ENTRETENIMENTO" to listOf("Cinema", "Design", "Fotografia", "Gastronomia", "Literatura", "Moda", "Música", "Pintura", "Séries", "Teatro"),
                        "🎶 MÚSICA E EXPRESSÃO ARTÍSTICA" to listOf("Canto", "Coral", "Música", "Pregação"),
                        "🏛️ RELIGIÃO E ESPIRITUALIDADE" to listOf("Cristianismo", "Espiritualidade", "Pregação", "Religião", "Teologia"),
                        "🧘 SAÚDE E BEM‑ESTAR" to listOf("Alimentação", "Exercício", "Mente", "Psicologia", "Saúde"),
                        "📊 NEGÓCIOS, FINANÇAS E ECONOMIA" to listOf("Economia", "Empreendedorismo", "Finanças", "Gestão", "Marketing", "Negócios"),
                        "⚖️ DIREITO E JUSTIÇA" to listOf("Direito", "Justiça", "Legislação"),
                        "🌿 AMBIENTE, NATUREZA E SOSTENIBILIDADE" to listOf("Ecologia", "Meio Ambiente", "Sustentabilidade"),
                        "💡 EDUCAÇÃO, CIÊNCIA E DESENVOLVIMENTO" to listOf("Educação", "Ensino", "Pesquisa"),
                        "🚀 FUTURO, TENDÊNCIAS E INOVAÇÃO" to listOf("Futurismo", "Inovação", "Tendências"),
                        "🗞️ NOTÍCIAS, ATUALIDADES E MÍDIA" to listOf("Análise", "Mídia", "Notícias", "Reportagem"),
                        "🏙️ SOCIEDADE, CULTURA E ESTILO DE VIDA" to listOf("Sociedade", "Estilo de Vida", "Cultura Pop"),
                        "❤️ RELAÇÕES E AFETOS" to listOf("Afetos", "Amizade", "Família", "Relacionamentos", "Sexualidade"),
                        "🏅 DESPORTO E ATIVIDADE FÍSICA" to listOf("Corrida", "Desporto", "Futebol", "Treino"),
                        "⛽ INDÚSTRIA, ENERGIA E INFRAESTRUTURA" to listOf("Energia", "Indústria", "Infraestrutura"),
                        "👨‍👩‍👧‍👦 FAMÍLIA, INFÂNCIA E PARENTALIDADE" to listOf("Família", "Maternidade", "Paternidade", "Parentalidade")
                    )

                    val taxonomyList = remember(taxonomy) { taxonomy.toList() }
                    val listState = rememberSaveable(saver = LazyListState.Saver) { LazyListState() }
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 480.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(items = taxonomyList, key = { it.first }) { (categoryName, topicsList) ->
                            Column {
                                Text(
                                    text = categoryName,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Black,
                                    color = CleanPrimary,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    topicsList.forEach { topic ->
                                        val isSelected = selectedTopics.contains(topic)
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { viewModel.toggleTopicPreference(topic) },
                                            label = { Text(topic, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = CleanPrimary,
                                                selectedLabelColor = Color.White,
                                                containerColor = CleanBackground,
                                                labelColor = CleanTextPrimary
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = isSelected,
                                                borderColor = CleanOutline.copy(alpha = 0.2f),
                                                selectedBorderColor = CleanPrimary
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { showAllTopicsSheet = false },
                        colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Aplicar Filtros", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }
    }

    if (selectedCreatorProfile != null) {
        CreatorPodcastProfileDialog(
            creatorEpisode = selectedCreatorProfile!!,
            viewModel = viewModel,
            onDismiss = { selectedCreatorProfile = null },
            onPlayEpisode = { ep -> viewModel.playEpisode(ep) },
            onListenFull = { epId -> onListenFull(epId) }
        )
    }
}
