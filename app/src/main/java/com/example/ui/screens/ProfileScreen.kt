package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.Bookmark
import com.example.ui.theme.AppTheme
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.currentAppTheme
import com.example.ui.viewmodel.ProfileState
import com.example.ui.viewmodel.ProfileViewModel

@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    state: ProfileState?,
    onNavigateToHistory: () -> Unit,
    onNavigateToLiveRoom: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onThemeSelect: (AppTheme) -> Unit
) {
    val context = LocalContext.current
    if (state == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = CleanPrimary)
        }
        return
    }

    val isDark = isSystemInDarkTheme() || currentAppTheme == AppTheme.DARK
    val backgroundColor = CleanBackground
    val cardColor = if (isDark) CleanSurface else Color.White
    val borderColor = if (isDark) CleanOutline.copy(alpha = 0.12f) else Color(0xFFE2DDD8)
    val cardElevation = if (isDark) 0.dp else 1.dp

    val loginError by viewModel.loginError.collectAsStateWithLifecycle()
    val isSigningIn by viewModel.isSigningIn.collectAsStateWithLifecycle()
    val syncStatus by viewModel.syncStatus.collectAsStateWithLifecycle()
    val lastSyncedAtMs by viewModel.lastSyncedAtMs.collectAsStateWithLifecycle()
    val streakDays by viewModel.streakDays.collectAsStateWithLifecycle()
    val topData by viewModel.topPodcastData.collectAsStateWithLifecycle()
    val weeklyStats by viewModel.weeklyStats.collectAsStateWithLifecycle()
    val lastEpisode by viewModel.lastPausedEpisode.collectAsStateWithLifecycle()
    val activeLiveRoom by viewModel.activeLiveRoomForUser.collectAsStateWithLifecycle()
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()

    val topArtUrl = topData.first
    val topPodcastName = topData.second
    val weeklyMinutes = weeklyStats.first
    val weeklyTotalLabel = weeklyStats.second

    var showSettingsSheet by rememberSaveable { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    var showAllBookmarksSheet by remember { mutableStateOf(false) }
    var editingBookmark by remember { mutableStateOf<Bookmark?>(null) }

    LaunchedEffect(loginError) {
        loginError?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearLoginError()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = backgroundColor
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
            contentPadding = PaddingValues(bottom = 80.dp)
        ) {
            item {
                ProfileHeroHeader(
                    topArtUrl = topArtUrl,
                    topPodcastName = topPodcastName,
                    avatarUrl = state.user?.avatarUrl,
                    userName = state.user?.name,
                    streakDays = streakDays,
                    isDark = isDark,
                    onOpenSettings = { showSettingsSheet = true }
                )
            }

            item {
                ProfileStatsRow(
                    totalHoursListened = state.metrics.totalHoursListened,
                    daysListened = state.metrics.daysListened,
                    favoriteCount = state.metrics.favoriteCount,
                    isDark = isDark,
                    cardColor = cardColor,
                    borderColor = borderColor,
                    cardElevation = cardElevation
                )
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }

            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    WeeklyListeningChart(
                        weeklyMinutes = weeklyMinutes,
                        totalLabel = weeklyTotalLabel,
                        isDark = isDark,
                        surfaceColor = cardColor,
                        borderColor = borderColor,
                        elevation = cardElevation
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }

            item {
                ProfileBookmarksSection(
                    bookmarks = bookmarks,
                    cardColor = cardColor,
                    borderColor = borderColor,
                    cardElevation = cardElevation,
                    onShowAllBookmarks = { showAllBookmarksSheet = true },
                    onPlayBookmark = { bookmark ->
                        viewModel.playBookmark(bookmark) {
                            Toast.makeText(
                                context,
                                "Episódio já não se encontra disponível localmente.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onEditBookmark = { editingBookmark = it },
                    onShareBookmark = { viewModel.shareBookmark(context, it) },
                    onDeleteBookmark = { bookmark ->
                        viewModel.deleteBookmark(bookmark)
                        Toast.makeText(context, "Marcador eliminado", Toast.LENGTH_SHORT).show()
                    }
                )
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }

            if (state.user != null) {
                lastEpisode?.let { ep ->
                    item {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            ResumeCard(
                                lastEpisode = ep,
                                isDark = isDark,
                                surfaceColor = cardColor,
                                borderColor = borderColor,
                                elevation = cardElevation,
                                onResumeClick = { viewModel.resumeLastEpisode() }
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }

                activeLiveRoom?.let { room ->
                    item {
                        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                            LiveRoomCard(
                                activeLiveRoom = room,
                                isDark = isDark,
                                onNavigateToLiveRoom = onNavigateToLiveRoom
                            )
                        }
                    }
                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }

                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        SectionDivider(label = "Conta", isDark = isDark)
                    }
                }

                item {
                    ProfileAccountDetailsCard(
                        email = state.user.email,
                        syncStatus = syncStatus,
                        lastSyncedAtMs = lastSyncedAtMs,
                        cardColor = cardColor,
                        borderColor = borderColor,
                        cardElevation = cardElevation,
                        onSyncNowClick = {
                            Toast.makeText(context, "A sincronizar com a cloud...", Toast.LENGTH_SHORT).show()
                            viewModel.syncNow { ok ->
                                Toast.makeText(
                                    context,
                                    if (ok) "Sincronização concluída" else "Não foi possível sincronizar agora",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    )
                }

                item { Spacer(modifier = Modifier.height(12.dp)) }

                item {
                    ProfileVersionCard(
                        cardColor = cardColor,
                        borderColor = borderColor,
                        cardElevation = cardElevation
                    )
                }

                item { Spacer(modifier = Modifier.height(12.dp)) }

                item {
                    ProfileLogoutButton(onSignOut = { viewModel.signOut() })
                }
            } else {
                item {
                    ProfileGuestSignInCard(
                        cardColor = cardColor,
                        borderColor = borderColor,
                        cardElevation = cardElevation,
                        isSigningIn = isSigningIn,
                        onSignInClick = { viewModel.signIn(context) }
                    )
                }
            }
        }
    }

    if (showSettingsSheet) {
        ProfileSettingsBottomSheet(
            isDark = isDark,
            cardColor = cardColor,
            onDismiss = { showSettingsSheet = false },
            onThemeSelect = onThemeSelect,
            onNavigateToSettings = onNavigateToSettings,
            onRequestClearHistory = { showClearHistoryDialog = true }
        )
    }

    if (showClearHistoryDialog) {
        ProfileClearHistoryDialog(
            onDismiss = { showClearHistoryDialog = false },
            onConfirm = {
                viewModel.clearListeningHistory()
                showClearHistoryDialog = false
                showSettingsSheet = false
                Toast.makeText(context, "Histórico apagado", Toast.LENGTH_SHORT).show()
            }
        )
    }

    ProfileBookmarksOverlays(
        showAllBookmarksSheet = showAllBookmarksSheet,
        editingBookmark = editingBookmark,
        bookmarks = bookmarks,
        onDismissAll = { showAllBookmarksSheet = false },
        onPlayBookmark = { bookmark ->
            viewModel.playBookmark(bookmark) {
                Toast.makeText(
                    context,
                    "Episódio já não se encontra disponível localmente.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        },
        onStartEditBookmark = { editingBookmark = it },
        onShareBookmark = { viewModel.shareBookmark(context, it) },
        onDeleteBookmark = { bookmark ->
            viewModel.deleteBookmark(bookmark)
            Toast.makeText(context, "Marcador eliminado", Toast.LENGTH_SHORT).show()
        },
        onDismissEdit = { editingBookmark = null },
        onSaveBookmarkNote = { targetBookmark, newNote ->
            viewModel.updateBookmarkNote(targetBookmark, newNote)
            editingBookmark = null
            Toast.makeText(context, "Nota atualizada", Toast.LENGTH_SHORT).show()
        }
    )
}
