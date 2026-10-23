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

interface SupabaseApi {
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
