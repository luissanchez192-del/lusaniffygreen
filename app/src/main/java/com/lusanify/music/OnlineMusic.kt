package com.lusanify.music

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

// Una canción que viene de un catálogo en línea con licencia para streaming (sin anuncios en el audio).
data class OnlineTrack(
    val id: String,
    val provider: String,
    val title: String,
    val artist: String,
    val artwork: String,
    val streamUrl: String,
    val durationSec: Int
)

private data class AudiusList(val data: List<AudiusTrack>? = null)
private data class AudiusTrack(
    val id: String? = null,
    val title: String? = null,
    val duration: Int? = null,
    val artwork: Map<String, Any?>? = null,
    val user: AudiusUser? = null,
    @SerializedName("is_streamable") val isStreamable: Boolean? = null
)
private data class AudiusUser(val name: String? = null)

private data class JamendoHeaders(val status: String? = null, @SerializedName("error_message") val errorMessage: String? = null, val code: Any? = null)
private data class JamendoList(val headers: JamendoHeaders? = null, val results: List<JamendoTrack>? = null)
private data class JamendoTrack(
    val id: String? = null,
    val name: String? = null,
    val duration: Int? = null,
    @SerializedName("artist_name") val artistName: String? = null,
    val image: String? = null,
    val audio: String? = null
)

// Proveedores principales: Audius (sin clave) y Jamendo (necesita JAMENDO_CLIENT_ID gratuito).
object OnlineMusic {
    const val AUDIUS = "Audius"
    const val JAMENDO = "Jamendo"

    private const val APP_NAME = "sonify"
    private val audiusHosts = listOf("https://api.audius.co", "https://discoveryprovider.audius.co")
    private val gson = Gson()

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }
    private val noRedirect: OkHttpClient by lazy {
        http.newBuilder().followRedirects(false).followSslRedirects(false).build()
    }

    val jamendoEnabled: Boolean get() = BuildConfig.JAMENDO_CLIENT_ID.isNotBlank()

    private fun get(url: String): String {
        val builder = Request.Builder().url(url).header("Accept", "application/json")
        if (url.contains("audius.co") && BuildConfig.AUDIUS_API_KEY.isNotBlank()) {
            builder.header("Authorization", "Bearer ${BuildConfig.AUDIUS_API_KEY}")
        }
        val request = builder.build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            return response.body?.string().orEmpty()
        }
    }

    // ---------------- Audius ----------------

    private fun audiusUrl(host: String, path: String, params: Map<String, String>): String {
        val builder = "$host$path".toHttpUrl().newBuilder().addQueryParameter("app_name", APP_NAME)
        params.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        return builder.build().toString()
    }

    private fun audiusCall(path: String, params: Map<String, String>): List<OnlineTrack> {
        var last: Exception? = null
        for (host in audiusHosts) {
            try {
                val body = get(audiusUrl(host, path, params))
                val list = gson.fromJson(body, AudiusList::class.java)?.data.orEmpty()
                return list.mapNotNull { t ->
                    val id = t.id ?: return@mapNotNull null
                    if (t.isStreamable == false) return@mapNotNull null
                    val art = t.artwork
                    OnlineTrack(
                        id = "audius:$id",
                        provider = AUDIUS,
                        title = t.title.orEmpty().ifBlank { "Sin título" },
                        artist = t.user?.name.orEmpty().ifBlank { "Artista Audius" },
                        artwork = (art?.get("480x480") as? String)
                            ?: (art?.get("1000x1000") as? String)
                            ?: (art?.get("150x150") as? String).orEmpty(),
                        streamUrl = audiusUrl(host, "/v1/tracks/$id/stream", emptyMap()),
                        durationSec = t.duration ?: 0
                    )
                }
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IOException("Audius no responde")
    }

    private fun audiusSearch(query: String) =
        audiusCall("/v1/tracks/search", mapOf("query" to query, "limit" to "25"))

    private fun audiusTrending(genre: String?) = audiusCall(
        "/v1/tracks/trending",
        buildMap {
            put("limit", "25")
            put("time", "week")
            if (!genre.isNullOrBlank()) put("genre", genre)
        }
    )

    // ---------------- Jamendo ----------------

    private fun jamendoCall(params: Map<String, String>): List<OnlineTrack> {
        if (!jamendoEnabled) return emptyList()
        val builder = "https://api.jamendo.com/v3.0/tracks/".toHttpUrl().newBuilder()
            .addQueryParameter("client_id", BuildConfig.JAMENDO_CLIENT_ID)
            .addQueryParameter("format", "json")
            .addQueryParameter("limit", "25")
            .addQueryParameter("audioformat", "mp32")
            .addQueryParameter("imagesize", "400")
        params.forEach { (k, v) -> builder.addQueryParameter(k, v) }
        val body = get(builder.build().toString())
        val parsed = gson.fromJson(body, JamendoList::class.java)
        val head = parsed?.headers
        if (head != null && head.status == "failed") {
            throw IOException("rechazado (${head.errorMessage ?: head.code ?: "sin detalle"})")
        }
        return parsed?.results.orEmpty().mapNotNull { t ->
            val id = t.id ?: return@mapNotNull null
            val audio = t.audio?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            OnlineTrack(
                id = "jamendo:$id",
                provider = JAMENDO,
                title = t.name.orEmpty().ifBlank { "Sin título" },
                artist = t.artistName.orEmpty().ifBlank { "Artista Jamendo" },
                artwork = t.image.orEmpty(),
                streamUrl = audio,
                durationSec = t.duration ?: 0
            )
        }
    }

    private fun jamendoSearch(query: String) = jamendoCall(mapOf("search" to query, "order" to "relevance"))

    private fun jamendoTrending() = jamendoCall(mapOf("order" to "popularity_week"))

    // ---------------- API pública ----------------

    // Ejecuta Audius y Jamendo a la vez; si uno falla se muestran los resultados del otro.
    private suspend fun both(
        audius: () -> List<OnlineTrack>,
        jamendo: () -> List<OnlineTrack>
    ): List<OnlineTrack> = coroutineScope {
        val a = async(Dispatchers.IO) { runCatching(audius) }
        val j = async(Dispatchers.IO) { runCatching(jamendo) }
        val ra = a.await()
        val rj = j.await()
        // Solo es error si Audius falló y Jamendo no aportó nada. Se explica el motivo de cada uno.
        if (ra.isFailure && rj.getOrNull().isNullOrEmpty()) {
            val audiusMsg = ra.exceptionOrNull()?.message ?: "sin respuesta"
            val jamendoMsg = when {
                !jamendoEnabled -> "sin clave"
                rj.isFailure -> rj.exceptionOrNull()?.message ?: "sin respuesta"
                else -> "sin resultados"
            }
            throw IOException("Audius: $audiusMsg · Jamendo: $jamendoMsg")
        }
        interleave(ra.getOrNull().orEmpty(), rj.getOrNull().orEmpty())
    }

    private fun interleave(a: List<OnlineTrack>, b: List<OnlineTrack>): List<OnlineTrack> {
        val out = ArrayList<OnlineTrack>(a.size + b.size)
        var i = 0
        while (i < a.size || i < b.size) {
            if (i < a.size) out.add(a[i])
            if (i < b.size) out.add(b[i])
            i++
        }
        return out.distinctBy { it.id }
    }

    suspend fun search(query: String): List<OnlineTrack> =
        both({ audiusSearch(query) }, { jamendoSearch(query) })

    suspend fun trending(genre: String? = null): List<OnlineTrack> =
        both({ audiusTrending(genre) }, { if (genre.isNullOrBlank()) jamendoTrending() else jamendoSearch(genre) })

    // Audius responde con una redirección al servidor real del audio. Se resuelve aquí para que
    // Cast (la bocina) reciba un enlace directo y no tenga que seguir redirecciones.
    suspend fun resolveStream(track: OnlineTrack): String = withContext(Dispatchers.IO) {
        if (track.provider != AUDIUS) return@withContext track.streamUrl
        try {
            val request = Request.Builder().url(track.streamUrl).header("Range", "bytes=0-0").build()
            noRedirect.newCall(request).execute().use { response ->
                if (response.isRedirect) response.header("Location") ?: track.streamUrl else track.streamUrl
            }
        } catch (e: Exception) {
            track.streamUrl
        }
    }
}
