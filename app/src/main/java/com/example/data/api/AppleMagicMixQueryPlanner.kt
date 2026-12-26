package com.example.data.api

import java.text.Normalizer
import java.util.Locale

object AppleMagicMixQueryPlanner {

    data class QueryPlan(
        val queries: List<String>,
        val countries: List<String>,
        val topicTokens: List<String>,
        val languageTokens: List<String>,
        val targetLanguageLabel: String,
        val isBroadDiscovery: Boolean
    )

    private val stopWords = setOf(
        "a", "as", "o", "os", "um", "uma", "uns", "umas", "de", "do", "da", "dos", "das",
        "em", "no", "na", "nos", "nas", "para", "por", "com", "sem", "sobre", "entre",
        "e", "ou", "que", "como", "quero", "queria", "gostaria", "preciso", "me", "meu", "minha",
        "episodio", "episodios", "podcast", "podcasts", "programa", "programas", "falar",
        "ouvir", "escutar", "mix", "playlist", "sugere", "sugestoes", "recomenda", "recomendacoes",
        "the", "and", "for", "with", "about", "how", "to", "in", "on", "of", "episode", "episodes",
        "show", "shows", "speak", "talk", "les", "des", "pour", "sur", "dans", "avec"
    )

    private val learningWords = setOf(
        "aprender", "aprendizagem", "estudar", "praticar", "treinar", "iniciante", "iniciantes",
        "vocabulario", "conversacao", "idioma", "lingua", "fluencia", "aula", "aulas",
        "learn", "learning", "study", "practice", "beginner", "vocabulary", "conversation",
        "language", "apprendre", "parler", "debutant", "vocabulaire", "cours"
    )

    private data class LanguageProfile(
        val label: String,
        val triggers: Set<String>,
        val countries: List<String>,
        val tokens: List<String>,
        val learnPrefix: String,
        val extraLearnQuery: String
    )

    private val languageProfiles = listOf(
        LanguageProfile(
            label = "Francês",
            triggers = setOf("frances", "francais", "french", "franca", "france"),
            countries = listOf("FR", "CA", "US"),
            tokens = listOf("français", "francais", "french", "france", "parler", "apprendre"),
            learnPrefix = "apprendre français",
            extraLearnQuery = "french"
        ),
        LanguageProfile(
            label = "Inglês",
            triggers = setOf("ingles", "english", "eua", "usa", "britanico"),
            countries = listOf("US", "GB"),
            tokens = listOf("english", "esl", "learn english", "british", "american"),
            learnPrefix = "learn english",
            extraLearnQuery = "english"
        ),
        LanguageProfile(
            label = "Espanhol",
            triggers = setOf("espanhol", "espanol", "spanish", "espanha", "castelhano"),
            countries = listOf("ES", "MX", "US"),
            tokens = listOf("español", "espanol", "spanish", "hablar", "aprender"),
            learnPrefix = "aprender español",
            extraLearnQuery = "spanish"
        ),
        LanguageProfile(
            label = "Português",
            triggers = setOf("portugues", "portuguese", "portugal", "brasil", "angola", "palop"),
            countries = listOf("PT", "BR"),
            tokens = listOf("português", "portugues", "portugal", "brasil", "lusofonia"),
            learnPrefix = "aprender português",
            extraLearnQuery = "português"
        ),
        LanguageProfile(
            label = "Alemão",
            triggers = setOf("alemao", "german", "deutsch", "alemanha"),
            countries = listOf("DE", "US"),
            tokens = listOf("deutsch", "german", "lernen"),
            learnPrefix = "deutsch lernen",
            extraLearnQuery = "german"
        ),
        LanguageProfile(
            label = "Italiano",
            triggers = setOf("italiano", "italian", "italia"),
            countries = listOf("IT", "US"),
            tokens = listOf("italiano", "italian", "imparare"),
            learnPrefix = "imparare italiano",
            extraLearnQuery = "italian"
        )
    )

    private data class TopicTranslation(
        val triggers: Set<String>,
        val byLanguage: Map<String, List<String>>,
        val fallbackTerms: List<String>
    )

    private val topicDictionary = listOf(
        TopicTranslation(
            triggers = setOf("cozinha", "cozinhar", "culinaria", "gastronomia", "receita", "receitas", "comida", "chef", "cooking", "food", "cuisine"),
            byLanguage = mapOf(
                "Francês" to listOf("cuisine", "gastronomie", "recettes", "cooking"),
                "Inglês" to listOf("cooking", "culinary", "food", "kitchen"),
                "Espanhol" to listOf("cocina", "gastronomia", "recetas"),
                "Português" to listOf("culinária", "gastronomia", "cozinha"),
                "Alemão" to listOf("kochen", "küche"),
                "Italiano" to listOf("cucina", "gastronomia")
            ),
            fallbackTerms = listOf("culinária", "gastronomia", "cooking", "cuisine")
        ),
        TopicTranslation(
            triggers = setOf("tecnologia", "tech", "ia", "programacao", "software", "inovacao", "computacao", "cyber"),
            byLanguage = mapOf(
                "Francês" to listOf("technologie", "intelligence artificielle", "tech"),
                "Inglês" to listOf("technology", "ai", "software"),
                "Espanhol" to listOf("tecnologia", "inteligencia artificial"),
                "Português" to listOf("tecnologia", "inteligência artificial", "inovação")
            ),
            fallbackTerms = listOf("tecnologia", "technology", "ai")
        ),
        TopicTranslation(
            triggers = setOf("ciencia", "fisica", "biologia", "astronomia", "espaco", "neurociencia", "science"),
            byLanguage = mapOf(
                "Francês" to listOf("science", "vulgarisation scientifique"),
                "Inglês" to listOf("science", "physics", "biology"),
                "Português" to listOf("ciência", "astronomia", "science")
            ),
            fallbackTerms = listOf("ciência", "science")
        ),
        TopicTranslation(
            triggers = setOf("historia", "history", "civilizacao", "guerra", "imperio", "patrimonio"),
            byLanguage = mapOf(
                "Francês" to listOf("histoire", "culture"),
                "Inglês" to listOf("history"),
                "Espanhol" to listOf("historia"),
                "Português" to listOf("história", "history")
            ),
            fallbackTerms = listOf("história", "history")
        ),
        TopicTranslation(
            triggers = setOf("negocios", "economia", "financas", "empreendedorismo", "investimentos", "business"),
            byLanguage = mapOf(
                "Francês" to listOf("économie", "business", "entrepreneuriat"),
                "Inglês" to listOf("business", "finance", "economics"),
                "Português" to listOf("negócios", "economia", "finanças")
            ),
            fallbackTerms = listOf("economia", "negócios", "business")
        ),
        TopicTranslation(
            triggers = setOf("saude", "medicina", "nutricao", "mental", "psicologia", "meditacao", "fitness", "health"),
            byLanguage = mapOf(
                "Francês" to listOf("santé", "nutrition", "psychologie"),
                "Inglês" to listOf("health", "nutrition", "psychology"),
                "Português" to listOf("saúde", "bem-estar", "psicologia")
            ),
            fallbackTerms = listOf("saúde", "psicologia", "health")
        ),
        TopicTranslation(
            triggers = setOf("viagem", "viagens", "turismo", "travel", "voyage"),
            byLanguage = mapOf(
                "Francês" to listOf("voyage", "tourisme"),
                "Inglês" to listOf("travel"),
                "Espanhol" to listOf("viajes"),
                "Português" to listOf("viagens", "travel")
            ),
            fallbackTerms = listOf("viagens", "travel")
        ),
        TopicTranslation(
            triggers = setOf("cinema", "filmes", "series", "teatro", "arte", "musica", "literatura", "livros"),
            byLanguage = mapOf(
                "Francês" to listOf("cinéma", "culture", "littérature", "musique"),
                "Inglês" to listOf("cinema", "arts", "literature", "music"),
                "Português" to listOf("cinema", "cultura", "literatura", "música")
            ),
            fallbackTerms = listOf("cultura", "cinema", "música")
        ),
        TopicTranslation(
            triggers = setOf("noticias", "atualidade", "jornalismo", "mundo", "geopolitica", "news"),
            byLanguage = mapOf(
                "Francês" to listOf("actualités", "géopolitique", "journal"),
                "Inglês" to listOf("news", "world", "geopolitics"),
                "Português" to listOf("notícias", "geopolítica", "atualidade")
            ),
            fallbackTerms = listOf("notícias", "geopolítica", "news")
        )
    )

    fun normalizeAscii(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }

    fun plan(
        rawPrompt: String,
        userTopics: Set<String> = emptySet(),
        userLanguages: Set<String> = emptySet(),
        aiQueries: List<String> = emptyList(),
        aiCountries: List<String> = emptyList()
    ): QueryPlan {
        val trimmed = rawPrompt.trim()
        val cleanAiQueries = aiQueries.map { it.trim() }.filter { it.length >= 3 }.distinct()
        val cleanAiCountries = aiCountries.map { it.trim().uppercase(Locale.ROOT) }
            .filter { it.length == 2 }.distinct()

        if (trimmed.isBlank()) {
            val baseTopics = userTopics.map { it.trim() }.filter { it.length >= 3 }.take(3)
            val fallbackBroad = listOf("tecnologia inovação", "história ciência", "cultura literatura", "notícias mundo")
            val broadQueries = (cleanAiQueries + baseTopics + fallbackBroad).distinct().take(5)
            val broadCountries = inferCountriesFromUserLanguages(userLanguages, cleanAiCountries)
            return QueryPlan(
                queries = broadQueries,
                countries = broadCountries,
                topicTokens = broadQueries.flatMap { tokenize(it) }.distinct(),
                languageTokens = emptyList(),
                targetLanguageLabel = userLanguages.firstOrNull().orEmpty().ifBlank { "Todas" },
                isBroadDiscovery = true
            )
        }

        val normalized = normalizeAscii(trimmed)
        val rawTokens = normalized.split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        val matchedLanguage = languageProfiles.firstOrNull { profile ->
            rawTokens.any { it in profile.triggers }
        }
        val hasLearningIntent = rawTokens.any { it in learningWords }

        val meaningfulTokens = rawTokens.filter { token ->
            token.length >= 3 &&
                token !in stopWords &&
                token !in learningWords &&
                (matchedLanguage == null || token !in matchedLanguage.triggers)
        }.distinct()

        val matchedTopicEntries = topicDictionary.filter { entry ->
            rawTokens.any { it in entry.triggers }
        }

        val localizedTopicTerms = buildList {
            matchedTopicEntries.forEach { entry ->
                if (matchedLanguage != null) {
                    addAll(entry.byLanguage[matchedLanguage.label].orEmpty())
                }
                addAll(entry.fallbackTerms)
            }
            addAll(meaningfulTokens)
        }.distinct()

        val derivedQueries = linkedSetOf<String>()
        cleanAiQueries.forEach { derivedQueries.add(it) }

        val primaryTopic = localizedTopicTerms.firstOrNull().orEmpty()
        val secondaryTopic = localizedTopicTerms.getOrNull(1).orEmpty()

        if (matchedLanguage != null) {
            if (primaryTopic.isNotBlank()) {
                if (hasLearningIntent) {
                    derivedQueries.add("${matchedLanguage.learnPrefix} $primaryTopic")
                    derivedQueries.add("${matchedLanguage.extraLearnQuery} $primaryTopic")
                }
                derivedQueries.add("$primaryTopic ${matchedLanguage.tokens.first()}")
                if (secondaryTopic.isNotBlank() && secondaryTopic != primaryTopic) {
                    derivedQueries.add("$secondaryTopic ${matchedLanguage.tokens.first()}")
                }
            }
            if (hasLearningIntent) {
                derivedQueries.add(matchedLanguage.learnPrefix)
            } else if (derivedQueries.isEmpty()) {
                derivedQueries.add(matchedLanguage.tokens.first())
            }
        } else {
            if (localizedTopicTerms.isNotEmpty()) {
                derivedQueries.add(localizedTopicTerms.take(2).joinToString(" "))
            }
            if (meaningfulTokens.isNotEmpty()) {
                derivedQueries.add(meaningfulTokens.take(3).joinToString(" "))
            }
            if (hasLearningIntent && primaryTopic.isNotBlank()) {
                derivedQueries.add("aprender $primaryTopic")
            }
        }

        if (derivedQueries.isEmpty()) {
            derivedQueries.add(trimmed.take(60))
        }

        val finalCountries = (cleanAiCountries + (matchedLanguage?.countries ?: inferCountriesFromUserLanguages(userLanguages, emptyList())))
            .distinct()
            .take(3)
            .ifEmpty { listOf("PT", "BR", "US") }

        val topicTokens = (localizedTopicTerms + meaningfulTokens + cleanAiQueries.flatMap { tokenize(it) })
            .map { normalizeAscii(it) }
            .filter { it.length >= 3 && it !in stopWords }
            .distinct()

        val languageTokens = buildList {
            if (matchedLanguage != null) addAll(matchedLanguage.tokens)
            if (hasLearningIntent) addAll(listOf("learn", "apprendre", "aprender", "vocabulaire", "vocabulary"))
        }.map { normalizeAscii(it) }.distinct()

        return QueryPlan(
            queries = derivedQueries.take(6).toList(),
            countries = finalCountries,
            topicTokens = topicTokens,
            languageTokens = languageTokens,
            targetLanguageLabel = matchedLanguage?.label ?: userLanguages.firstOrNull().orEmpty().ifBlank { "Português" },
            isBroadDiscovery = false
        )
    }

    private fun inferCountriesFromUserLanguages(userLanguages: Set<String>, aiCountries: List<String>): List<String> {
        if (aiCountries.isNotEmpty()) return aiCountries.take(3)
        val joined = normalizeAscii(userLanguages.joinToString(" "))
        return when {
            joined.contains("frances") || joined.contains("french") -> listOf("FR", "CA", "US")
            joined.contains("ingles") || joined.contains("english") -> listOf("US", "GB")
            joined.contains("espanhol") || joined.contains("spanish") -> listOf("ES", "MX")
            else -> listOf("PT", "BR", "US")
        }
    }

    private fun tokenize(text: String): List<String> =
        normalizeAscii(text).split(Regex("[^a-z0-9]+")).filter { it.length >= 3 && it !in stopWords }

    fun scoreShow(
        title: String,
        author: String,
        genre: String,
        country: String,
        artworkUrl: String,
        feedUrl: String,
        trackCount: Int,
        releaseDateMs: Long,
        resultRankIndex: Int,
        plan: QueryPlan,
        nowMs: Long = System.currentTimeMillis()
    ): Double {
        val normTitle = normalizeAscii(title)
        val normAuthor = normalizeAscii(author)
        val normGenre = normalizeAscii(genre)

        var score = 0.0
        var topicHits = 0
        for (token in plan.topicTokens) {
            when {
                normTitle.contains(token) -> {
                    score += 6.0
                    topicHits++
                }
                normAuthor.contains(token) || normGenre.contains(token) -> {
                    score += 3.0
                    topicHits++
                }
            }
        }

        var langHits = 0
        for (token in plan.languageTokens) {
            if (normTitle.contains(token) || normAuthor.contains(token) || normGenre.contains(token)) {
                score += 3.5
                langHits++
            }
        }

        if (topicHits > 0 && langHits > 0) score += 6.0
        if (country.uppercase(Locale.ROOT) in plan.countries) score += 2.0
        if (artworkUrl.isNotBlank()) score += 1.5
        if (feedUrl.isNotBlank()) score += 1.5
        if (trackCount >= 5) score += 1.5
        score += recencyScore(releaseDateMs, nowMs)
        score += (1.5 - resultRankIndex * 0.05).coerceAtLeast(0.0)
        return score
    }

    fun scoreEpisode(
        title: String,
        showTitle: String,
        description: String,
        genre: String,
        country: String,
        artworkUrl: String,
        durationMs: Long,
        releaseDateMs: Long,
        resultRankIndex: Int,
        plan: QueryPlan,
        nowMs: Long = System.currentTimeMillis()
    ): Double {
        val normTitle = normalizeAscii(title)
        val normShow = normalizeAscii(showTitle)
        val normDesc = normalizeAscii(description)
        val normGenre = normalizeAscii(genre)

        var score = 0.0
        var topicHits = 0
        for (token in plan.topicTokens) {
            when {
                normTitle.contains(token) -> {
                    score += 6.5
                    topicHits++
                }
                normShow.contains(token) -> {
                    score += 4.5
                    topicHits++
                }
                normDesc.contains(token) -> {
                    score += 3.0
                    topicHits++
                }
                normGenre.contains(token) -> {
                    score += 2.0
                    topicHits++
                }
            }
        }

        var langHits = 0
        for (token in plan.languageTokens) {
            if (normTitle.contains(token) || normShow.contains(token) || normDesc.contains(token)) {
                score += 3.5
                langHits++
            }
        }

        if (topicHits > 0 && langHits > 0) score += 7.0
        if (country.uppercase(Locale.ROOT) in plan.countries) score += 2.0
        if (artworkUrl.isNotBlank()) score += 1.5
        if (description.trim().length >= 30) score += 1.5
        if (durationMs >= 60_000L) score += 1.0
        score += recencyScore(releaseDateMs, nowMs)
        score += (1.5 - resultRankIndex * 0.04).coerceAtLeast(0.0)
        return score
    }

    fun <T> selectDiverse(
        ranked: List<T>,
        limit: Int,
        maxPerShow: Int = 2,
        showKeySelector: (T) -> String
    ): List<T> {
        if (ranked.size <= limit) return ranked
        val picked = ArrayList<T>(limit)
        val showCounts = HashMap<String, Int>()
        val overflow = ArrayList<T>()

        for (item in ranked) {
            val showKey = showKeySelector(item).lowercase(Locale.ROOT).ifBlank { "unknown" }
            val count = showCounts[showKey] ?: 0
            if (count < maxPerShow) {
                picked.add(item)
                showCounts[showKey] = count + 1
                if (picked.size >= limit) break
            } else {
                overflow.add(item)
            }
        }
        if (picked.size < limit) {
            for (item in overflow) {
                picked.add(item)
                if (picked.size >= limit) break
            }
        }
        return picked
    }

    private fun recencyScore(releaseDateMs: Long, nowMs: Long): Double {
        if (releaseDateMs <= 0L || nowMs <= releaseDateMs) return 0.0
        val ageDays = (nowMs - releaseDateMs) / 86_400_000.0
        return when {
            ageDays <= 30.0 -> 2.5
            ageDays <= 180.0 -> 1.8
            ageDays <= 365.0 -> 1.1
            ageDays <= 730.0 -> 0.5
            else -> 0.1
        }
    }
}
