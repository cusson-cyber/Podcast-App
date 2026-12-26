package com.example.data.api

import com.example.core.config.AppConfig
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.squareup.moshi.Moshi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import com.example.data.network.NetworkClient


@JsonClass(generateAdapter = true)
data class ApplePodcastResult(
    @param:Json(name = "trackId") val trackId: Long = 0L,
    @param:Json(name = "collectionName") val collectionName: String? = "",
    @param:Json(name = "trackName") val trackName: String? = "",
    @param:Json(name = "artistName") val artistName: String? = "",
    @param:Json(name = "artworkUrl600") val artworkUrl: String? = null,
    @param:Json(name = "feedUrl") val feedUrl: String? = null,
    @param:Json(name = "previewUrl") val previewUrl: String? = null,
    @param:Json(name = "primaryGenreName") val primaryGenreName: String? = null,
    @param:Json(name = "country") val country: String? = null,
    @param:Json(name = "releaseDate") val releaseDate: String? = null
)

@JsonClass(generateAdapter = true)
data class ApplePodcastResponse(
    @param:Json(name = "results") val results: List<ApplePodcastResult> = emptyList()
)

interface ApplePodcastApiService {
    @GET("search")
    suspend fun searchPodcasts(
        @Query("term") term: String,
        @Query("media") media: String = "podcast",
        @Query("limit") limit: Int = 200,
        @Query("lang") lang: String = "pt_br",
        @Query("country") country: String = "BR"
    ): ApplePodcastResponse
}

object ApplePodcastClient {
    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    private val dynamicClient = DynamicRetrofitClient(
        serviceClass = ApplePodcastApiService::class.java,
        externalUrlReader = { AppConfig.appleItunesBaseUrl },
        externalUrlWriter = { AppConfig.appleItunesBaseUrl = it },
        fallbackUrl = "https://itunes.apple.com/",
        baseOkHttpClient = NetworkClient.okHttpClient,
        converterFactory = MoshiConverterFactory.create(moshi)
    )

    val currentBaseUrl: String
        get() {
            // Sincroniza caso AppConfig tenha sido atualizado diretamente
            dynamicClient.getRetrofit()
            return dynamicClient.currentBaseUrl
        }

    fun setBaseUrl(url: String): Boolean = dynamicClient.setBaseUrl(url)

    internal fun currentRetrofitBaseUrl(): String = dynamicClient.getRetrofit().baseUrl().toString()

    val apiService: ApplePodcastApiService
        get() = dynamicClient.getService()

    val targetRegions = listOf("PT", "BR", "AO", "US", "GB")

    suspend fun searchMultiRegion(term: String, limitPerRegion: Int = 200): List<ApplePodcastResult> = withContext(Dispatchers.IO) {
        val jobs = targetRegions.map { countryCode ->
            async {
                try {
                    val lang = if (countryCode == "US" || countryCode == "GB") "en_us" else "pt_pt"
                    val response = apiService.searchPodcasts(
                        term = term,
                        limit = limitPerRegion,
                        country = countryCode,
                        lang = lang
                    )
                    // Attach country code to results
                    response.results.map { it.copy(country = countryCode) }
                } catch (e: Exception) {
                    emptyList()
                }
            }
        }
        val results = jobs.awaitAll().flatten()
        results.distinctBy { if (it.feedUrl.isNullOrBlank()) it.trackId.toString() else it.feedUrl }
    }
}
