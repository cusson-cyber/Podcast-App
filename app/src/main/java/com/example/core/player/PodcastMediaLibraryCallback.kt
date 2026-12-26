package com.example.core.player

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.data.database.AppDatabase
import com.example.data.repository.DownloadManager
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class PodcastMediaLibraryCallback(
    private val appContext: Context,
    private val serviceScope: CoroutineScope,
    private val customButtonsProvider: () -> List<CommandButton>,
    private val onCustomAction: (String) -> Boolean
) : MediaLibrarySession.Callback {

    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo
    ): MediaSession.ConnectionResult {
        return buildConnectionResult(
            session = session,
            controller = controller,
            defaultResult = super.onConnect(session, controller)
        )
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    internal fun buildConnectionResult(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        defaultResult: MediaSession.ConnectionResult
    ): MediaSession.ConnectionResult {
        val availableSessionCommands = defaultResult.availableSessionCommands
            .buildUpon()
            .add(SessionCommand(PodcastPlaybackService.CUSTOM_CMD_REWIND_10, Bundle.EMPTY))
            .add(SessionCommand(PodcastPlaybackService.CUSTOM_CMD_FORWARD_30, Bundle.EMPTY))
            .add(SessionCommand(PodcastPlaybackService.CUSTOM_CMD_TOGGLE_FAVORITE, Bundle.EMPTY))
            .add(SessionCommand(PodcastPlaybackService.CUSTOM_CMD_CYCLE_SPEED, Bundle.EMPTY))
            .build()

        val playerCommandsBuilder = defaultResult.availablePlayerCommands
            .buildUpon()
            .remove(Player.COMMAND_SEEK_TO_PREVIOUS)
            .remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .remove(Player.COMMAND_SEEK_TO_NEXT)
            .remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)

        if (session.isMediaNotificationController(controller)) {
            playerCommandsBuilder
                .remove(Player.COMMAND_SEEK_BACK)
                .remove(Player.COMMAND_SEEK_FORWARD)
        } else {
            playerCommandsBuilder
                .add(Player.COMMAND_SEEK_BACK)
                .add(Player.COMMAND_SEEK_FORWARD)
        }

        return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            .setAvailableSessionCommands(availableSessionCommands)
            .setAvailablePlayerCommands(playerCommandsBuilder.build())
            .setCustomLayout(customButtonsProvider())
            .build()
    }

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle
    ): ListenableFuture<SessionResult> {
        return if (onCustomAction(customCommand.customAction)) {
            Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        } else {
            super.onCustomCommand(session, controller, customCommand, args)
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    override fun onMediaButtonEvent(
        session: MediaSession,
        controllerInfo: MediaSession.ControllerInfo,
        mediaButtonEvent: Intent
    ): Boolean {
        val keyEvent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            mediaButtonEvent.getParcelableExtra(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
        } else {
            @Suppress("DEPRECATION")
            mediaButtonEvent.getParcelableExtra(Intent.EXTRA_KEY_EVENT)
        }
        if (keyEvent != null && keyEvent.action == KeyEvent.ACTION_DOWN) {
            when (keyEvent.keyCode) {
                KeyEvent.KEYCODE_MEDIA_NEXT -> {
                    PlaybackManager.skipForward(appContext)
                    return true
                }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> {
                    PlaybackManager.skipBackward(appContext)
                    return true
                }
            }
        }
        return super.onMediaButtonEvent(session, controllerInfo, mediaButtonEvent)
    }

    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?
    ): ListenableFuture<LibraryResult<MediaItem>> {
        return Futures.immediateFuture(
            LibraryResult.ofItem(AndroidAutoLibraryTree.buildRootItem(), params)
        )
    }

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
        val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
        serviceScope.launch {
            try {
                val items = AutoLibraryBrowseHelper.loadChildrenForParent(appContext, parentId)
                val paged = AndroidAutoLibraryTree.paginate(items, page, pageSize)
                future.set(LibraryResult.ofItemList(ImmutableList.copyOf(paged), params))
            } catch (e: Exception) {
                Log.w("PodcastPlaybackService", "Auto onGetChildren error ($parentId)", e)
                future.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_UNKNOWN))
            }
        }
        return future
    }

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String
    ): ListenableFuture<LibraryResult<MediaItem>> {
        val future = SettableFuture.create<LibraryResult<MediaItem>>()
        serviceScope.launch {
            try {
                val item = AutoLibraryBrowseHelper.resolveMediaItemById(appContext, mediaId)
                if (item != null) {
                    future.set(LibraryResult.ofItem(item, null))
                } else {
                    future.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE))
                }
            } catch (_: Exception) {
                future.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_UNKNOWN))
            }
        }
        return future
    }

    override fun onSearch(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        params: LibraryParams?
    ): ListenableFuture<LibraryResult<Void>> {
        val future = SettableFuture.create<LibraryResult<Void>>()
        serviceScope.launch {
            try {
                val db = AppDatabase.getDatabase(appContext)
                val all = db.episodeDao().getAllEpisodes().first()
                val count = AndroidAutoLibraryTree.filterSearchMatches(all, query).size
                session.notifySearchResultChanged(browser, query, count, params)
                future.set(LibraryResult.ofVoid(params))
            } catch (_: Exception) {
                future.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_UNKNOWN))
            }
        }
        return future
    }

    override fun onGetSearchResult(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        query: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
        val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
        serviceScope.launch {
            try {
                val db = AppDatabase.getDatabase(appContext)
                val dm = DownloadManager(appContext)
                val matches = AndroidAutoLibraryTree.filterSearchMatches(
                    db.episodeDao().getAllEpisodes().first(),
                    query
                ).map { ep -> AutoLibraryBrowseHelper.episodeToPlayableItem(ep, dm) }
                val paged = AndroidAutoLibraryTree.paginate(matches, page, pageSize)
                future.set(LibraryResult.ofItemList(ImmutableList.copyOf(paged), params))
            } catch (_: Exception) {
                future.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_UNKNOWN))
            }
        }
        return future
    }

    override fun onAddMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>
    ): ListenableFuture<MutableList<MediaItem>> {
        val future = SettableFuture.create<MutableList<MediaItem>>()
        serviceScope.launch {
            try {
                val resolvedEpisodes = AutoLibraryBrowseHelper.resolveEpisodesFromMediaItems(appContext, mediaItems)
                val dm = DownloadManager(appContext)
                val resolvedMediaItems = resolvedEpisodes.map { AutoLibraryBrowseHelper.episodeToPlayableItem(it, dm) }.toMutableList()
                if (resolvedEpisodes.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        PlaybackManager.playEpisodeList(appContext, resolvedEpisodes, startIndex = 0)
                    }
                }
                future.set(resolvedMediaItems)
            } catch (_: Exception) {
                future.set(mediaItems)
            }
        }
        return future
    }

    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long
    ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
        val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
        serviceScope.launch {
            try {
                val resolvedEpisodes = AutoLibraryBrowseHelper.resolveEpisodesFromMediaItems(appContext, mediaItems)
                val dm = DownloadManager(appContext)
                val resolvedItems = resolvedEpisodes.map { AutoLibraryBrowseHelper.episodeToPlayableItem(it, dm) }
                val safeIdx = if (resolvedItems.isEmpty()) 0 else startIndex.coerceIn(0, resolvedItems.lastIndex)
                val safePos = if (startPositionMs >= 0L) startPositionMs else 0L
                if (resolvedEpisodes.isNotEmpty()) {
                    withContext(Dispatchers.Main) {
                        PlaybackManager.playEpisodeList(
                            context = appContext,
                            episodes = resolvedEpisodes,
                            startIndex = safeIdx,
                            initialPositionMs = safePos.takeIf { it > 0L }
                        )
                    }
                }
                future.set(
                    MediaSession.MediaItemsWithStartPosition(
                        resolvedItems,
                        safeIdx,
                        safePos
                    )
                )
            } catch (_: Exception) {
                future.set(
                    MediaSession.MediaItemsWithStartPosition(
                        mediaItems,
                        startIndex.coerceAtLeast(0),
                        startPositionMs.coerceAtLeast(0L)
                    )
                )
            }
        }
        return future
    }
}
