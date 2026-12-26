package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.api.AppleIdAndUrlHelper
import com.example.data.api.NavigationStagingCache
import com.example.data.database.PodcastEpisode
import com.example.ui.components.MagicMixAssistantTab
import com.example.ui.components.MagicMixCreatedResultCard
import com.example.ui.components.MagicMixPromptSuggestionCards
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanPurpleContainer
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialAI
import com.example.ui.theme.IndustrialPlay
import com.example.ui.viewmodel.CastViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MagicMixAiHubSheet(
    viewModel: CastViewModel,
    librarySummaryHint: String,
    isLocalModeOnly: Boolean = false,
    onOpenConfigDialog: () -> Unit,
    onNavigateToChannelDetails: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val credentialStatus by viewModel.aiCredentialStatus.collectAsStateWithLifecycle()
    val isCreatingMix by viewModel.isCreatingMagicMix.collectAsStateWithLifecycle()
    val lastCreatedMix by viewModel.lastCreatedMagicMix.collectAsStateWithLifecycle()
    val assistantState by viewModel.aiAssistantState.collectAsStateWithLifecycle()
    val waitingListIds by viewModel.waitingListIds.collectAsStateWithLifecycle()
    val dynamicCards by viewModel.dynamicMagicMixCards.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.refreshMagicMixSuggestions()
    }

    val effectiveAiActive = credentialStatus.isAnyAiAvailable && !isLocalModeOnly
    var selectedTab by remember(effectiveAiActive) { mutableIntStateOf(0) }
    var mixPrompt by remember { mutableStateOf("") }
    var mixStatusMessage by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var assistantQuery by remember { mutableStateOf("") }
    var savedAssistantTitle by remember { mutableStateOf<String?>(null) }
    var savedAssistantEpisodes by remember { mutableStateOf<List<PodcastEpisode>?>(null) }

    val handleDismiss = {
        viewModel.clearLastCreatedMagicMix()
        onDismiss()
    }

    val runMixCreation: (String) -> Unit = { targetPrompt ->
        mixStatusMessage = null
        viewModel.clearLastCreatedMagicMix()
        if (effectiveAiActive) {
            viewModel.createMagicMix(
                prompt = targetPrompt,
                onMissingCredential = onOpenConfigDialog,
                onCompleted = { ok, msg ->
                    mixStatusMessage = ok to msg
                    if (ok) mixPrompt = ""
                }
            )
        } else {
            viewModel.createLocalMagicMix(
                prompt = targetPrompt,
                onCompleted = { ok, msg ->
                    mixStatusMessage = ok to msg
                    if (ok) mixPrompt = ""
                }
            )
        }
    }

    Dialog(
        onDismissRequest = handleDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(onBack = handleDismiss)
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .background(CleanBackground),
            containerColor = CleanBackground,
            contentWindowInsets = WindowInsets(0.dp),
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(CleanSurface)
                        .statusBarsPadding()
                ) {
                    TopAppBar(
                        navigationIcon = {
                            IconButton(
                                onClick = handleDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("magic_mix_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Voltar",
                                    tint = CleanTextPrimary
                                )
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = IndustrialAI,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column {
                                    Text(
                                        text = "Magic Mix",
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CleanTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.testTag("magic_mix_fullscreen_title")
                                    )
                                    Text(
                                        text = if (effectiveAiActive) credentialStatus.effectiveModeLabel else "Apple Podcasts · Local",
                                        fontSize = 11.sp,
                                        color = if (effectiveAiActive) IndustrialPlay else CleanTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = onOpenConfigDialog,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("magic_mix_ai_config_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Configurar IA",
                                    tint = CleanPrimary
                                )
                            }
                        },
                        windowInsets = WindowInsets(0.dp),
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = CleanSurface
                        )
                    )
                    HorizontalDivider(color = CleanOutline.copy(alpha = 0.14f))
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .navigationBarsPadding(),
                contentAlignment = Alignment.TopCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {

            if (!effectiveAiActive) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CleanPurpleContainer,
                    border = BorderStroke(1.dp, IndustrialAI.copy(alpha = 0.35f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Quer usar Gemini IA gratuitamente?",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = CleanTextPrimary
                        )
                        Text(
                            text = "Escolha uma sugestão abaixo ou ative a curadoria Gemini + Assistente IA com a sua chave gratuita.",
                            fontSize = 12.sp,
                            color = CleanTextSecondary
                        )
                        OutlinedButton(
                            onClick = onOpenConfigDialog,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("magic_mix_setup_cta_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp), tint = IndustrialAI)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Ativar IA com chave gratuita", fontWeight = FontWeight.Bold, color = CleanTextPrimary)
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        label = { Text("Criar Mix (IA)", fontWeight = FontWeight.SemiBold) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("magic_mix_tab_playlist"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = IndustrialAI.copy(alpha = 0.16f),
                            selectedLabelColor = IndustrialAI
                        )
                    )
                    FilterChip(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        label = { Text("Assistente IA", fontWeight = FontWeight.SemiBold) },
                        leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("magic_mix_tab_assistant"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CleanPrimary.copy(alpha = 0.16f),
                            selectedLabelColor = CleanPrimary
                        )
                    )
                }
            }

            if (selectedTab == 0 || !effectiveAiActive) {
                Text(
                    text = if (effectiveAiActive) {
                        "Toque num cartão de sugestão para criar logo o mix ou descreva o tema e idioma que procura."
                    } else {
                        "Toque num cartão abaixo ou indique um tema para montar uma playlist do Apple Podcasts:"
                    },
                    fontSize = 13.sp,
                    color = CleanTextSecondary
                )

                MagicMixPromptSuggestionCards(
                    sectionTitle = "Para si • deslize para explorar",
                    cards = dynamicCards,
                    enabled = !isCreatingMix,
                    onCardClick = { card ->
                        mixPrompt = card.prompt
                        runMixCreation(card.prompt)
                    }
                )

                OutlinedTextField(
                    value = mixPrompt,
                    onValueChange = { mixPrompt = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("magic_mix_prompt_input"),
                    label = { Text("Tema, idioma ou estilo personalizado (opcional)") },
                    placeholder = { Text("Ex: Aprender francês a cozinhar, Ciência...") },
                    minLines = 2,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp)
                )

                mixStatusMessage?.let { (isSuccess, msg) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSuccess) IndustrialPlay.copy(alpha = 0.14f) else CleanLiveRed.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = msg,
                            modifier = Modifier.padding(10.dp),
                            fontSize = 12.sp,
                            color = if (isSuccess) IndustrialPlay else CleanLiveRed
                        )
                    }
                }

                Button(
                    onClick = { runMixCreation(mixPrompt) },
                    enabled = !isCreatingMix,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("magic_mix_generate_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = IndustrialAI),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (isCreatingMix) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("A pesquisar Apple Podcasts...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (effectiveAiActive) "Gerar Magic Mix com IA" else "Gerar Magic Mix (Apple)",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                lastCreatedMix?.let { summary ->
                    MagicMixCreatedResultCard(
                        summary = summary,
                        waitingListIds = waitingListIds,
                        onPlayMix = {
                            viewModel.playPlaylist(summary.episodes)
                            handleDismiss()
                        },
                        onPlayEpisode = { ep ->
                            NavigationStagingCache.stageEpisode(ep)
                            viewModel.playEpisode(ep)
                        },
                        onAddToQueue = { ep -> viewModel.addToWaitingList(ep) },
                        onOpenChannel = { ch ->
                            NavigationStagingCache.stageChannel(ch)
                            val target = AppleIdAndUrlHelper.resolveChannelNavTarget(
                                feedUrl = ch.feedUrl,
                                channelId = ch.channelId,
                                creatorName = ch.title
                            )
                            if (target.isNotBlank()) {
                                handleDismiss()
                                onNavigateToChannelDetails(target)
                            }
                        }
                    )
                }
            } else {
                MagicMixAssistantTab(
                    assistantQuery = assistantQuery,
                    onAssistantQueryChange = { assistantQuery = it },
                    assistantState = assistantState,
                    isCredentialConfigured = credentialStatus.isAnyAiAvailable,
                    waitingListIds = waitingListIds,
                    suggestionCards = dynamicCards,
                    savedPlaylistTitle = savedAssistantTitle,
                    savedPlaylistEpisodes = savedAssistantEpisodes,
                    onAskQuestion = { query ->
                        savedAssistantTitle = null
                        savedAssistantEpisodes = null
                        viewModel.askMagicMixAssistant(query, librarySummaryHint)
                    },
                    onSavePlaylist = { title, prompt, episodes, shows ->
                        viewModel.saveCuratedMagicMix(
                            title = title,
                            prompt = prompt,
                            episodes = episodes,
                            suggestedShows = shows,
                            usedAi = true,
                            onCompleted = { ok, msg ->
                                mixStatusMessage = ok to msg
                                if (ok) {
                                    savedAssistantTitle = title
                                    savedAssistantEpisodes = episodes
                                }
                            }
                        )
                    },
                    onPlaySavedPlaylist = { episodes ->
                        viewModel.playPlaylist(episodes)
                        handleDismiss()
                    },
                    onOpenChannel = { ch ->
                        NavigationStagingCache.stageChannel(ch)
                        val target = AppleIdAndUrlHelper.resolveChannelNavTarget(
                            feedUrl = ch.feedUrl,
                            channelId = ch.channelId,
                            creatorName = ch.title
                        )
                        if (target.isNotBlank()) {
                            handleDismiss()
                            onNavigateToChannelDetails(target)
                        }
                    },
                    onPlayEpisode = { ep ->
                        NavigationStagingCache.stageEpisode(ep)
                        viewModel.playEpisode(ep)
                    },
                    onAddToQueue = { ep -> viewModel.addToWaitingList(ep) },
                    onOpenConfigDialog = onOpenConfigDialog
                )
            }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}
