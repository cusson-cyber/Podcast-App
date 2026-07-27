package com.example.data.repository

import com.example.data.database.Podcast
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class FavoriteRepository {
    private val _favorites = MutableStateFlow<List<Podcast>>(emptyList())
    val favorites: StateFlow<List<Podcast>> = _favorites.asStateFlow()

    fun addFavorite(podcast: Podcast) {
        _favorites.update { it + podcast }
    }

    fun removeFavorite(podcastId: String) {
        _favorites.update { it.filterNot { it.id == podcastId } }
    }

    fun isFavorite(podcastId: String): Boolean {
        return _favorites.value.any { it.id == podcastId }
    }

    fun getAllFavorites(): List<Podcast> {
        return _favorites.value
    }
}
