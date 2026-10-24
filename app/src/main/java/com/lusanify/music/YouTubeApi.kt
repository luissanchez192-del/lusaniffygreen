package com.lusanify.music

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

data class Song(
    val youtubeId: String,
    val title: String,
    val artist: String,
    val thumbnail: String
)

data class SearchResponse(val items: List<SearchItem> = emptyList())
data class SearchItem(val id: VideoId?, val snippet: Snippet?)
data class VideoId(val videoId: String?)
data class Snippet(val title: String?, val channelTitle: String?, val thumbnails: Thumbnails?)
data class Thumbnails(val medium: Thumb?)
data class Thumb(val url: String?)

data class VideosResponse(val items: List<VideoItem> = emptyList())
data class VideoItem(val id: String?, val snippet: Snippet?, val status: VideoStatus?)
data class VideoStatus(val embeddable: Boolean?)

interface YouTubeApi {
    // Cada búsqueda cuesta 100 unidades de la cuota diaria gratuita (10,000).
    @GET("youtube/v3/search")
    suspend fun search(
        @Query("q") query: String,
        @Query("key") key: String,
        @Query("part") part: String = "snippet",
        @Query("type") type: String = "video",
        @Query("videoCategoryId") category: String? = "10",
        @Query("videoEmbeddable") embeddable: String = "true",
        @Query("maxResults") maxResults: Int = 20,
        @Query("eventType") eventType: String? = null
    ): SearchResponse

    // Los videos más populares de la categoría Música cuestan solo 1 unidad de cuota.
    @GET("youtube/v3/videos")
    suspend fun trending(
        @Query("key") key: String,
        @Query("part") part: String = "snippet,status",
        @Query("chart") chart: String = "mostPopular",
        @Query("videoCategoryId") category: String = "10",
        @Query("regionCode") region: String = "MX",
        @Query("maxResults") maxResults: Int = 25
    ): VideosResponse
}

object YouTubeClient {
    val api: YouTubeApi by lazy {
        Retrofit.Builder()
            .baseUrl("https://www.googleapis.com/")
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(YouTubeApi::class.java)
    }
}
