package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.FolderSpecial
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel
import com.example.ui.viewmodel.RssChannel

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PodcastsTabScreen(
    viewModel: CastViewModel,
    onNavigateToDiscover: () -> Unit,
    onListenFull: (String) -> Unit
) {
    val savedFeeds by viewModel.subscribedChannelsAsRss.collectAsStateWithLifecycle()
    val curatedFeeds by viewModel.curatedRssFeeds.collectAsStateWithLifecycle()
    val collectionFolders by viewModel.collectionFolders.collectAsStateWithLifecycle()
    val context = LocalContext.current
    
    // Pocket Casts Features State
    var searchQuery by remember { mutableStateOf("") }
    var isSearchExpanded by remember { mutableStateOf(false) }
    var isTopControlsExpanded by remember { mutableStateOf(false) }
    var layoutMode by remember { mutableStateOf("grid_small") } // "grid_small", "grid_big", "list"
    var selectedSortOrder by remember { mutableStateOf("recent") } // "recent", "az", "za"
    var selectedCategory by remember { mutableStateOf("Todos") }
    var selectedFolderId by remember { mutableStateOf<String?>(null) }
    var showSortDialog by remember { mutableStateOf(false) }
    var showFolderManageDialog by remember { mutableStateOf(false) }
    
    // Track feeds marked as read locally
    val fullyReadFeeds = remember { mutableStateListOf<String>() }
    // Long-pressed quick actions
    var longPressedFeed by remember { mutableStateOf<RssChannel?>(null) }
    var selectedPodcastForProfile by remember { mutableStateOf<com.example.data.database.PodcastEpisode?>(null) }

    // Categories extracted from feeds
    val categories = remember(savedFeeds) {
        listOf("Todos") + savedFeeds.map { it.category }.distinct().filter { it.isNotBlank() }
    }
}

