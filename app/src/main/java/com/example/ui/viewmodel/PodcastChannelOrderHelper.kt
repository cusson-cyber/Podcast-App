package com.example.ui.viewmodel

object PodcastChannelOrderHelper {
    fun computeReorderedFeedUrls(
        visibleFeedUrls: List<String>,
        allSubscribedFeedUrls: List<String>,
        existingCustomOrder: List<String>,
        fromFeedUrl: String,
        toFeedUrl: String
    ): List<String> {
        if (fromFeedUrl == toFeedUrl || fromFeedUrl.isBlank() || toFeedUrl.isBlank()) {
            return existingCustomOrder
        }
        val subscribedSet = allSubscribedFeedUrls.toSet()
        val visibleSet = visibleFeedUrls.toSet()
        val baseOrder = buildList {
            existingCustomOrder.forEach { if (it in subscribedSet && it !in this) add(it) }
            visibleFeedUrls.forEach { if (it in subscribedSet && it !in this) add(it) }
            allSubscribedFeedUrls.forEach { if (it !in this) add(it) }
        }
        val currentVisible = baseOrder.filter { it in visibleSet }.toMutableList()
        val fromIdx = currentVisible.indexOf(fromFeedUrl)
        val toIdx = currentVisible.indexOf(toFeedUrl)
        if (fromIdx == -1 || toIdx == -1 || fromIdx == toIdx) return baseOrder
        val moved = currentVisible.removeAt(fromIdx)
        currentVisible.add(toIdx, moved)

        val visibleIterator = currentVisible.iterator()
        return baseOrder.map { url ->
            if (url in visibleSet && visibleIterator.hasNext()) visibleIterator.next() else url
        }
    }
}
