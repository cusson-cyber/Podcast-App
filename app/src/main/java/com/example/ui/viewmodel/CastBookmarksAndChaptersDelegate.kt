package com.example.ui.viewmodel

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.Toast
import com.example.core.player.PlaybackManager
import com.example.data.UserPreferencesRepository
import com.example.data.database.Bookmark
import com.example.data.database.BookmarkHelper
import com.example.data.database.EpisodeChapter
import com.example.data.database.PodcastEpisode
import com.example.data.repository.CastRepository
import com.example.data.repository.CloudSyncRepository
import com.example.data.rss.ChapterHelper
import com.example.data.rss.ShowNotesChapterExtractor
import com.example.feature.foryou.PodcastRecommendation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class CastBookmarksAndChaptersDelegate(
    private val application: Application,
    private val scope: CoroutineScope,
    private val repository: CastRepository,
    private val userPrefs: UserPreferencesRepository,
    private val isPlaying: StateFlow<Boolean>,
    private val togglePlayPause: () -> Unit,
    private val seekToMs: (Int) -> Unit,
    private val playEpisode: (PodcastEpisode, Boolean, Long?) -> Unit,
    private val resolveEpisodeById: suspend (String) -> PodcastEpisode?,
    private val formatTime: (Long) -> String
) {
    private val _episodeChapters = MutableStateFlow<Map<String, List<EpisodeChapter>>>(emptyMap())
    val episodeChapters: StateFlow<Map<String, List<EpisodeChapter>>> = _episodeChapters.asStateFlow()

    private val _isLoadingChapters = MutableStateFlow<String?>(null)
    val isLoadingChapters: StateFlow<String?> = _isLoadingChapters.asStateFlow()

    val bookmarks: StateFlow<List<Bookmark>> = userPrefs.bookmarksFlow
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun initChaptersSync() {
        scope.launch {
            combine(
                PlaybackManager.activeEpisodeState,
                PlaybackManager.id3Chapters
            ) { ep, id3 -> ep to id3 }.collect { (ep, id3) ->
                if (ep != null) {
                    val existing = _episodeChapters.value[ep.id].orEmpty()
                    val decoded = ChapterHelper.decodeStoredChapters(ep.chaptersJson)
                    val best = when {
                        existing.isNotEmpty() -> existing
                        decoded.isNotEmpty() -> decoded
                        id3.isNotEmpty() -> id3
                        else -> emptyList()
                    }
                    if (best.isNotEmpty() && _episodeChapters.value[ep.id] != best) {
                        _episodeChapters.update { it + (ep.id to best) }
                    } else if (best.isEmpty() && ep.chaptersUrl.isNotBlank()) {
                        loadChaptersForEpisode(ep)
                    }
                }
            }
        }
    }

    fun loadChaptersForEpisode(episode: PodcastEpisode, forceRefresh: Boolean = false) {
        val alreadyLoaded = _episodeChapters.value[episode.id]
        if (!forceRefresh && !alreadyLoaded.isNullOrEmpty()) return

        scope.launch(Dispatchers.IO) {
            _isLoadingChapters.value = episode.id
            try {
                val dbEp = repository.getEpisodeById(episode.id)
                val storedJson = episode.chaptersJson.ifBlank { dbEp?.chaptersJson.orEmpty() }
                var chapters = ChapterHelper.decodeStoredChapters(storedJson)

                if (chapters.isEmpty() || forceRefresh) {
                    val chaptersUrl = episode.chaptersUrl.ifBlank { dbEp?.chaptersUrl.orEmpty() }
                    if (chaptersUrl.isNotBlank()) {
                        val fetched = ChapterHelper.fetchChaptersFromUrl(chaptersUrl)
                        if (fetched.isNotEmpty()) {
                            chapters = fetched
                            val encoded = ChapterHelper.encodeChapters(fetched)
                            if (encoded.isNotBlank()) {
                                runCatching { repository.updateEpisodeChaptersJson(episode.id, encoded) }
                                PlaybackManager.updateActiveEpisode(
                                    (PlaybackManager.activeEpisodeState.value?.takeIf { it.id == episode.id } ?: episode)
                                        .copy(chaptersJson = encoded)
                                )
                            }
                        }
                    }
                }

                if (chapters.isEmpty() && PlaybackManager.getCurrentEpisodeId() == episode.id) {
                    chapters = PlaybackManager.id3Chapters.value
                }

                if (chapters.isEmpty()) {
                    val effectiveDesc = episode.description.ifBlank { dbEp?.description.orEmpty() }
                    val effectiveDuration = if (episode.fullDurationMs > 0L) episode.fullDurationMs else (dbEp?.fullDurationMs ?: 0L)
                    val fromNotes = ShowNotesChapterExtractor.extractChapters(effectiveDesc, effectiveDuration)
                    if (fromNotes.isNotEmpty()) {
                        chapters = fromNotes
                        val encoded = ChapterHelper.encodeChapters(fromNotes)
                        if (encoded.isNotBlank()) {
                            runCatching { repository.updateEpisodeChaptersJson(episode.id, encoded) }
                        }
                    }
                }

                if (chapters.isNotEmpty()) {
                    _episodeChapters.update { it + (episode.id to chapters) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("CastViewModel", "Erro ao carregar capítulos: ${e.message}")
            } finally {
                if (_isLoadingChapters.value == episode.id) {
                    _isLoadingChapters.value = null
                }
            }
        }
    }

    fun generateAiChapters(
        episode: PodcastEpisode,
        transcript: String? = null,
        onComplete: ((Int) -> Unit)? = null
    ) {
        scope.launch(Dispatchers.IO) {
            _isLoadingChapters.value = episode.id
            try {
                val generated = com.example.data.api.EpisodeQaAndChaptersAiHelper.generateChaptersWithAi(
                    episode = episode,
                    transcript = transcript
                )
                if (generated.isNotEmpty()) {
                    val encoded = ChapterHelper.encodeChapters(generated)
                    if (encoded.isNotBlank()) {
                        if (repository.getEpisodeById(episode.id) == null) {
                            repository.insertEpisode(episode.copy(chaptersJson = encoded))
                        } else {
                            repository.updateEpisodeChaptersJson(episode.id, encoded)
                        }
                        PlaybackManager.updateActiveEpisode(
                            (PlaybackManager.activeEpisodeState.value?.takeIf { it.id == episode.id } ?: episode)
                                .copy(chaptersJson = encoded)
                        )
                    }
                    _episodeChapters.update { it + (episode.id to generated) }
                }
                withContext(Dispatchers.Main) { onComplete?.invoke(generated.size) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("CastViewModel", "Erro ao gerar capítulos IA: ${e.message}")
                withContext(Dispatchers.Main) { onComplete?.invoke(0) }
            } finally {
                if (_isLoadingChapters.value == episode.id) {
                    _isLoadingChapters.value = null
                }
            }
        }
    }

    fun seekToChapter(episode: PodcastEpisode, chapter: EpisodeChapter) {
        val targetMs = chapter.startTimeMs.coerceAtLeast(0L)
        if (PlaybackManager.getCurrentEpisodeId() == episode.id) {
            seekToMs(targetMs.toInt())
            if (!isPlaying.value) togglePlayPause()
        } else {
            PlaybackManager.playEpisode(application, episode, forceFull = true, initialPosition = targetMs)
        }
    }

    fun skipToNextChapter(episode: PodcastEpisode): Boolean {
        val chapters = _episodeChapters.value[episode.id].orEmpty()
        if (chapters.isEmpty()) return false
        val posMs = if (PlaybackManager.getCurrentEpisodeId() == episode.id) {
            PlaybackManager.currentPositionMs.value
        } else {
            episode.playbackPositionMs
        }
        val currentIdx = ChapterHelper.findCurrentChapterIndex(chapters, posMs)
        val next = chapters.getOrNull(currentIdx + 1) ?: return false
        seekToChapter(episode, next)
        return true
    }

    fun skipToPreviousChapter(episode: PodcastEpisode): Boolean {
        val chapters = _episodeChapters.value[episode.id].orEmpty()
        if (chapters.isEmpty()) return false
        val posMs = if (PlaybackManager.getCurrentEpisodeId() == episode.id) {
            PlaybackManager.currentPositionMs.value
        } else {
            episode.playbackPositionMs
        }
        val currentIdx = ChapterHelper.findCurrentChapterIndex(chapters, posMs)
        val target = when {
            currentIdx < 0 -> chapters.first()
            posMs - chapters[currentIdx].startTimeMs > 4000L || currentIdx == 0 -> chapters[currentIdx]
            else -> chapters[currentIdx - 1]
        }
        seekToChapter(episode, target)
        return true
    }

    fun addEpisodeBookmark(
        episode: PodcastEpisode,
        timestampMs: Long,
        note: String,
        onComplete: ((Bookmark) -> Unit)? = null
    ) {
        scope.launch(Dispatchers.IO) {
            try {
                if (repository.getEpisodeById(episode.id) == null) {
                    repository.insertEpisode(episode)
                }
                val bookmark = BookmarkHelper.createBookmark(episode = episode, timestampMs = timestampMs, note = note)
                userPrefs.upsertBookmark(bookmark)
                runCatching { CloudSyncRepository.getInstance(application).uploadBackup() }
                withContext(Dispatchers.Main) { onComplete?.invoke(bookmark) }
            } catch (e: Exception) {
                Log.e("CastViewModel", "Erro ao guardar marcador", e)
            }
        }
    }

    fun updateBookmarkNote(bookmark: Bookmark, newNote: String) {
        scope.launch(Dispatchers.IO) {
            try {
                userPrefs.updateBookmarkNote(bookmark, newNote)
                runCatching { CloudSyncRepository.getInstance(application).uploadBackup() }
            } catch (e: Exception) {
                Log.e("CastViewModel", "Erro ao atualizar nota do marcador", e)
            }
        }
    }

    fun deleteBookmark(bookmark: Bookmark) {
        scope.launch(Dispatchers.IO) {
            try {
                userPrefs.removeBookmark(bookmark)
                runCatching { CloudSyncRepository.getInstance(application).uploadBackup() }
            } catch (e: Exception) {
                Log.e("CastViewModel", "Erro ao remover marcador", e)
            }
        }
    }

    fun playBookmark(bookmark: Bookmark, fallbackEpisode: PodcastEpisode? = null) {
        scope.launch {
            val targetEpisode = fallbackEpisode ?: resolveEpisodeById(bookmark.episodeId) ?: return@launch
            if (PlaybackManager.getCurrentEpisodeId() == targetEpisode.id) {
                PlaybackManager.seekToMs(application, bookmark.timestampMs.toInt())
                if (!PlaybackManager.isPlaying.value) PlaybackManager.togglePlayPause(application)
            } else {
                playEpisode(targetEpisode, true, bookmark.timestampMs)
            }
        }
    }

    fun shareBookmark(context: Context, bookmark: Bookmark, fallbackEpisode: PodcastEpisode? = null) {
        val shareText = BookmarkHelper.buildBookmarkShareText(bookmark, fallbackEpisode)
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, shareText)
            putExtra(
                Intent.EXTRA_SUBJECT,
                bookmark.episodeTitle.ifBlank { fallbackEpisode?.title ?: "Marcador LydraCast" }
            )
            type = "text/plain"
        }
        startShareChooser(context, sendIntent, "Partilhar Marcador")
    }

    fun shareRecommendation(context: Context, recommendation: PodcastRecommendation, currentPosMs: Long = 0, totalDurationMs: Long = 0) {
        val displayTotal = if (totalDurationMs > 0) totalDurationMs else recommendation.fullDurationMs
        val timestampText = if (currentPosMs > 0 && displayTotal > 0) {
            "\n📍 A ouvir aos ${formatTime(currentPosMs)} de ${formatTime(displayTotal)}"
        } else if (displayTotal > 0) {
            "\n⏱️ Duração: ${formatTime(displayTotal)}"
        } else ""

        val shareText = """
            🎙️ Confira este episódio no LydraCast!
            
            📌 ${recommendation.title}
            👤 ${recommendation.author}
            $timestampText
            
            🔗 Abrir no LydraCast: https://lydracast.app/episode/${recommendation.id}
            🌎 Link original: ${recommendation.audio.ifBlank { recommendation.youtubeUrl }}
            
            #Podcast #LydraCast #${recommendation.category.replace(" ", "")}
        """.trimIndent()

        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, shareText)
            putExtra(Intent.EXTRA_SUBJECT, recommendation.title)
            type = "text/plain"
        }
        startShareChooser(context, sendIntent, "Partilhar Episódio")
    }

    fun shareEpisode(context: Context, episode: PodcastEpisode, currentPosMs: Long = 0) {
        val displayTotal = episode.fullDurationMs
        val timestampText = if (currentPosMs > 0 && displayTotal > 0) {
            "\n📍 A ouvir aos ${formatTime(currentPosMs)} de ${formatTime(displayTotal)}"
        } else if (displayTotal > 0) {
            "\n⏱️ Duração: ${formatTime(displayTotal)}"
        } else ""

        val shareText = """
            🎙️ Confira este episódio no LydraCast!
            
            📌 ${episode.title}
            👤 ${episode.creatorName}
            $timestampText
            
            🔗 Abrir no LydraCast: https://lydracast.app/episode/${episode.id}
            🌎 Link original: ${episode.audioUrl.ifBlank { episode.youtubeUrl }}
            
            #Podcast #LydraCast #${episode.topic.replace(" ", "")}
        """.trimIndent()

        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, shareText)
            putExtra(Intent.EXTRA_SUBJECT, episode.title)
            type = "text/plain"
        }
        startShareChooser(context, sendIntent, "Partilhar Episódio")
    }

    private fun startShareChooser(context: Context, sendIntent: Intent, title: String) {
        val chooser = Intent.createChooser(sendIntent, title).apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
            .onFailure {
                Log.w("CastViewModel", "Falha ao abrir partilha", it)
                Toast.makeText(context, "Nenhuma app disponível para partilhar", Toast.LENGTH_SHORT).show()
            }
    }
}
