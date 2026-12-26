package com.example.ui.screens

import com.example.data.database.PodcastEpisode

typealias PlaybackState = com.example.ui.components.PlaybackState

fun parseDurationToMinutes(duration: String): Float =
    com.example.ui.components.parseDurationToMinutes(duration)

fun resolvePlaybackState(episode: PodcastEpisode): PlaybackState =
    com.example.ui.components.resolvePlaybackState(episode)

fun resolvePlaybackState(
    episode: PodcastEpisode,
    completedEpisodeIds: Set<String>
): PlaybackState = com.example.ui.components.resolvePlaybackState(episode, completedEpisodeIds)

fun formatShortDate(pubDateMs: Long): String =
    com.example.ui.components.formatShortDate(pubDateMs)

internal enum class EpisodeStatusFilter(val label: String) {
    ALL("Todos"),
    UNPLAYED("Não ouvidos"),
    IN_PROGRESS("Em curso"),
    COMPLETED("Ouvidos"),
    ARCHIVED("Arquivados")
}

internal enum class EpisodeSortOrder(val label: String) {
    NEWEST("Mais recentes"),
    OLDEST("Mais antigos")
}
