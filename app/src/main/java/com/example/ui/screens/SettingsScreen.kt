package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.DownloadForOffline
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.repository.DownloadManager
import com.example.ui.components.GeminiByokConfigDialog
import com.example.ui.components.StorageManagerSheet
import com.example.ui.components.rememberOpmlLaunchers
import com.example.ui.theme.AppTheme
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.viewmodel.CastViewModel
import com.google.firebase.auth.FirebaseAuth
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: CastViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = remember(context) {
        context.getSystemService(ClipboardManager::class.java)
    }

    val dataSaverEnabled by viewModel.dataSaverEnabled.collectAsStateWithLifecycle()
    val downloadWifiOnly by viewModel.downloadWifiOnly.collectAsStateWithLifecycle()
    val currentTheme by viewModel.userPrefs.themeFlow.collectAsStateWithLifecycle(initialValue = null)
    val userSessionState by viewModel.userSessionState.collectAsStateWithLifecycle()
    val skipIntroMs by viewModel.skipIntroMs.collectAsStateWithLifecycle()
    val skipOutroMs by viewModel.skipOutroMs.collectAsStateWithLifecycle()
    val storageStats by viewModel.downloadStorageStats.collectAsStateWithLifecycle()
    val autoDownloadSubscribed by viewModel.autoDownloadSubscribed.collectAsStateWithLifecycle()
    val maxDownloadsPerChannel by viewModel.maxDownloadsPerChannel.collectAsStateWithLifecycle()
    val autoDeleteCompleted by viewModel.autoDeleteCompletedDownloads.collectAsStateWithLifecycle()
    val isImportingOpml by viewModel.isImportingOpml.collectAsStateWithLifecycle()
    val isExportingOpml by viewModel.isExportingOpml.collectAsStateWithLifecycle()
    val (launchImportOpml, launchExportOpml) = rememberOpmlLaunchers(viewModel)

    val aiCredentialStatus by viewModel.aiCredentialStatus.collectAsStateWithLifecycle()
    var showThemeDialog by remember { mutableStateOf(false) }
    var showDownloadsDialog by remember { mutableStateOf(false) }
    var showVersionDialog by remember { mutableStateOf(false) }
    var showAiByokDialog by remember { mutableStateOf(false) }
    var isSyncingCloud by remember { mutableStateOf(false) }

    val firebaseAuth = remember { runCatching { FirebaseAuth.getInstance() }.getOrNull() }
    val authUser = remember { mutableStateOf(firebaseAuth?.currentUser) }
    DisposableEffect(firebaseAuth) {
        if (firebaseAuth == null) {
            onDispose {}
        } else {
            val listener = FirebaseAuth.AuthStateListener { state ->
                authUser.value = state.currentUser
            }
            firebaseAuth.addAuthStateListener(listener)
            onDispose { firebaseAuth.removeAuthStateListener(listener) }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshDownloadStorageStats()
    }

    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    val versionSummary = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})"

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Configurações", fontWeight = FontWeight.Bold, color = CleanTextPrimary) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", tint = CleanPrimary)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = CleanSurface)
            )
        },
        containerColor = CleanBackground
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            SettingsSection(title = "APARÊNCIA") {
                SettingsItem(
                    icon = Icons.Default.Palette,
                    title = "Tema do App",
                    subtitle = "${themeDisplayName(currentTheme)} · Toque para ver todos",
                    showChevron = true,
                    modifier = Modifier.testTag("settings_theme_item"),
                    onClick = { showThemeDialog = true }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeButton(AppTheme.SYSTEM, currentTheme == AppTheme.SYSTEM || currentTheme == null) {
                        viewModel.selectTheme(AppTheme.SYSTEM)
                    }
                    ThemeButton(AppTheme.LIGHT, currentTheme == AppTheme.LIGHT) {
                        viewModel.selectTheme(AppTheme.LIGHT)
                    }
                    ThemeButton(AppTheme.DARK, currentTheme == AppTheme.DARK) {
                        viewModel.selectTheme(AppTheme.DARK)
                    }
                }
            }

            SettingsSection(title = "DADOS E ARMAZENAMENTO") {
                SettingsToggleItem(
                    icon = Icons.Default.DataUsage,
                    title = "Economia de Dados",
                    subtitle = "Reduz o consumo ao evitar pré-reprodução e carregar imagens otimizadas.",
                    checked = dataSaverEnabled,
                    onCheckedChange = { viewModel.updateDataSaverEnabled(it) }
                )
                SettingsToggleItem(
                    icon = Icons.Default.Wifi,
                    title = "Download apenas via Wi-Fi",
                    subtitle = "Evita o download de episódios usando dados móveis.",
                    checked = downloadWifiOnly,
                    onCheckedChange = { viewModel.updateDownloadWifiOnly(it) }
                )
                SettingsToggleItem(
                    icon = Icons.Default.DownloadForOffline,
                    title = "Auto-Download de Subscritos",
                    subtitle = if (maxDownloadsPerChannel > 0) {
                        "Baixa novos episódios mantendo os últimos $maxDownloadsPerChannel por canal."
                    } else {
                        "Baixa novos episódios dos seus canais subscritos."
                    },
                    checked = autoDownloadSubscribed,
                    onCheckedChange = { viewModel.updateAutoDownloadSubscribed(it) }
                )
                SettingsToggleItem(
                    icon = Icons.Default.AutoDelete,
                    title = "Eliminar Downloads Concluídos",
                    subtitle = "Apaga automaticamente o ficheiro de áudio após concluir a reprodução.",
                    checked = autoDeleteCompleted,
                    onCheckedChange = { viewModel.updateAutoDeleteCompletedDownloads(it) }
                )
                val formattedSize = DownloadManager.formatStorageSize(storageStats.totalBytes)
                val retentionSummary = if (maxDownloadsPerChannel > 0) {
                    "Limite: $maxDownloadsPerChannel/canal"
                } else {
                    "Sem limite/canal"
                }
                val storageSubtitle = if (storageStats.episodeCount > 0 || storageStats.totalBytes > 0L) {
                    "${storageStats.episodeCount} episódio(s) · $formattedSize · $retentionSummary"
                } else {
                    "0 MB ocupados · $retentionSummary"
                }
                SettingsItem(
                    icon = Icons.Default.Storage,
                    title = "Gestor de Armazenamento & Auto-Download",
                    subtitle = storageSubtitle,
                    showChevron = true,
                    modifier = Modifier.testTag("settings_downloads_storage_item"),
                    onClick = {
                        viewModel.refreshDownloadStorageStats()
                        showDownloadsDialog = true
                    }
                )
            }

            SettingsSection(title = "REPRODUÇÃO") {
                SettingsToggleItem(
                    icon = Icons.Default.PlayCircle,
                    title = "Reprodução Automática",
                    subtitle = "Tocar o próximo episódio da fila automaticamente.",
                    checked = userSessionState.autoPlayNext,
                    onCheckedChange = { viewModel.updateAutoPlayNext(it) }
                )

                HorizontalDivider(
                    color = CleanOutline.copy(alpha = 0.12f),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )

                SkipDurationSelector(
                    icon = Icons.Default.FastForward,
                    title = "Saltar Introdução (Intro)",
                    subtitle = "Avança automaticamente o início de novos episódios.",
                    selectedMs = skipIntroMs,
                    testTagPrefix = "skip_intro",
                    onSelectMs = { viewModel.updateSkipIntroMs(it) }
                )

                HorizontalDivider(
                    color = CleanOutline.copy(alpha = 0.12f),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )

                SkipDurationSelector(
                    icon = Icons.Default.SkipNext,
                    title = "Saltar Encerramento (Outro)",
                    subtitle = "Termina ou avança automaticamente os segundos finais.",
                    selectedMs = skipOutroMs,
                    testTagPrefix = "skip_outro",
                    onSelectMs = { viewModel.updateSkipOutroMs(it) }
                )
            }

            SettingsSection(title = "INTELIGÊNCIA ARTIFICIAL (BYOK)") {
                SettingsItem(
                    icon = Icons.Default.AutoAwesome,
                    title = "Chave API Gemini Pessoal",
                    subtitle = aiCredentialStatus.activeModeLabel,
                    showChevron = true,
                    modifier = Modifier.testTag("settings_ai_byok_item"),
                    onClick = { showAiByokDialog = true }
                )
            }

            SettingsSection(title = "BIBLIOTECA E BACKUP OPML") {
                SettingsItem(
                    icon = Icons.Default.FileUpload,
                    title = "Importar Assinaturas (.opml)",
                    subtitle = if (isImportingOpml) "A importar feeds OPML..." else "Traga os seus podcasts de outras apps via ficheiro .opml",
                    showChevron = !isImportingOpml,
                    trailingContent = if (isImportingOpml) {
                        {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = CleanPrimary
                            )
                        }
                    } else null,
                    modifier = Modifier.testTag("settings_import_opml_item"),
                    onClick = { if (!isImportingOpml) launchImportOpml() }
                )
                SettingsItem(
                    icon = Icons.Default.FileDownload,
                    title = "Exportar Assinaturas (.opml)",
                    subtitle = if (isExportingOpml) "A gerar ficheiro OPML..." else "Guarde todas as suas subscrições num ficheiro .opml portátil",
                    showChevron = !isExportingOpml,
                    trailingContent = if (isExportingOpml) {
                        {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = CleanPrimary
                            )
                        }
                    } else null,
                    modifier = Modifier.testTag("settings_export_opml_item"),
                    onClick = { if (!isExportingOpml) launchExportOpml() }
                )
            }

            SettingsStudyExportSection()

            SettingsSection(title = "SOBRE E SINCRONIZAÇÃO") {
                val signedInEmail = authUser.value?.email
                val syncSubtitle = when {
                    isSyncingCloud -> "A sincronizar dados com a nuvem..."
                    !signedInEmail.isNullOrBlank() -> "Ligado a $signedInEmail · Toque para sincronizar agora"
                    else -> "Sem sessão iniciada · Inicie sessão na aba Perfil para sincronizar"
                }
                SettingsItem(
                    icon = Icons.Default.CloudSync,
                    title = "Sincronização em Nuvem",
                    subtitle = syncSubtitle,
                    showChevron = false,
                    trailingContent = {
                        if (isSyncingCloud) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = CleanPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = "Sincronizar agora",
                                tint = CleanPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    modifier = Modifier.testTag("settings_cloud_sync_item"),
                    onClick = {
                        if (isSyncingCloud) return@SettingsItem
                        if (authUser.value == null) {
                            Toast.makeText(
                                context,
                                "Inicie sessão com Google na aba Perfil para ativar o LydraCast Sync.",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            isSyncingCloud = true
                            viewModel.syncNow { ok ->
                                isSyncingCloud = false
                                Toast.makeText(
                                    context,
                                    if (ok) "Sincronização na nuvem concluída!" else "Falha ao sincronizar. Tente novamente.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                )

                SettingsItem(
                    icon = Icons.Default.Info,
                    title = "Versão",
                    subtitle = versionSummary,
                    showChevron = false,
                    modifier = Modifier.testTag("settings_version_item"),
                    onClick = { showVersionDialog = true }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = "LydraCast © $currentYear · Made with ❤️ in Portugal",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                color = CleanTextSecondary,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showThemeDialog) {
        SettingsThemeDialog(
            currentTheme = currentTheme,
            onSelectTheme = { viewModel.selectTheme(it) },
            onDismiss = { showThemeDialog = false }
        )
    }

    if (showDownloadsDialog) {
        StorageManagerSheet(
            viewModel = viewModel,
            onDismiss = { showDownloadsDialog = false }
        )
    }

    if (showVersionDialog) {
        SettingsVersionDialog(
            currentYear = currentYear,
            onCopyDetails = {
                clipboardManager?.setPrimaryClip(
                    ClipData.newPlainText(
                        "LydraCast",
                        "LydraCast $versionSummary (${BuildConfig.APPLICATION_ID})"
                    )
                )
                Toast.makeText(context, "Informações da versão copiadas", Toast.LENGTH_SHORT).show()
                showVersionDialog = false
            },
            onDismiss = { showVersionDialog = false }
        )
    }

    if (showAiByokDialog) {
        GeminiByokConfigDialog(
            viewModel = viewModel,
            onDismiss = { showAiByokDialog = false }
        )
    }
}
