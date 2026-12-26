package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.example.data.UserPreferencesRepository
import com.example.ui.theme.AppTheme
import com.example.ui.theme.currentAppTheme
import com.example.ui.screens.MainCastFlowApp
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.CastViewModel
import com.example.data.repository.CloudSyncRepository
import com.example.data.repository.RemoteConfigRepository
import com.example.data.api.ApplePodcastClient
import com.example.data.api.GeminiClient
import com.example.core.ai.configureAppCheck
import com.example.core.config.AppConfig
import com.google.android.gms.security.ProviderInstaller
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

import android.content.Intent
import com.example.core.navigation.DeepLinkParser

class MainActivity : ComponentActivity() {
    private val viewModel: CastViewModel by viewModels()
    private val deepLinkEpisodeIdState = mutableStateOf<String?>(null)
    private val deepLinkStartPositionMsState = mutableStateOf<Long?>(null)
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        GeminiClient.init(applicationContext)
        deepLinkEpisodeIdState.value = DeepLinkParser.extractEpisodeId(intent?.dataString)
        deepLinkStartPositionMsState.value = DeepLinkParser.extractStartPositionMs(intent?.dataString)

        // Configure Coil with resilient HTTP/1.1 OkHttpClient (User-Agent + redirects)
        coil.Coil.setImageLoader(
            coil.ImageLoader.Builder(applicationContext)
                .okHttpClient { com.example.data.network.NetworkClient.imageOkHttpClient }
                .crossfade(true)
                .respectCacheHeaders(false)
                .build()
        )
        
        // Initialize theme and other settings
        var isInitialized = false
        splashScreen.setKeepOnScreenCondition { !isInitialized }
        
        enableEdgeToEdge()
        
        // Update security provider for SSL compatibility (non-blocking, silenced errors for env noise)
        try {
            ProviderInstaller.installIfNeededAsync(this, object : ProviderInstaller.ProviderInstallListener {
                override fun onProviderInstalled() {
                    android.util.Log.i("MainActivity", "Security provider installed successfully")
                }
                override fun onProviderInstallFailed(errorCode: Int, recoveryIntent: android.content.Intent?) {
                    // Silencing this to avoid Error 6 noise in restricted environments
                    android.util.Log.w("MainActivity", "Security provider installation failed: $errorCode")
                }
            })
        } catch (e: Exception) {
            android.util.Log.w("MainActivity", "Error installing security provider (ignored)", e)
        }
        
        // Request notification permission for background playback controls on Android 13+
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            val permission = android.Manifest.permission.POST_NOTIFICATIONS
            if (checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(permission)
            }
        }

        // Fast synchronous theme restoration to prevent theme reset on app reopen
        val fastPrefsRepo = UserPreferencesRepository(applicationContext)
        val fastSavedTheme = fastPrefsRepo.getThemeSync()
        if (fastSavedTheme != null) {
            currentAppTheme = fastSavedTheme
        }

        setContent {
            val context = this
            val userPreferencesRepository = remember { UserPreferencesRepository(context.applicationContext) }
            val coroutineScope = rememberCoroutineScope()
            
            val themeState by userPreferencesRepository.themeFlow.collectAsState(initial = null)
            var initialTab by remember { mutableStateOf<String?>(null) }
            
            LaunchedEffect(Unit) {
                val savedTheme = userPreferencesRepository.getTheme()
                if (savedTheme != null) {
                    currentAppTheme = savedTheme
                }
                initialTab = userPreferencesRepository.getLastTab()
                isInitialized = true
                
                // Initialize Remote Configuration endpoints
                val remoteConfig = RemoteConfigRepository(context.applicationContext)
                coroutineScope.launch {
                    remoteConfig.getEndpoints().collect { endpoints ->
                        // Update Apple iTunes Base URL
                        ApplePodcastClient.setBaseUrl(endpoints.apple_itunes_base_url)
                        
                        // Update Gemini Base URL
                        GeminiClient.setBaseUrl(endpoints.gemini_base_url)
                        
                        // Update Global App Config
                        AppConfig.youtubeSearchUrl = endpoints.youtube_search_url
                        AppConfig.cobaltApiUrl = endpoints.cobalt_api_url
                        if (endpoints.piped_instances.isNotEmpty()) {
                            AppConfig.pipedInstances = endpoints.piped_instances
                        }
                        if (endpoints.piped_api_instances.isNotEmpty()) {
                            AppConfig.pipedApiInstances = endpoints.piped_api_instances
                        }
                        if (endpoints.youtube_thumbnail_base_url.isNotBlank()) {
                            AppConfig.youtubeThumbnailBaseUrl = endpoints.youtube_thumbnail_base_url
                        }
                        if (endpoints.youtube_watch_base_url.isNotBlank()) {
                            AppConfig.youtubeWatchBaseUrl = endpoints.youtube_watch_base_url
                        }
                        if (endpoints.youtube_oembed_url.isNotBlank()) {
                            AppConfig.youtubeOembedUrl = endpoints.youtube_oembed_url
                        }
                        if (endpoints.piped_latest_version_path.isNotBlank()) {
                            AppConfig.pipedLatestVersionPath = endpoints.piped_latest_version_path
                        }
                        if (endpoints.apple_itunes_base_url.isNotBlank()) {
                            AppConfig.appleItunesBaseUrl = endpoints.apple_itunes_base_url
                        }
                        if (endpoints.gemini_base_url.isNotBlank()) {
                            AppConfig.geminiBaseUrl = endpoints.gemini_base_url
                        }
                        
                        android.util.Log.i("MainActivity", "RemoteConfig endpoints updated successfully")
                    }
                }
                
                // Auto sync backup on startup if user is logged in
                if (runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        try {
                            CloudSyncRepository.getInstance(context.applicationContext).downloadBackup()
                        } catch (e: Exception) {
                            android.util.Log.e("MainActivity", "Auto download backup on startup failed", e)
                        }
                    }
                }
            }

            LaunchedEffect(themeState) {
                themeState?.let {
                    currentAppTheme = it
                }
            }
            
            MyApplicationTheme { 
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val pendingDeepLinkEpisodeId by deepLinkEpisodeIdState
                    val pendingDeepLinkStartPositionMs by deepLinkStartPositionMsState
                    MainCastFlowApp(
                        viewModel = viewModel, 
                        initialTab = initialTab,
                        userPreferencesRepository = userPreferencesRepository,
                        pendingDeepLinkEpisodeId = pendingDeepLinkEpisodeId,
                        pendingDeepLinkStartPositionMs = pendingDeepLinkStartPositionMs,
                        onDeepLinkConsumed = {
                            deepLinkEpisodeIdState.value = null
                            deepLinkStartPositionMsState.value = null
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val extracted = DeepLinkParser.extractEpisodeId(intent.dataString)
        if (!extracted.isNullOrBlank()) {
            deepLinkEpisodeIdState.value = extracted
            deepLinkStartPositionMsState.value = DeepLinkParser.extractStartPositionMs(intent.dataString)
        }
    }
}
