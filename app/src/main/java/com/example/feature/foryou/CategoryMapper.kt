package com.example.feature.foryou

import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

data class CategorySearchSpec(
    val canonicalCategory: String,
    val ptTerms: List<String>,
    val enTerms: List<String>,
    val frTerms: List<String>
)

private data class KeywordMatcher(
    val clean: String,
    val boundaryRegex: Regex,
    val allowSubstring: Boolean
)

object CategoryMapper {

    private const val MAX_CACHE_ENTRIES = 512

    private val COMBINING_MARKS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s-]")
    private val WHITESPACE_REGEX = Regex("\\s+")

    private val normalizeRawCache = ConcurrentHashMap<String, String>()
    private val normalizeKeyCache = ConcurrentHashMap<String, String>()
    private val mapGenreCache = ConcurrentHashMap<String, String>()

    val guaranteedForYouChips: List<String>
        get() = CategoryMapperCatalog.guaranteedForYouChips

    private val precompiledMatchersByKey: Map<String, List<KeywordMatcher>> =
        CategoryMapperCatalog.strictKeywordsByKey.mapValues { (_, keywords) -> compileMatchers(keywords) }

    private val precompiledEducacaoPrimaryMatchers: List<KeywordMatcher> = compileMatchers(
        listOf("aprendizagem", "learning", "universidade", "ciencia", "science", "pedagogia")
    )

    private val orderedKeyMatchers: List<Pair<String, List<KeywordMatcher>>> =
        CategoryMapperCatalog.orderedKeys.map { key -> key to precompiledMatchersByKey[key].orEmpty() }

    private val genericTopicTokens = setOf("podcast", "geral", "general", "outros", "imported", "inscrito")

    private fun compileMatchers(keywords: List<String>): List<KeywordMatcher> =
        keywords.mapNotNull { kw ->
            val cleanKw = computeNormalizeRaw(kw)
            if (cleanKw.isBlank()) null
            else KeywordMatcher(
                clean = cleanKw,
                boundaryRegex = Regex("(^|\\s)${Regex.escape(cleanKw)}(\\s|$)"),
                allowSubstring = cleanKw.length >= 5
            )
        }

    fun mergeCategories(sheetCategories: List<String>): List<String> {
        val result = guaranteedForYouChips.toMutableList()
        val existingKeys = result.map { normalize(it) }.toMutableSet()
        sheetCategories.forEach { raw ->
            val clean = raw.trim()
            if (clean.isBlank() || clean.equals("Todos", ignoreCase = true)) return@forEach
            val key = normalize(clean)
            if (key.isNotBlank() && existingKeys.add(key)) {
                result.add(clean)
            }
        }
        return result
    }

    fun map(genre: String?): String {
        if (genre.isNullOrBlank()) return "Sociedade & Cultura"
        val cacheKey = genre.trim()
        mapGenreCache[cacheKey]?.let { return it }

        val norm = normalizeRaw(cacheKey)
        val mapped = when {
            containsAnyMatcher(norm, precompiledMatchersByKey["aprender_ingles"].orEmpty()) -> "Aprender Inglês"
            containsAnyMatcher(norm, precompiledMatchersByKey["aprender_frances"].orEmpty()) -> "Aprender francês"
            containsAnyMatcher(norm, precompiledMatchersByKey["educacao_criancas"].orEmpty()) -> "Educação & Crianças"
            containsAnyMatcher(norm, precompiledMatchersByKey["religiao"].orEmpty()) -> "Religião & Teologia"
            containsAnyMatcher(norm, precompiledMatchersByKey["financas"].orEmpty()) -> "Finanças"
            containsAnyMatcher(norm, precompiledMatchersByKey["educacao_aprendizagem"].orEmpty()) -> "Educação & Aprendizagem"
            else -> CategoryMapperCatalog.mapping.entries
                .firstOrNull { cacheKey.contains(it.key, ignoreCase = true) }?.value
                ?: "Sociedade & Cultura"
        }

        if (cacheKey.length <= 160) {
            if (mapGenreCache.size >= MAX_CACHE_ENTRIES) mapGenreCache.clear()
            mapGenreCache[cacheKey] = mapped
        }
        return mapped
    }

    fun normalize(text: String?): String {
        if (text.isNullOrBlank()) return ""
        val cacheKey = text.trim()
        normalizeKeyCache[cacheKey]?.let { return it }

        val normalized = normalizeRaw(cacheKey)
        val resolved = orderedKeyMatchers.firstOrNull { (_, matchers) ->
            containsAnyMatcher(normalized, matchers)
        }?.first ?: normalized

        if (cacheKey.length <= 160) {
            if (normalizeKeyCache.size >= MAX_CACHE_ENTRIES) normalizeKeyCache.clear()
            normalizeKeyCache[cacheKey] = resolved
        }
        return resolved
    }

    fun matches(
        itemTopicOrCategory: String?,
        filterCategory: String?,
        secondaryText: String? = null
    ): Boolean {
        if (filterCategory.isNullOrBlank() || filterCategory.equals("Todos", ignoreCase = true)) return true
        val filterKey = normalize(filterCategory)
        if (filterKey.isBlank()) return false

        val primaryNorm = normalizeRaw(itemTopicOrCategory.orEmpty())
        val secondaryNorm = normalizeRaw(secondaryText.orEmpty())
        if (primaryNorm.isBlank() && secondaryNorm.isBlank()) return false

        val combinedNorm = when {
            primaryNorm.isBlank() -> secondaryNorm
            secondaryNorm.isBlank() -> primaryNorm
            else -> "$primaryNorm $secondaryNorm"
        }

        // Isolate kids vs general education strictly
        if (filterKey == "educacao_aprendizagem" &&
            containsAnyMatcher(combinedNorm, precompiledMatchersByKey["educacao_criancas"].orEmpty()) &&
            !containsAnyMatcher(primaryNorm, precompiledEducacaoPrimaryMatchers)
        ) {
            return false
        }

        val itemKey = normalize(itemTopicOrCategory)
        if (itemKey == filterKey) return true

        val targetMatchers = precompiledMatchersByKey[filterKey]
        if (targetMatchers != null) {
            if (containsAnyMatcher(primaryNorm, targetMatchers)) return true
            val isBroadLanguageParent = (filterKey == "aprender_ingles" || filterKey == "aprender_frances") &&
                itemKey == "educacao_aprendizagem"
            val isGenericTopic = primaryNorm.isBlank() || primaryNorm in genericTopicTokens || isBroadLanguageParent
            if (isGenericTopic && secondaryNorm.isNotBlank() && containsAnyMatcher(secondaryNorm, targetMatchers)) {
                return true
            }
            return false
        }

        return primaryNorm.contains(filterKey) || filterKey.contains(primaryNorm)
    }

    fun searchTermsForCategory(category: String): CategorySearchSpec {
        if (category.isBlank() || category.equals("Todos", ignoreCase = true)) {
            return CategorySearchSpec(
                canonicalCategory = "Todos",
                ptTerms = listOf("podcast notícias cultura", "conversas histórias"),
                enTerms = listOf("podcast news culture", "daily stories science"),
                frTerms = listOf("podcast actualités culture", "histoire société")
            )
        }
        return CategoryMapperCatalog.searchTermsForKey(normalize(category), category)
    }

    private fun normalizeRaw(text: String): String {
        if (text.isEmpty()) return ""
        if (text.length <= 240) {
            normalizeRawCache[text]?.let { return it }
        }
        val computed = computeNormalizeRaw(text)
        if (text.length <= 240) {
            if (normalizeRawCache.size >= MAX_CACHE_ENTRIES) normalizeRawCache.clear()
            normalizeRawCache[text] = computed
        }
        return computed
    }

    private fun computeNormalizeRaw(text: String): String {
        val needsUnicodeNorm = text.any { it.code > 127 }
        val base = if (needsUnicodeNorm) {
            Normalizer.normalize(text, Normalizer.Form.NFD).replace(COMBINING_MARKS_REGEX, "")
        } else {
            text
        }
        return base
            .lowercase()
            .replace(NON_ALNUM_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    private fun containsAnyMatcher(normalizedText: String, matchers: List<KeywordMatcher>): Boolean {
        if (normalizedText.isBlank()) return false
        for (i in matchers.indices) {
            val matcher = matchers[i]
            if (matcher.allowSubstring && normalizedText.contains(matcher.clean)) return true
            if (matcher.boundaryRegex.containsMatchIn(normalizedText)) return true
        }
        return false
    }

    val all: List<String> get() = guaranteedForYouChips.drop(1)
}
