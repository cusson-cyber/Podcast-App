package com.example.core.player

import android.app.Application
import android.app.Notification
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.R
import com.example.data.database.PodcastEpisode
import com.example.widget.PocketCastsWidgetHelper
import com.example.widget.PodcastLargeWidgetProvider
import com.example.widget.PodcastMiniWidgetProvider
import com.example.widget.PodcastWidgetProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PocketCastsNotificationAndWidgetsTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        PlaybackManager.clearQueue()
        PlaybackManager.setPlaybackSpeed(1.0f)
        PlaybackManager.stopPlayback(app)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @After
    fun tearDown() {
        PlaybackManager.clearQueue()
        PlaybackManager.setPlaybackSpeed(1.0f)
        PlaybackManager.stopPlayback(app)
        PlaybackManager.resetForTest()
        app.getSharedPreferences("user_preferences_fast", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun episode(
        id: String,
        title: String = "Episódio $id",
        creator: String = "Show $id",
        liked: Boolean = false,
        saved: Boolean = false,
        durationMs: Long = 1_800_000L
    ) = PodcastEpisode(
        id = id,
        title = title,
        description = "Descrição $id",
        creatorName = creator,
        creatorAvatar = "https://example.com/$id.jpg",
        topic = "Tecnologia",
        audioUrl = "https://example.com/$id.mp3",
        cutStartMs = 0L,
        cutEndMs = 0L,
        fullDuration = "30:00",
        fullDurationMs = durationMs,
        cutDuration = "30:00",
        youtubeUrl = "",
        likesCount = 0,
        sharesCount = 0,
        tipsCount = 0,
        isLiked = liked,
        isSavedForOffline = saved,
        summaryText = null
    )

    @Test
    fun `notification uses Pocket Casts vector small icon and 5 transport actions`() {
        val ep = episode("n1", title = "Arquitetura Compose", creator = "Android Cast", liked = true)
        PlaybackManager.restoreSessionIfIdle(app, ep, positionMs = 300_000L)
        PlaybackManager.setPlaybackSpeed(1.25f)
        shadowOf(Looper.getMainLooper()).idle()

        val notification = PodcastNotificationHelper.buildNotification(
            context = app,
            channelId = PodcastPlaybackService.CHANNEL_ID,
            mediaLibrarySession = null
        )

        assertEquals(R.drawable.ic_notif_lydracast, notification.smallIcon.resId)
        assertEquals("Arquitetura Compose", notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString())
        assertEquals("Android Cast", notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString())
        assertTrue(
            notification.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.contains("1.25×") == true
        )

        val actions = notification.actions
        assertNotNull(actions)
        assertEquals(5, actions!!.size)
        assertEquals("-10s", actions[0].title.toString())
        assertEquals(R.drawable.ic_pc_skip_back_10, actions[0].getIcon()!!.resId)
        assertEquals("Reproduzir", actions[1].title.toString())
        assertEquals(R.drawable.ic_pc_play, actions[1].getIcon()!!.resId)
        assertEquals("+30s", actions[2].title.toString())
        assertEquals(R.drawable.ic_pc_skip_forward_30, actions[2].getIcon()!!.resId)
        assertEquals("Remover favorito", actions[3].title.toString())
        assertEquals(R.drawable.ic_pc_heart_filled, actions[3].getIcon()!!.resId)
        assertEquals("Fechar", actions[4].title.toString())
        assertEquals(R.drawable.ic_pc_close, actions[4].getIcon()!!.resId)
    }

    @Test
    fun `notification switches action to Repetir when episode completed`() {
        val ep = episode("n2", title = "Finalizado", creator = "Cast Show")
        PlaybackManager.restoreSessionIfIdle(app, ep, positionMs = 1_800_000L)
        PlaybackManager.setEpisodeCompletedForTest(true)
        shadowOf(Looper.getMainLooper()).idle()

        val notification = PodcastNotificationHelper.buildNotification(
            context = app,
            channelId = PodcastPlaybackService.CHANNEL_ID,
            mediaLibrarySession = null
        )

        assertEquals("Repetir", notification.actions[1].title.toString())
        assertEquals(R.drawable.ic_replay_player, notification.actions[1].getIcon()!!.resId)
        assertTrue(
            notification.extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.contains("Concluído") == true
        )
    }

    @Test
    fun `media metadata mapper embeds artwork bytes for lock screen`() {
        val bmp = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.RED)
        }
        val bytes = PodcastMediaMetadataMapper.bitmapToArtworkBytes(bmp)
        val item = PodcastMediaMetadataMapper.buildPlayableMediaItem(
            episode = episode("m1", title = "Lock Screen Art", creator = "Creator"),
            playableUri = "https://example.com/m1.mp3",
            podcastName = "Podcast Show",
            artworkBitmap = bmp,
            artworkBytes = bytes,
            playbackSpeed = 1.0f,
            currentPositionMs = 0L,
            totalDurationMs = 900_000L
        )

        assertEquals("Lock Screen Art", item.mediaMetadata.title?.toString())
        assertEquals("Podcast Show", item.mediaMetadata.artist?.toString())
        assertNotNull(item.mediaMetadata.artworkData)
        assertTrue(item.mediaMetadata.artworkData!!.isNotEmpty())
    }

    @Test
    fun `mini, medium, and large widgets render Pocket Casts metadata and queue rows`() {
        val active = episode("w1", title = "Episódio Principal", creator = "Podcast Central", liked = true, saved = true)
        val q1 = episode("q1", title = "Próximo 1", creator = "Canal A", durationMs = 1_200_000L)
        val q2 = episode("q2", title = "Próximo 2", creator = "Canal B", durationMs = 2_400_000L)
        PlaybackManager.restoreSessionIfIdle(app, active, positionMs = 600_000L)
        PlaybackManager.setQueue(listOf(q1, q2))
        PlaybackManager.setPlaybackSpeed(1.5f)
        shadowOf(Looper.getMainLooper()).idle()

        val manager = AppWidgetManager.getInstance(app)
        val shadowManager = shadowOf(manager)

        val miniId = shadowManager.createWidget(PodcastMiniWidgetProvider::class.java, R.layout.podcast_mini_widget_layout)
        val medId = shadowManager.createWidget(PodcastWidgetProvider::class.java, R.layout.podcast_widget_layout)
        val largeId = shadowManager.createWidget(PodcastLargeWidgetProvider::class.java, R.layout.podcast_large_widget_layout)

        PodcastMiniWidgetProvider().onUpdate(app, manager, intArrayOf(miniId))
        PodcastWidgetProvider().onUpdate(app, manager, intArrayOf(medId))
        PodcastLargeWidgetProvider().onUpdate(app, manager, intArrayOf(largeId))

        val miniView = shadowManager.getViewFor(miniId)
        assertEquals("Episódio Principal", miniView.findViewById<TextView>(R.id.widget_title).text.toString())
        assertTrue(miniView.findViewById<TextView>(R.id.widget_subtitle).text.toString().contains("−20:00"))
        assertNotNull(miniView.findViewById<ImageButton>(R.id.widget_btn_play_pause))

        val medView = shadowManager.getViewFor(medId)
        assertEquals("Episódio Principal", medView.findViewById<TextView>(R.id.widget_title).text.toString())
        assertTrue(medView.findViewById<TextView>(R.id.widget_channel).text.toString().contains("Podcast Central"))
        assertEquals("1.5×", medView.findViewById<TextView>(R.id.widget_chip_speed).text.toString())
        assertEquals("−20:00", medView.findViewById<TextView>(R.id.widget_remaining).text.toString())
        assertNotNull(medView.findViewById<ImageButton>(R.id.widget_btn_save))
        assertNotNull(medView.findViewById<ImageButton>(R.id.widget_btn_favorite))

        val largeView = shadowManager.getViewFor(largeId)
        assertEquals("Episódio Principal", largeView.findViewById<TextView>(R.id.widget_title).text.toString())
        assertEquals("2 na fila", largeView.findViewById<TextView>(R.id.widget_queue_count).text.toString())
        assertEquals(View.GONE, largeView.findViewById<View>(R.id.widget_queue_empty).visibility)
        assertEquals(View.VISIBLE, largeView.findViewById<View>(R.id.widget_queue_row_1).visibility)
        assertEquals("Próximo 1", largeView.findViewById<TextView>(R.id.widget_queue_title_1).text.toString())
        assertNotNull(largeView.findViewById<ImageView>(R.id.widget_queue_play_1))
        assertEquals(View.VISIBLE, largeView.findViewById<View>(R.id.widget_queue_row_2).visibility)
        assertEquals("Próximo 2", largeView.findViewById<TextView>(R.id.widget_queue_title_2).text.toString())
        assertNotNull(largeView.findViewById<ImageView>(R.id.widget_queue_play_2))
        assertEquals(View.GONE, largeView.findViewById<View>(R.id.widget_queue_row_3).visibility)
        assertNotNull(largeView.findViewById<ImageView>(R.id.widget_artwork))
    }

    @Test
    fun `large widget speed and sleep intents cycle PlaybackManager state`() {
        val active = episode("w2")
        PlaybackManager.restoreSessionIfIdle(app, active, positionMs = 0L)
        shadowOf(Looper.getMainLooper()).idle()

        val receiver = PodcastLargeWidgetProvider()
        receiver.onReceive(app, Intent(PodcastLargeWidgetProvider.ACTION_WIDGET_SPEED))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1.25f, PlaybackManager.playbackSpeed.value)

        receiver.onReceive(app, Intent(PodcastLargeWidgetProvider.ACTION_WIDGET_SLEEP))
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull(PlaybackManager.sleepTimerTimeLeft.value)
        PlaybackManager.cancelSleepTimer()
    }

    @Test
    fun `rounded square bitmap helper produces crisp target dimensions`() {
        val src = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLUE)
        }
        val rounded = PocketCastsWidgetHelper.createRoundedSquareBitmap(src, 96, 16f)
        assertNotNull(rounded)
        assertEquals(96, rounded!!.width)
        assertEquals(96, rounded.height)
    }

    @Test
    fun `custom MediaNotification provider uses unified notification id 2024 and removes legacy channel`() {
        val ep = episode("p1", title = "Single Player", creator = "Show Único")
        PlaybackManager.restoreSessionIfIdle(app, ep, positionMs = 120_000L)
        shadowOf(Looper.getMainLooper()).idle()

        val notifManager = app.getSystemService(android.app.NotificationManager::class.java)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            notifManager.createNotificationChannel(
                android.app.NotificationChannel(
                    "default_channel_id",
                    "Legacy",
                    android.app.NotificationManager.IMPORTANCE_LOW
                )
            )
            notifManager.createNotificationChannel(
                android.app.NotificationChannel(
                    "podcast_playback_channel_v3",
                    "Legacy v3",
                    android.app.NotificationManager.IMPORTANCE_LOW
                )
            )
        }

        val controller = org.robolectric.Robolectric.buildService(PodcastPlaybackService::class.java)
        val service = controller.create().get()
        shadowOf(Looper.getMainLooper()).idle()

        val shadowNm = shadowOf(notifManager)
        val shadowService = shadowOf(service)
        val activeUnifiedNotification = shadowService.lastForegroundNotification
            ?: shadowNm.getNotification(PodcastPlaybackService.NOTIFICATION_ID)
        assertNotNull(activeUnifiedNotification)
        assertEquals(PodcastPlaybackService.NOTIFICATION_ID, shadowService.lastForegroundNotificationId)
        assertEquals(null, shadowNm.getNotification(1001))
        assertTrue(com.example.core.recording.RadioRecordingService.NOTIFICATION_ID != 1001)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            val activeIds = notifManager.activeNotifications.map { it.id }
            assertTrue(activeIds.none { it == 1001 })
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            assertEquals(null, notifManager.getNotificationChannel("default_channel_id"))
            assertEquals(null, notifManager.getNotificationChannel("podcast_playback_channel_v3"))
        }

        val buttons = service.buildPocketCastsCustomButtons()
        assertEquals(listOf("-10s", "+30s", "Favoritar", "1.0×"), buttons.map { it.displayName.toString() })

        val session = service.onGetSession(
            org.mockito.Mockito.mock(androidx.media3.session.MediaSession.ControllerInfo::class.java)
        )
        assertNotNull(session)

        val callback = PodcastMediaLibraryCallback(
            appContext = app,
            serviceScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main.immediate),
            customButtonsProvider = { buttons },
            onCustomAction = { false }
        )
        val notifController = org.mockito.Mockito.mock(androidx.media3.session.MediaSession.ControllerInfo::class.java)
        val mockSession = org.mockito.Mockito.mock(androidx.media3.session.MediaSession::class.java)
        org.mockito.Mockito.`when`(mockSession.isMediaNotificationController(notifController)).thenReturn(true)

        val res = callback.buildConnectionResult(
            session = mockSession,
            controller = notifController,
            defaultResult = androidx.media3.session.MediaSession.ConnectionResult.accept(
                androidx.media3.session.MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS,
                androidx.media3.session.MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
            )
        )
        val cmds = res.availablePlayerCommands
        assertTrue(!cmds.contains(androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS))
        assertTrue(!cmds.contains(androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT))
        assertTrue(!cmds.contains(androidx.media3.common.Player.COMMAND_SEEK_BACK))
        assertTrue(!cmds.contains(androidx.media3.common.Player.COMMAND_SEEK_FORWARD))

        controller.destroy()
    }

    @Test
    fun `PlaybackArtworkAndWidgets updateAllWidgets pushes updates directly to all registered widgets`() {
        val manager = AppWidgetManager.getInstance(app)
        val shadowManager = shadowOf(manager)
        val miniId = shadowManager.createWidget(PodcastMiniWidgetProvider::class.java, R.layout.podcast_mini_widget_layout)
        val medId = shadowManager.createWidget(PodcastWidgetProvider::class.java, R.layout.podcast_widget_layout)
        val largeId = shadowManager.createWidget(PodcastLargeWidgetProvider::class.java, R.layout.podcast_large_widget_layout)

        val ep = episode("u1", title = "Sync Direto", creator = "Podcast Vivo", durationMs = 600_000L)
        PlaybackManager.restoreSessionIfIdle(app, ep, positionMs = 60_000L)
        PlaybackArtworkAndWidgets.updateAllWidgets(app)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("Sync Direto", shadowManager.getViewFor(miniId).findViewById<TextView>(R.id.widget_title).text.toString())
        assertEquals("Sync Direto", shadowManager.getViewFor(medId).findViewById<TextView>(R.id.widget_title).text.toString())
        assertEquals("−09:00", shadowManager.getViewFor(medId).findViewById<TextView>(R.id.widget_remaining).text.toString())
        assertEquals("Sync Direto", shadowManager.getViewFor(largeId).findViewById<TextView>(R.id.widget_title).text.toString())
    }

    @Test
    fun `widget onUpdate hydrates last episode and queue from fast preferences after cold start`() {
        val fastPrefs = app.getSharedPreferences("user_preferences_fast", android.content.Context.MODE_PRIVATE)
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
        val activeSnap = ActiveEpisodeSnapshotDto.fromEpisode(
            episode("cold1", title = "Episódio Persistido", creator = "Canal Persistido", durationMs = 1_200_000L)
        )
        val queuedSnap = ActiveEpisodeSnapshotDto.fromEpisode(
            episode("coldq1", title = "Fila Persistida", creator = "Canal Fila", durationMs = 900_000L)
        )
        fastPrefs.edit()
            .putString("last_episode_id", "cold1")
            .putLong("playback_position", 300_000L)
            .putString("last_active_episode_snapshot_json", json.encodeToString(ActiveEpisodeSnapshotDto.serializer(), activeSnap))
            .putString("playback_queue", "coldq1")
            .putString(
                "queue_episode_snapshots_json",
                json.encodeToString(
                    kotlinx.serialization.builtins.MapSerializer(
                        kotlinx.serialization.serializer<String>(),
                        ActiveEpisodeSnapshotDto.serializer()
                    ),
                    mapOf("coldq1" to queuedSnap)
                )
            )
            .commit()

        val manager = AppWidgetManager.getInstance(app)
        val shadowManager = shadowOf(manager)
        val largeId = shadowManager.createWidget(PodcastLargeWidgetProvider::class.java, R.layout.podcast_large_widget_layout)

        PodcastLargeWidgetProvider().onUpdate(app, manager, intArrayOf(largeId))
        shadowOf(Looper.getMainLooper()).idle()

        val largeView = shadowManager.getViewFor(largeId)
        assertEquals("Episódio Persistido", largeView.findViewById<TextView>(R.id.widget_title).text.toString())
        assertEquals("−15:00", largeView.findViewById<TextView>(R.id.widget_remaining).text.toString())
        assertEquals("1 na fila", largeView.findViewById<TextView>(R.id.widget_queue_count).text.toString())
        assertEquals("Fila Persistida", largeView.findViewById<TextView>(R.id.widget_queue_title_1).text.toString())

        fastPrefs.edit().clear().commit()
    }

    @Test
    fun `widget forward rewind and favorite buttons work on restored paused episode`() {
        val ep = episode("btn1", title = "Botões Activos", creator = "Show X", liked = false, durationMs = 600_000L)
        PlaybackManager.restoreSessionIfIdle(app, ep, positionMs = 120_000L)
        shadowOf(Looper.getMainLooper()).idle()

        val manager = AppWidgetManager.getInstance(app)
        val shadowManager = shadowOf(manager)
        val medId = shadowManager.createWidget(PodcastWidgetProvider::class.java, R.layout.podcast_widget_layout)
        val provider = PodcastWidgetProvider()

        provider.onReceive(app, Intent(PodcastWidgetProvider.ACTION_WIDGET_FORWARD))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(150_000L, PlaybackManager.currentPositionMs.value)

        provider.onReceive(app, Intent(PodcastWidgetProvider.ACTION_WIDGET_REWIND))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(140_000L, PlaybackManager.currentPositionMs.value)

        provider.onReceive(app, Intent(PodcastWidgetProvider.ACTION_WIDGET_FAVORITE))
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(PlaybackManager.activeEpisodeState.value?.isLiked == true)

        provider.onReceive(app, Intent(PodcastWidgetProvider.ACTION_WIDGET_SPEED))
        shadowOf(Looper.getMainLooper()).idle()
        val medView = shadowManager.getViewFor(medId)
        assertEquals("1.25×", medView.findViewById<TextView>(R.id.widget_chip_speed).text.toString())
    }
}
