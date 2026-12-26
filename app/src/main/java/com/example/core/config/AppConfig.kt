package com.example.core.config

object AppConfig {
    var youtubeSearchUrl = "https://www.youtube.com/results?search_query="
    var cobaltApiUrl = "https://api.cobalt.tools/api/json"
    var pipedInstances = listOf(
        "yewtu.be",
        "invidious.nerdvpn.de",
        "invidious.flokinet.to",
        "invidious.privacydev.net",
        "iv.ggtyler.dev",
        "invidious.projectsegfau.lt",
        "invidious.lunar.icu"
    )
    var youtubeThumbnailBaseUrl = "https://i.ytimg.com/vi/"
    var youtubeWatchBaseUrl = "https://www.youtube.com/watch?v="
    var youtubeOembedUrl = "https://www.youtube.com/oembed?url="
    var pipedApiInstances = listOf(
        "https://pipedapi.kavin.rocks/streams/",
        "https://api.piped.yt/streams/",
        "https://pipedapi.tokhmi.xyz/streams/"
    )
    var appleItunesBaseUrl = "https://itunes.apple.com/"
    var geminiBaseUrl = "https://generativelanguage.googleapis.com/"
    var pipedLatestVersionPath = "latest_version?id="
}
