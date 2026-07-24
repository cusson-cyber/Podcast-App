package com.example.data.api

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import com.squareup.moshi.Moshi

@JsonClass(generateAdapter = true)
data class ApplePodcastResult(
    @Json(name = "trackId") val trackId: Long,
    @Json(name = "collectionName") val collectionName: String,
    @Json(name = "trackName") val trackName: String,
    @Json(name = "artistName") val artistName: String,
    @Json(name = "artworkUrl600") val artworkUrl: String?,
    @Json(name = "feedUrl") val feedUrl: String?,
    @Json(name = "previewUrl") val previewUrl: String?
)

@JsonClass(generateAdapter = true)
data class ApplePodcastResponse(
    @Json(name = "results") val results: List<ApplePodcastResult>
)

interface ApplePodcastApiService {
    @GET("search")
    suspend fun searchPodcasts(
        @Query("term") term: String,
        @Query("media") media: String = "podcast",
        @Query("limit") limit: Int = 50,
        @Query("lang") lang: String = "pt_br",
        @Query("country") country: String = "BR"
    ): ApplePodcastResponse
}

object ApplePodcastClient {
    private const val BASE_URL = "https://itunes.apple.com/"

    private val moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    val apiService: ApplePodcastApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(ApplePodcastApiService::class.java)
    }
}
