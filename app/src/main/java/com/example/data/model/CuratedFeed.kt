package com.example.data.model

import com.google.firebase.Timestamp

import com.google.firebase.firestore.IgnoreExtraProperties

@IgnoreExtraProperties
data class CuratedFeed(
    var rssUrl: String = "",
    var category: String = "",
    var zones: Any? = null, // Can be List<String> or String
    var updatedAt: Timestamp? = null
) {
    fun getZonesList(): List<String> {
        return when (val z = zones) {
            is List<*> -> z.filterIsInstance<String>()
            is String -> z.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            else -> emptyList()
        }
    }
}
