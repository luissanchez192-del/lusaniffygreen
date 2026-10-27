package com.lusanify.music

import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Query

data class AuthRequest(val email: String, val password: String)

data class RefreshRequest(@SerializedName("refresh_token") val refreshToken: String)

data class AuthUser(val id: String?, val email: String?)

data class AuthResponse(
    @SerializedName("access_token") val accessToken: String?,
    @SerializedName("refresh_token") val refreshToken: String?,
    val user: AuthUser?
)

data class FavoriteRow(
    @SerializedName("youtube_id") val youtubeId: String,
    val title: String,
    val artist: String,
    val thumbnail: String
)

data class PlaylistRow(val id: String, val name: String)

data class NewPlaylist(val name: String)

data class PlaylistSongRow(
    @SerializedName("playlist_id") val playlistId: String,
    @SerializedName("youtube_id") val youtubeId: String,
    val title: String,
    val artist: String,
    val thumbnail: String
)

data class TrackRow(
    val id: String,
    val title: String,
    val artist: String,
    @SerializedName("storage_path") val storagePath: String,
    @SerializedName("mime_type") val mimeType: String?
)

data class NewTrack(
    val title: String,
    val artist: String,
    @SerializedName("storage_path") val storagePath: String,
    @SerializedName("size_bytes") val sizeBytes: Long,
    @SerializedName("mime_type") val mimeType: String
)

data class SignRequest(val expiresIn: Int, val paths: List<String>)

data class SignedItem(val path: String?, val signedURL: String?, val error: String?)

interface SupabaseApi {
    @GET("rest/v1/tracks?select=id,title,artist,storage_path,mime_type&order=created_at.desc")
    suspend fun tracks(@Header("Authorization") bearer: String): List<TrackRow>

    @POST("rest/v1/tracks")
    suspend fun addTrack(
        @Header("Authorization") bearer: String,
        @Body row: NewTrack,
        @Header("Prefer") prefer: String = "return=minimal"
    ): Response<Unit>

    @DELETE("rest/v1/tracks")
    suspend fun deleteTrack(
        @Header("Authorization") bearer: String,
        @Query("id") idFilter: String
    ): Response<Unit>

    // Devuelve enlaces temporales para escuchar archivos del bucket privado "music".
    @POST("storage/v1/object/sign/music")
    suspend fun signUrls(
        @Header("Authorization") bearer: String,
        @Body body: SignRequest
    ): List<SignedItem>

    @DELETE("storage/v1/object/music/{path}")
    suspend fun deleteObject(
        @Header("Authorization") bearer: String,
        @retrofit2.http.Path("path", encoded = true) path: String
    ): Response<Unit>

    @GET("rest/v1/playlists?select=id,name&order=created_at.desc")
    suspend fun playlists(@Header("Authorization") bearer: String): List<PlaylistRow>

    @POST("rest/v1/playlists")
    suspend fun createPlaylist(
        @Header("Authorization") bearer: String,
        @Body body: NewPlaylist,
        @Header("Prefer") prefer: String = "return=representation"
    ): List<PlaylistRow>

    @DELETE("rest/v1/playlists")
    suspend fun deletePlaylist(
        @Header("Authorization") bearer: String,
        @Query("id") idFilter: String
    ): Response<Unit>

    @GET("rest/v1/playlist_songs?select=youtube_id,title,artist,thumbnail&order=created_at.asc")
    suspend fun playlistSongs(
        @Header("Authorization") bearer: String,
        @Query("playlist_id") playlistFilter: String
    ): List<FavoriteRow>

    @POST("rest/v1/playlist_songs")
    suspend fun addPlaylistSong(
        @Header("Authorization") bearer: String,
        @Body row: PlaylistSongRow,
        @Query("on_conflict") onConflict: String = "playlist_id,youtube_id",
        @Header("Prefer") prefer: String = "resolution=ignore-duplicates,return=minimal"
    ): Response<Unit>

    @DELETE("rest/v1/playlist_songs")
    suspend fun removePlaylistSong(
        @Header("Authorization") bearer: String,
        @Query("playlist_id") playlistFilter: String,
        @Query("youtube_id") youtubeFilter: String
    ): Response<Unit>

    @POST("auth/v1/signup")
    suspend fun signUp(@Body body: AuthRequest): AuthResponse

    @POST("auth/v1/token?grant_type=password")
    suspend fun signIn(@Body body: AuthRequest): AuthResponse

    @POST("auth/v1/token?grant_type=refresh_token")
    suspend fun refresh(@Body body: RefreshRequest): AuthResponse

    @GET("rest/v1/favorites?select=youtube_id,title,artist,thumbnail&order=created_at.desc")
    suspend fun favorites(@Header("Authorization") bearer: String): List<FavoriteRow>

    @POST("rest/v1/favorites")
    suspend fun addFavorite(
        @Header("Authorization") bearer: String,
        @Body row: FavoriteRow,
        @Query("on_conflict") onConflict: String = "user_id,youtube_id",
        @Header("Prefer") prefer: String = "resolution=ignore-duplicates,return=minimal"
    ): Response<Unit>

    @DELETE("rest/v1/favorites")
    suspend fun removeFavorite(
        @Header("Authorization") bearer: String,
        @Query("youtube_id") youtubeIdFilter: String
    ): Response<Unit>
}

object SupabaseClient {
    val api: SupabaseApi by lazy {
        // La clave pública (publishable) va en todas las peticiones; los datos
        // quedan protegidos por las reglas de seguridad por usuario (RLS).
        val http = OkHttpClient.Builder()
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("apikey", BuildConfig.SUPABASE_KEY)
                        .build()
                )
            }
            .build()
        Retrofit.Builder()
            .baseUrl(BuildConfig.SUPABASE_URL + "/")
            .client(http)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(SupabaseApi::class.java)
    }
}
