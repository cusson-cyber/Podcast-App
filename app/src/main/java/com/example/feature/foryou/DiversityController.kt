package com.example.feature.foryou

object DiversityController {

    private const val MAX_PER_CATEGORY_WINDOW = 3
    private const val MAX_PER_SHOW_IN_BATCH = 2
    const val SHOW_COOLDOWN_WINDOW = 3

    private val GENERIC_AUTHORS = setOf(
        "", "autor", "autor desconhecido", "desconhecido", "podcast", "unknown", "varios", "vários"
    )

    fun normalizeShowKey(feedUrl: String?, author: String?): String {
        val url = feedUrl?.trim()?.lowercase()?.removeSuffix("/").orEmpty()
        if (url.isNotBlank()) return "url:$url"
        val auth = normalizeAuthorKey(author)
        return if (auth.isNotBlank()) "author:$auth" else ""
    }

    fun normalizeAuthorKey(author: String?): String {
        val normalized = author?.trim()?.lowercase().orEmpty()
        return if (normalized in GENERIC_AUTHORS) "" else normalized
    }

    data class DiversityState(
        val addedIds: MutableSet<String> = mutableSetOf(),
        val recentCategories: ArrayDeque<String> = ArrayDeque(16),
        val recentShows: ArrayDeque<String> = ArrayDeque(16),
        val recentAuthors: ArrayDeque<String> = ArrayDeque(16),
        val showCount: MutableMap<String, Int> = mutableMapOf(),
        val authorCount: MutableMap<String, Int> = mutableMapOf()
    )

    fun isSameAsLast(feedUrl: String?, author: String?, state: DiversityState): Boolean {
        val showKey = normalizeShowKey(feedUrl, author)
        val authorKey = normalizeAuthorKey(author)
        val lastShow = state.recentShows.lastOrNull()
        val lastAuthor = state.recentAuthors.lastOrNull()
        return (showKey.isNotBlank() && showKey == lastShow) ||
            (authorKey.isNotBlank() && authorKey == lastAuthor)
    }

    fun canAdd(
        rec: PodcastRecommendation,
        state: DiversityState,
        enforceCooldown: Boolean = true,
        enforceCategoryCap: Boolean = true
    ): Boolean {
        if (state.addedIds.contains(rec.id)) return false

        val showKey = normalizeShowKey(rec.feedUrl, rec.author)
        val authorKey = normalizeAuthorKey(rec.author)

        if (isSameAsLast(rec.feedUrl, rec.author, state)) return false

        if (enforceCooldown) {
            if (showKey.isNotBlank()) {
                if (showKey in state.recentShows.takeLast(SHOW_COOLDOWN_WINDOW)) return false
                if ((state.showCount[showKey] ?: 0) >= MAX_PER_SHOW_IN_BATCH) return false
            }
            if (authorKey.isNotBlank()) {
                if (authorKey in state.recentAuthors.takeLast(SHOW_COOLDOWN_WINDOW)) return false
                if ((state.authorCount[authorKey] ?: 0) >= MAX_PER_SHOW_IN_BATCH) return false
            }
        }

        if (enforceCategoryCap) {
            val recentCatCount = state.recentCategories.takeLast(10).count { it == rec.category }
            if (recentCatCount >= MAX_PER_CATEGORY_WINDOW) return false
        }
        return true
    }

    fun register(rec: PodcastRecommendation, state: DiversityState) {
        state.addedIds.add(rec.id)
        state.recentCategories.addLast(rec.category)
        if (state.recentCategories.size > 20) state.recentCategories.removeFirst()

        val showKey = normalizeShowKey(rec.feedUrl, rec.author)
        if (showKey.isNotBlank()) {
            state.recentShows.addLast(showKey)
            if (state.recentShows.size > 20) state.recentShows.removeFirst()
            state.showCount[showKey] = (state.showCount[showKey] ?: 0) + 1
        }

        val authorKey = normalizeAuthorKey(rec.author)
        if (authorKey.isNotBlank()) {
            state.recentAuthors.addLast(authorKey)
            if (state.recentAuthors.size > 20) state.recentAuthors.removeFirst()
            state.authorCount[authorKey] = (state.authorCount[authorKey] ?: 0) + 1
        }
    }
}
