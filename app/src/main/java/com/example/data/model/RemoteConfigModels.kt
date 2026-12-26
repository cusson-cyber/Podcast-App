package com.example.data.model

import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName

@IgnoreExtraProperties
data class AppEndpointsDto(
    @get:PropertyName("apple_itunes_base_url")
    @set:PropertyName("apple_itunes_base_url")
    var apple_itunes_base_url: String = "",
    
    @get:PropertyName("gemini_base_url")
    @set:PropertyName("gemini_base_url")
    var gemini_base_url: String = "",
    
    @get:PropertyName("youtube_search_url")
    @set:PropertyName("youtube_search_url")
    var youtube_search_url: String = "",
    
    @get:PropertyName("cobalt_api_url")
    @set:PropertyName("cobalt_api_url")
    var cobalt_api_url: String = "",
    
    @get:PropertyName("piped_instances")
    @set:PropertyName("piped_instances")
    var piped_instances: List<String> = emptyList(),

    @get:PropertyName("youtube_thumbnail_base_url")
    @set:PropertyName("youtube_thumbnail_base_url")
    var youtube_thumbnail_base_url: String = "",

    @get:PropertyName("youtube_watch_base_url")
    @set:PropertyName("youtube_watch_base_url")
    var youtube_watch_base_url: String = "",

    @get:PropertyName("youtube_oembed_url")
    @set:PropertyName("youtube_oembed_url")
    var youtube_oembed_url: String = "",

    @get:PropertyName("piped_api_instances")
    @set:PropertyName("piped_api_instances")
    var piped_api_instances: List<String> = emptyList(),

    @get:PropertyName("piped_latest_version_path")
    @set:PropertyName("piped_latest_version_path")
    var piped_latest_version_path: String = ""
)

@IgnoreExtraProperties
data class CuratedRssCategoryDto(
    @get:PropertyName("categoryId")
    @set:PropertyName("categoryId")
    var categoryId: String = "",
    
    @get:PropertyName("categoryName")
    @set:PropertyName("categoryName")
    var categoryName: String = "",
    
    @get:PropertyName("rssUrls")
    @set:PropertyName("rssUrls")
    var rssUrls: List<String> = emptyList()
)
