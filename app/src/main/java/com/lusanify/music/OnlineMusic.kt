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

// Álbum o lista de reproducción completa (Piped / Invidious).
data class OnlineCollection(
    val id: String,
    val title: String,
    val subtitle: String,
    val artwork: String,
    val trackCount: Int,
    val isAlbum: Boolean
)

// Álbum al que pertenece una canción, con su número de pista.
data class AlbumMatch(val album: OnlineCollection, val number: Int, val total: Int)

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

private data class PipedSearch(val items: List<PipedItem>? = null)
private data class PipedItem(
    val url: String? = null,
    val title: String? = null,
    val thumbnail: String? = null,
    val uploaderName: String? = null,
    val duration: Long? = null
)
private data class PipedStreams(val audioStreams: List<PipedAudio>? = null, val relatedStreams: List<PipedItem>? = null)
private data class PipedAudio(val url: String? = null, val mimeType: String? = null, val bitrate: Int? = null)

private data class PipedCollItem(
    val url: String? = null,
    val name: String? = null,
    val thumbnail: String? = null,
    val uploaderName: String? = null,
    val videos: Int? = null
)
private data class PipedCollSearch(val items: List<PipedCollItem>? = null)
private data class PipedPlaylist(val relatedStreams: List<PipedItem>? = null, val nextpage: String? = null)

private data class InvCollItem(
    val type: String? = null,
    val playlistId: String? = null,
    val title: String? = null,
    val author: String? = null,
    val videoCount: Int? = null,
    val playlistThumbnail: String? = null
)
private data class InvPlVideo(val videoId: String? = null, val title: String? = null, val author: String? = null, val lengthSeconds: Int? = null)
private data class InvPlaylist(val videos: List<InvPlVideo>? = null)

private data class InvSearchItem(
    val videoId: String? = null,
    val title: String? = null,
    val author: String? = null,
    val lengthSeconds: Int? = null,
    val type: String? = null
)
private data class InvVideo(val adaptiveFormats: List<InvFormat>? = null, val recommendedVideos: List<InvPlVideo>? = null)
private data class InvFormat(val url: String? = null, val type: String? = null, val bitrate: String? = null)

// Proveedores principales: Audius (sin clave) y Jamendo (necesita JAMENDO_CLIENT_ID gratuito).
object OnlineMusic {
    const val AUDIUS = "Audius"
    const val JAMENDO = "Jamendo"
    const val PIPED = "Piped"

    private const val APP_NAME = "sonify"
    private val audiusHosts = listOf("https://api.audius.co", "https://discoveryprovider.audius.co")
    private val gson = Gson()

    // Último motivo por el que no se pudo obtener un audio (se muestra al usuario).
    @Volatile var lastStreamError: String? = null

    // Instancias públicas de Piped (cambian con el tiempo: se prueban en orden hasta que una responde)
    // y de Invidious como respaldo.
    private val pipedHosts = listOf(
        "https://pipedapi.kavin.rocks",
        "https://api.piped.private.coffee",
        "https://pipedapi.adminforge.de",
        "https://pipedapi.leptons.xyz",
        "https://pipedapi.nosebs.ru"
    )
    private val invidiousHosts = listOf("https://inv.nadeko.net", "https://yewtu.be", "https://invidious.nerdvpn.de")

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

    // ---------------- Favoritos de canciones en línea ----------------

    // Los favoritos se guardan como Song; las de Audius/Jamendo/Piped llevan su prefijo en el id.
    fun isOnlineId(id: String) = id.startsWith("audius:") || id.startsWith("jamendo:") || id.startsWith("piped:")

    fun songFor(track: OnlineTrack) = Song(track.id, track.title, track.artist, track.artwork)

    // Reconstruye la canción en línea a partir del favorito guardado (el enlace de audio se resuelve al sonar).
    fun trackFor(song: Song): OnlineTrack? {
        val id = song.youtubeId
        return when {
            id.startsWith("audius:") -> OnlineTrack(
                id, AUDIUS, song.title, song.artist, song.thumbnail,
                audiusUrl(audiusHosts.first(), "/v1/tracks/${id.removePrefix("audius:")}/stream", emptyMap()), 0
            )
            id.startsWith("jamendo:") -> OnlineTrack(
                id, JAMENDO, song.title, song.artist, song.thumbnail, "jamendo-id:${id.removePrefix("jamendo:")}", 0
            )
            id.startsWith("piped:") -> OnlineTrack(
                id, PIPED, song.title, song.artist, song.thumbnail, id.removePrefix("piped:"), 0
            )
            else -> null
        }
    }

    // ---------------- Piped (audio original de YouTube, sin anuncios) ----------------

    internal fun videoTrack(id: String, title: String?, artist: String?, secs: Int, thumb: String?) = OnlineTrack(
        id = "piped:$id",
        provider = PIPED,
        title = title.orEmpty().ifBlank { "Sin título" },
        artist = (artist ?: "").removeSuffix(" - Topic").ifBlank { "Artista" },
        artwork = thumb?.takeIf { it.isNotBlank() } ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
        streamUrl = id, // se convierte en enlace directo de audio al reproducir (resolveStream)
        durationSec = secs
    )

    private fun pipedSearchRaw(query: String): List<OnlineTrack> {
        var last: Exception? = null
        for (host in pipedHosts) {
            try {
                val url = "$host/search".toHttpUrl().newBuilder()
                    .addQueryParameter("q", query)
                    .addQueryParameter("filter", "music_songs")
                    .build().toString()
                val items = gson.fromJson(get(url), PipedSearch::class.java)?.items.orEmpty()
                val tracks = items.mapNotNull { t ->
                    val id = t.url?.substringAfter("v=", "")?.substringBefore("&").orEmpty()
                    if (id.isBlank()) return@mapNotNull null
                    if ((t.duration ?: 0L) <= 0L) return@mapNotNull null
                    videoTrack(id, t.title, t.uploaderName, (t.duration ?: 0L).toInt(), t.thumbnail)
                }
                if (tracks.isNotEmpty()) return tracks.take(25)
            } catch (e: Exception) {
                last = e
            }
        }
        // Respaldo: Invidious
        for (host in invidiousHosts) {
            try {
                val url = "$host/api/v1/search".toHttpUrl().newBuilder()
                    .addQueryParameter("q", query)
                    .addQueryParameter("type", "video")
                    .build().toString()
                val arr = gson.fromJson(get(url), Array<InvSearchItem>::class.java).orEmpty()
                val tracks = arr.filter { it.type == "video" && !it.videoId.isNullOrBlank() && (it.lengthSeconds ?: 0) > 0 }
                    .map { videoTrack(it.videoId!!, it.title, it.author, it.lengthSeconds ?: 0, null) }
                if (tracks.isNotEmpty()) return tracks.take(25)
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IOException("Piped no responde")
    }

    // Primero se extrae directo de YouTube desde el teléfono; si falla, instancias de Piped/Invidious.
    private fun pipedSearch(query: String): List<OnlineTrack> =
        runCatching { Yt.searchSongs(query) }.getOrNull()?.takeIf { it.isNotEmpty() } ?: pipedSearchRaw(query)

    private fun pipedTrending(genre: String?) =
        pipedSearch(if (genre.isNullOrBlank()) "música popular 2026" else genre)

    // Pide a Piped (o a Invidious) el enlace directo del mejor audio AAC/M4A del video.
    private fun pipedStreamUrl(videoId: String): String {
        val direct = runCatching { Yt.audioUrl(videoId) }
        direct.getOrNull()?.let { lastStreamError = null; return it }
        val result = runCatching { instanceStreamUrl(videoId) }
        result.getOrNull()?.let { lastStreamError = null; return it }
        val msg = "YouTube: ${direct.exceptionOrNull()?.message ?: "sin respuesta"} · Piped: ${result.exceptionOrNull()?.message ?: "sin respuesta"}"
        lastStreamError = msg.take(160)
        throw IOException(msg)
    }

    private fun instanceStreamUrl(videoId: String): String {
        var last: Exception? = null
        for (host in pipedHosts) {
            try {
                val streams = gson.fromJson(get("$host/streams/$videoId"), PipedStreams::class.java)?.audioStreams.orEmpty()
                val best = streams.filter { !it.url.isNullOrBlank() }
                    .sortedWith(compareByDescending<PipedAudio> { it.mimeType?.contains("mp4") == true }.thenByDescending { it.bitrate ?: 0 })
                    .firstOrNull()
                if (best?.url != null) return best.url
            } catch (e: Exception) {
                last = e
            }
        }
        for (host in invidiousHosts) {
            try {
                val formats = gson.fromJson(get("$host/api/v1/videos/$videoId?local=true"), InvVideo::class.java)?.adaptiveFormats.orEmpty()
                val best = formats.filter { it.type?.startsWith("audio/mp4") == true && !it.url.isNullOrBlank() }
                    .maxByOrNull { it.bitrate?.toIntOrNull() ?: 0 }
                if (best?.url != null) return best.url
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IOException("sin audio")
    }

    // ---------------- Álbumes y listas completas ----------------

    private fun pipedCollections(host: String, query: String, filter: String, isAlbum: Boolean): List<OnlineCollection> {
        val url = "$host/search".toHttpUrl().newBuilder()
            .addQueryParameter("q", query)
            .addQueryParameter("filter", filter)
            .build().toString()
        return gson.fromJson(get(url), PipedCollSearch::class.java)?.items.orEmpty().mapNotNull { c ->
            val id = c.url?.substringAfter("list=", "")?.substringBefore("&").orEmpty()
            if (id.isBlank()) return@mapNotNull null
            OnlineCollection(
                id = id,
                title = c.name.orEmpty().ifBlank { "Sin título" },
                subtitle = (c.uploaderName ?: "").removeSuffix(" - Topic"),
                artwork = c.thumbnail.orEmpty(),
                trackCount = (c.videos ?: 0).coerceAtLeast(0),
                isAlbum = isAlbum
            )
        }
    }

    // Busca álbumes y listas de reproducción completas relacionadas con el texto.
    fun searchCollections(query: String): List<OnlineCollection> {
        val albums = runCatching { Yt.collections(query, albums = true) }.getOrNull().orEmpty()
        val lists = runCatching { Yt.collections(query, albums = false) }.getOrNull().orEmpty()
        if (albums.isNotEmpty() || lists.isNotEmpty()) return albums.take(10) + lists.take(10)
        for (host in pipedHosts) {
            try {
                val albums = pipedCollections(host, query, "music_albums", true)
                val lists = runCatching { pipedCollections(host, query, "music_playlists", false) }.getOrDefault(emptyList())
                val all = albums.take(10) + lists.take(10)
                if (all.isNotEmpty()) return all
            } catch (e: Exception) {
                // se prueba la siguiente instancia
            }
        }
        for (host in invidiousHosts) {
            try {
                val url = "$host/api/v1/search".toHttpUrl().newBuilder()
                    .addQueryParameter("q", query)
                    .addQueryParameter("type", "playlist")
                    .build().toString()
                val all = gson.fromJson(get(url), Array<InvCollItem>::class.java).orEmpty()
                    .filter { it.type == "playlist" && !it.playlistId.isNullOrBlank() }
                    .map {
                        OnlineCollection(it.playlistId!!, it.title.orEmpty().ifBlank { "Sin título" }, it.author.orEmpty(),
                            it.playlistThumbnail.orEmpty(), it.videoCount ?: 0, false)
                    }
                if (all.isNotEmpty()) return all.take(12)
            } catch (e: Exception) {
                // se prueba la siguiente instancia
            }
        }
        return emptyList()
    }

    private fun pipedItemsToTracks(items: List<PipedItem>): List<OnlineTrack> = items.mapNotNull { t ->
        val id = t.url?.substringAfter("v=", "")?.substringBefore("&").orEmpty()
        if (id.isBlank() || (t.duration ?: 0L) <= 0L) return@mapNotNull null
        videoTrack(id, t.title, t.uploaderName, (t.duration ?: 0L).toInt(), t.thumbnail)
    }

    // Listas de reproducción (no álbumes) para las secciones del inicio: "Para entrenar", "Fiesta", etc.
    fun searchPlaylists(query: String): List<OnlineCollection> {
        runCatching { Yt.collections(query, albums = false) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it.take(10) }
        for (host in pipedHosts) {
            try {
                val l = pipedCollections(host, query, "music_playlists", false)
                if (l.isNotEmpty()) return l.distinctBy { it.id }.take(10)
            } catch (e: Exception) {
                // se prueba la siguiente instancia
            }
        }
        for (host in invidiousHosts) {
            try {
                val url = "$host/api/v1/search".toHttpUrl().newBuilder()
                    .addQueryParameter("q", query)
                    .addQueryParameter("type", "playlist")
                    .build().toString()
                val l = gson.fromJson(get(url), Array<InvCollItem>::class.java).orEmpty()
                    .filter { it.type == "playlist" && !it.playlistId.isNullOrBlank() }
                    .map {
                        OnlineCollection(it.playlistId!!, it.title.orEmpty().ifBlank { "Sin título" }, it.author.orEmpty(),
                            it.playlistThumbnail.orEmpty(), it.videoCount ?: 0, false)
                    }
                if (l.isNotEmpty()) return l.distinctBy { it.id }.take(10)
            } catch (e: Exception) {
                // se prueba la siguiente instancia
            }
        }
        return emptyList()
    }

    private fun norm(t: String) = t.lowercase().replace(Regex("\\(.*?\\)|\\[.*?]"), "").replace(Regex("[^a-z0-9áéíóúñü ]"), "").trim()

    // Busca el álbum de una canción: se comprueba que el álbum realmente la contenga.
    fun findAlbum(videoId: String, title: String, artist: String): AlbumMatch? {
        val cands = runCatching { Yt.collections("$artist $title", albums = true) }.getOrNull().orEmpty().take(4)
        var byTitle: AlbumMatch? = null
        for (c in cands) {
            val tracks = runCatching { Yt.collectionTracks(c.id) }.getOrNull() ?: continue
            val exact = tracks.indexOfFirst { it.id == "piped:$videoId" }
            if (exact >= 0) return AlbumMatch(c, exact + 1, tracks.size)
            if (byTitle == null) {
                val idx = tracks.indexOfFirst { norm(it.title) == norm(title) }
                if (idx >= 0) byTitle = AlbumMatch(c, idx + 1, tracks.size)
            }
        }
        return byTitle
    }

    // Más canciones del mismo artista (para seguir con su música después de la que elegiste).
    fun songsByArtist(artist: String): List<OnlineTrack> {
        val name = artist.trim()
        if (name.isEmpty()) return emptyList()
        return pipedSearch(name).filter {
            it.artist.contains(name, ignoreCase = true) || name.contains(it.artist, ignoreCase = true)
        }
    }

    // Canciones relacionadas con un video (lo que YouTube sugiere a continuación).
    fun relatedTo(videoId: String): List<OnlineTrack> {
        runCatching { Yt.related(videoId) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }
        for (host in pipedHosts) {
            try {
                val rel = gson.fromJson(get("$host/streams/$videoId"), PipedStreams::class.java)?.relatedStreams.orEmpty()
                val tracks = pipedItemsToTracks(rel.filter { (it.duration ?: 0L) in 60L..720L })
                if (tracks.isNotEmpty()) return tracks.filter { it.id != "piped:$videoId" }
            } catch (e: Exception) {
                // se prueba la siguiente instancia
            }
        }
        for (host in invidiousHosts) {
            try {
                val rec = gson.fromJson(get("$host/api/v1/videos/$videoId"), InvVideo::class.java)?.recommendedVideos.orEmpty()
                val tracks = rec.filter { !it.videoId.isNullOrBlank() && (it.lengthSeconds ?: 0) in 60..720 }
                    .map { videoTrack(it.videoId!!, it.title, it.author, it.lengthSeconds ?: 0, null) }
                if (tracks.isNotEmpty()) return tracks.filter { it.id != "piped:$videoId" }
            } catch (e: Exception) {
                // se prueba la siguiente instancia
            }
        }
        return emptyList()
    }

    // Todas las canciones del álbum o lista, en orden (se siguen las páginas hasta ~400 canciones).
    suspend fun collectionTracks(c: OnlineCollection): List<OnlineTrack> = withContext(Dispatchers.IO) {
        runCatching { Yt.collectionTracks(c.id) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return@withContext it }
        var last: Exception? = null
        for (host in pipedHosts) {
            try {
                val first = gson.fromJson(get("$host/playlists/${c.id}"), PipedPlaylist::class.java)
                val out = ArrayList<OnlineTrack>(pipedItemsToTracks(first?.relatedStreams.orEmpty()))
                var next = first?.nextpage
                var pages = 0
                while (!next.isNullOrBlank() && pages < 7) {
                    val url = "$host/nextpage/playlists/${c.id}".toHttpUrl().newBuilder()
                        .addQueryParameter("nextpage", next).build().toString()
                    val page = runCatching { gson.fromJson(get(url), PipedPlaylist::class.java) }.getOrNull() ?: break
                    out.addAll(pipedItemsToTracks(page.relatedStreams.orEmpty()))
                    next = page.nextpage
                    pages++
                }
                if (out.isNotEmpty()) return@withContext out.distinctBy { it.id }
            } catch (e: Exception) {
                last = e
            }
        }
        for (host in invidiousHosts) {
            try {
                val pl = gson.fromJson(get("$host/api/v1/playlists/${c.id}"), InvPlaylist::class.java)
                val out = pl?.videos.orEmpty()
                    .filter { !it.videoId.isNullOrBlank() && (it.lengthSeconds ?: 0) > 0 }
                    .map { videoTrack(it.videoId!!, it.title, it.author, it.lengthSeconds ?: 0, null) }
                if (out.isNotEmpty()) return@withContext out.distinctBy { it.id }
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IOException("sin canciones")
    }

    // ---------------- API pública ----------------

    // Ejecuta Piped, Audius y Jamendo a la vez; si alguno falla se muestran los resultados de los demás.
    private suspend fun both(
        audius: () -> List<OnlineTrack>,
        jamendo: () -> List<OnlineTrack>,
        piped: () -> List<OnlineTrack>
    ): List<OnlineTrack> = coroutineScope {
        val p = async(Dispatchers.IO) { runCatching(piped) }
        val a = async(Dispatchers.IO) { runCatching(audius) }
        val j = async(Dispatchers.IO) { runCatching(jamendo) }
        val rp = p.await()
        val ra = a.await()
        val rj = j.await()
        val all = listOf(rp, ra, rj).flatMap { it.getOrNull().orEmpty() }
        if (all.isEmpty()) {
            val pipedMsg = rp.exceptionOrNull()?.message ?: "sin resultados"
            val audiusMsg = ra.exceptionOrNull()?.message ?: "sin resultados"
            val jamendoMsg = when {
                !jamendoEnabled -> "sin clave"
                rj.isFailure -> rj.exceptionOrNull()?.message ?: "sin respuesta"
                else -> "sin resultados"
            }
            throw IOException("Piped: $pipedMsg · Audius: $audiusMsg · Jamendo: $jamendoMsg")
        }
        // Piped (música original) va primero y se intercala con los otros catálogos.
        interleave(rp.getOrNull().orEmpty(), interleave(ra.getOrNull().orEmpty(), rj.getOrNull().orEmpty()))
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
        both({ audiusSearch(query) }, { jamendoSearch(query) }, { pipedSearch(query) })

    suspend fun trending(genre: String? = null): List<OnlineTrack> =
        both({ audiusTrending(genre) }, { if (genre.isNullOrBlank()) jamendoTrending() else jamendoSearch(genre) }, { pipedTrending(genre) })

    // Audius responde con una redirección al servidor real del audio. Se resuelve aquí para que
    // Cast (la bocina) reciba un enlace directo y no tenga que seguir redirecciones.
    suspend fun resolveStream(track: OnlineTrack): String = withContext(Dispatchers.IO) {
        if (track.provider == PIPED) return@withContext pipedStreamUrl(track.streamUrl)
        // Favorito de Jamendo guardado solo con su id: se pide el enlace de audio al reproducir.
        if (track.provider == JAMENDO && !track.streamUrl.startsWith("http")) {
            return@withContext try {
                jamendoCall(mapOf("id" to track.streamUrl.removePrefix("jamendo-id:"))).firstOrNull()?.streamUrl
                    ?: track.streamUrl
            } catch (e: Exception) {
                track.streamUrl
            }
        }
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
