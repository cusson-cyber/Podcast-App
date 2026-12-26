package com.example.data.api

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.database.PodcastChannel
import com.example.data.database.PodcastEpisode
import com.example.ui.components.MagicMixPromptCardData
import com.example.ui.components.defaultMagicMixPromptCards
import java.util.Locale

data class DynamicSuggestionsInput(
    val selectedTopics: Set<String> = emptySet(),
    val selectedLanguages: Set<String> = emptySet(),
    val likedEpisodeIds: Set<String> = emptySet(),
    val historyEpisodes: List<PodcastEpisode> = emptyList(),
    val subscribedChannels: List<PodcastChannel> = emptyList(),
    val allEpisodes: List<PodcastEpisode> = emptyList(),
    val trendingApplePodcasts: List<ApplePodcastResult> = emptyList(),
    val maxCards: Int = 12
)

object MagicMixDynamicSuggestionsBuilder {

    fun buildSuggestions(input: DynamicSuggestionsInput): List<MagicMixPromptCardData> {
        val result = ArrayList<MagicMixPromptCardData>(input.maxCards)
        val seenKeys = HashSet<String>()
        val langHint = preferredLanguageHint(input.selectedLanguages)

        fun tryAdd(card: MagicMixPromptCardData, dedupeKey: String): Boolean {
            if (result.size >= input.maxCards) return false
            val normalized = normalizeKey(dedupeKey)
            if (normalized.isBlank() || !seenKeys.add(normalized)) return false
            result.add(card)
            return true
        }

        // 1. Signal: O que o utilizador mais ouve (histórico e episódios reproduzidos)
        val listeningPool = (input.historyEpisodes + input.allEpisodes.filter {
            it.lastPlayedTimestamp > 0L || it.playbackPositionMs > 0L || it.isListened
        }).distinctBy { it.id }

        val topShows = rankCreatorsByListening(listeningPool, input.likedEpisodeIds)
        topShows.take(2).forEachIndexed { idx, (creatorName, topic) ->
            val topicSuffix = topic.takeIf { isMeaningfulTopic(it) }?.let { " sobre $it" }.orEmpty()
            tryAdd(
                MagicMixPromptCardData(
                    id = "most_listened_show_$idx",
                    title = "Estilo $creatorName",
                    subtitle = "Porque ouve bastante $creatorName",
                    badge = "Mais ouvido",
                    prompt = "episodios e programas parecidos com $creatorName$topicSuffix $langHint".trim(),
                    assistantQuestion = "Sugere episódios e podcasts semelhantes a $creatorName",
                    icon = Icons.Default.Headphones,
                    useAccentHighlight = true
                ),
                dedupeKey = creatorName
            )
        }

        val topListenedTopics = rankTopicsByListening(listeningPool, input.likedEpisodeIds)
        topListenedTopics.take(2).forEachIndexed { idx, topic ->
            tryAdd(
                MagicMixPromptCardData(
                    id = "most_listened_topic_$idx",
                    title = topic,
                    subtitle = "Dos temas que mais ouve",
                    badge = "Mais ouvido",
                    prompt = "$topic $langHint".trim(),
                    assistantQuestion = "Quais os melhores episódios recentes sobre $topic?",
                    icon = iconForTopic(topic),
                    useAccentHighlight = idx == 0
                ),
                dedupeKey = topic
            )
        }

        // 2. Signal: Gosto do utilizador (tópicos escolhidos, idiomas e favoritos)
        val likedTopics = input.allEpisodes
            .filter { it.id in input.likedEpisodeIds || it.isLiked }
            .map { it.topic }
            .filter { isMeaningfulTopic(it) }
        val tasteTopics = (input.selectedTopics.toList() + likedTopics)
            .map { it.trim() }
            .filter { isMeaningfulTopic(it) }
            .distinctBy { normalizeKey(it) }

        tasteTopics.take(3).forEachIndexed { idx, topic ->
            val langLabel = input.selectedLanguages.firstOrNull()?.takeIf { it.isNotBlank() }
            val subtitle = if (langLabel != null) "Do seu gosto • $langLabel" else "Baseado nos seus gostos"
            tryAdd(
                MagicMixPromptCardData(
                    id = "taste_topic_$idx",
                    title = if (langLabel != null && idx == 0 && !langLabel.equals("Português", ignoreCase = true)) {
                        "$topic em $langLabel"
                    } else {
                        topic
                    },
                    subtitle = subtitle,
                    badge = "Seu gosto",
                    prompt = "$topic $langHint".trim(),
                    assistantQuestion = "Recomenda episódios imperdíveis sobre $topic${if (langLabel != null) " em $langLabel" else ""}",
                    icon = Icons.Default.Favorite
                ),
                dedupeKey = topic
            )
        }

        // 3. Signal: Relacionado com o que tem na sua biblioteca (canais subscritos & categorias)
        val libraryChannels = input.subscribedChannels
            .filter { it.title.isNotBlank() }
            .distinctBy { normalizeKey(it.title) }
        libraryChannels.take(3).forEachIndexed { idx, channel ->
            val categoryHint = channel.category.takeIf { isMeaningfulTopic(it) }.orEmpty()
            tryAdd(
                MagicMixPromptCardData(
                    id = "library_channel_$idx",
                    title = "Como ${channel.title}",
                    subtitle = "Relacionado à sua biblioteca",
                    badge = "Na biblioteca",
                    prompt = "programas e episodios relacionados a ${channel.title} $categoryHint $langHint".trim(),
                    assistantQuestion = "Recomenda novos episódios ligados a ${channel.title}",
                    icon = Icons.Default.LibraryMusic
                ),
                dedupeKey = channel.title
            )
        }

        val libraryCategories = (input.subscribedChannels.map { it.category } + input.allEpisodes.map { it.topic })
            .map { it.trim() }
            .filter { isMeaningfulTopic(it) }
            .groupingBy { normalizeKey(it) }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .mapNotNull { entry ->
                (input.subscribedChannels.map { it.category } + input.allEpisodes.map { it.topic })
                    .firstOrNull { normalizeKey(it) == entry.key }
            }
        libraryCategories.take(2).forEachIndexed { idx, category ->
            tryAdd(
                MagicMixPromptCardData(
                    id = "library_cat_$idx",
                    title = "Mais de $category",
                    subtitle = "Temas fortes na sua biblioteca",
                    badge = "Na biblioteca",
                    prompt = "$category $langHint".trim(),
                    assistantQuestion = "Sugere episódios de $category parecidos com a minha biblioteca",
                    icon = iconForTopic(category)
                ),
                dedupeKey = category
            )
        }

        // 4. Signal: Em alta na Apple Podcasts (cruzando com o gosto quando possível)
        val tasteAndLibraryTokens = (tasteTopics + topListenedTopics + libraryCategories)
            .map { normalizeKey(it) }
            .toSet()

        val sortedTrending = input.trendingApplePodcasts
            .filter { !it.collectionName.isNullOrBlank() }
            .distinctBy { normalizeKey(it.collectionName.orEmpty()) }
            .sortedByDescending { show ->
                val genreKey = normalizeKey(show.primaryGenreName.orEmpty())
                val titleKey = normalizeKey(show.collectionName.orEmpty())
                val matchesUser = tasteAndLibraryTokens.any { token ->
                    token.isNotBlank() && (genreKey.contains(token) || titleKey.contains(token))
                }
                if (matchesUser) 1 else 0
            }

        sortedTrending.take(4).forEachIndexed { idx, show ->
            val showName = show.collectionName.orEmpty()
            val genre = show.primaryGenreName?.takeIf { isMeaningfulTopic(it) }.orEmpty()
            val matchesTaste = genre.isNotBlank() && tasteAndLibraryTokens.any {
                normalizeKey(genre).contains(it) || it.contains(normalizeKey(genre))
            }
            val title = if (genre.isNotBlank() && idx == 0) {
                "Em alta: $showName"
            } else {
                showName
            }
            tryAdd(
                MagicMixPromptCardData(
                    id = "apple_trending_$idx",
                    title = title,
                    subtitle = if (matchesTaste) "Em alta Apple • Seu gosto" else "Em alta na Apple Podcasts",
                    badge = "Em alta Apple",
                    prompt = "$showName $genre $langHint".trim(),
                    assistantQuestion = "Sugere episódios em alta como $showName",
                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                    useAccentHighlight = matchesTaste
                ),
                dedupeKey = showName
            )
        }

        // 5. Complemento suave até preencher a linha horizontal deslizável se a conta for nova
        val minTarget = minOf(input.maxCards, 8)
        if (result.size < minTarget) {
            defaultMagicMixPromptCards.forEach { fallback ->
                if (result.size >= minTarget) return@forEach
                tryAdd(
                    fallback.copy(badge = "Em destaque"),
                    dedupeKey = fallback.title
                )
            }
        }

        return result
    }

    private fun rankCreatorsByListening(
        episodes: List<PodcastEpisode>,
        likedIds: Set<String>
    ): List<Pair<String, String>> {
        if (episodes.isEmpty()) return emptyList()
        val scores = LinkedHashMap<String, Double>()
        val topicByCreator = HashMap<String, String>()
        episodes.forEachIndexed { index, ep ->
            val creator = ep.creatorName.trim()
            if (creator.isBlank() || creator.equals("Apple Podcasts", ignoreCase = true)) return@forEachIndexed
            val recencyBonus = 1.0 + (1.0 / (index + 1))
            val likedBonus = if (ep.id in likedIds || ep.isLiked) 1.5 else 0.0
            val progressBonus = if (ep.isListened || ep.playbackPositionMs > 60_000L) 1.0 else 0.3
            scores[creator] = (scores[creator] ?: 0.0) + recencyBonus + likedBonus + progressBonus
            if (!topicByCreator.containsKey(creator) && isMeaningfulTopic(ep.topic)) {
                topicByCreator[creator] = ep.topic.trim()
            }
        }
        return scores.entries
            .sortedByDescending { it.value }
            .map { it.key to (topicByCreator[it.key] ?: "") }
    }

    private fun rankTopicsByListening(
        episodes: List<PodcastEpisode>,
        likedIds: Set<String>
    ): List<String> {
        if (episodes.isEmpty()) return emptyList()
        val scores = LinkedHashMap<String, Double>()
        val displayByKey = HashMap<String, String>()
        episodes.forEachIndexed { index, ep ->
            val topic = ep.topic.trim()
            if (!isMeaningfulTopic(topic)) return@forEachIndexed
            val key = normalizeKey(topic)
            displayByKey.putIfAbsent(key, topic)
            val weight = 1.0 + (1.0 / (index + 1)) + if (ep.id in likedIds || ep.isLiked) 1.2 else 0.0
            scores[key] = (scores[key] ?: 0.0) + weight
        }
        return scores.entries
            .sortedByDescending { it.value }
            .mapNotNull { displayByKey[it.key] }
    }

    private fun preferredLanguageHint(languages: Set<String>): String {
        val first = languages.firstOrNull()?.trim().orEmpty()
        if (first.isBlank() || first.equals("Todas", ignoreCase = true)) return ""
        return "em $first"
    }

    private fun isMeaningfulTopic(raw: String?): Boolean {
        val clean = raw?.trim().orEmpty()
        if (clean.length < 2) return false
        return !clean.equals("Podcast", ignoreCase = true) &&
            !clean.equals("Podcasts", ignoreCase = true) &&
            !clean.equals("Geral", ignoreCase = true) &&
            !clean.equals("Inscrito", ignoreCase = true)
    }

    private fun normalizeKey(raw: String): String =
        raw.trim()
            .lowercase(Locale.ROOT)
            .replace(Regex("[áàâã]"), "a")
            .replace(Regex("[éèê]"), "e")
            .replace(Regex("[íìî]"), "i")
            .replace(Regex("[óòôõ]"), "o")
            .replace(Regex("[úùû]"), "u")
            .replace("ç", "c")
            .replace(Regex("[^a-z0-9]+"), " ")
            .trim()

    private fun iconForTopic(topic: String): ImageVector {
        val lower = normalizeKey(topic)
        return when {
            lower.contains("cozinha") || lower.contains("gastronom") || lower.contains("food") -> Icons.Default.Restaurant
            lower.contains("ia") || lower.contains("tecnolog") || lower.contains("tech") || lower.contains("program") -> Icons.Default.Memory
            lower.contains("espac") || lower.contains("astron") || lower.contains("cienc") -> Icons.Default.RocketLaunch
            lower.contains("histor") || lower.contains("filosof") -> Icons.Default.HistoryEdu
            lower.contains("viag") || lower.contains("cultur") || lower.contains("geopol") -> Icons.Default.Public
            lower.contains("financ") || lower.contains("negoc") || lower.contains("econom") -> Icons.AutoMirrored.Filled.TrendingUp
            else -> Icons.Default.GraphicEq
        }
    }
}
