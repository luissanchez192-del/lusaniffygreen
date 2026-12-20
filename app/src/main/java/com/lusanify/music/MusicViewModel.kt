package com.lusanify.music

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.text.HtmlCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import retrofit2.HttpException
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

enum class RepeatMode { OFF, ALL, ONE }

enum class HomeMode { MUSIC, PODCASTS, LIVE }

data class Playlist(val id: String, val name: String)

// Sección del inicio con listas de reproducción de un tipo (momento, género, época).
data class Shelf(val title: String, val query: String)

// Una canción propia del usuario, guardada en el bucket privado "music".
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val path: String,
    val mimeType: String
)

data class Session(
    val accessToken: String,
    val refreshToken: String,
    val userId: String,
    val email: String
)

class MusicViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("lusanify", Context.MODE_PRIVATE)
    private val gson = Gson()

    // ---------- Sesión ----------
    var session by mutableStateOf(loadSession())
        private set
    var authLoading by mutableStateOf(false)
        private set
    var authError by mutableStateOf<String?>(null)
        private set
    var authInfo by mutableStateOf<String?>(null)
        private set

    // ---------- Búsqueda ----------
    var query by mutableStateOf("")
    var results by mutableStateOf<List<Song>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    // ---------- Favoritos y cola ----------
    var favorites by mutableStateOf(loadFavorites())
        private set
    var queue by mutableStateOf<List<Song>>(emptyList())
        private set
    var index by mutableStateOf(-1)
        private set

    // ---------- Playlists ----------
    var playlists by mutableStateOf<List<Playlist>>(emptyList())
        private set
    var openPlaylist by mutableStateOf<Playlist?>(null)
        private set
    var openPlaylistSongs by mutableStateOf<List<Song>>(emptyList())
        private set

    // Mensaje corto para mostrar al usuario (se limpia después de mostrarse).
    // ---------- Mi música (audio propio) ----------
    var tracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var uploading by mutableStateOf(false)
        private set

    var notice by mutableStateOf<String?>(null)
        private set

    // ---------- Inicio ----------
    var homeMode by mutableStateOf(HomeMode.MUSIC)
        private set
    var trending by mutableStateOf<List<Song>>(emptyList())
        private set
    var podcasts by mutableStateOf<List<Song>>(emptyList())
        private set
    var liveNow by mutableStateOf<List<Song>>(emptyList())
        private set
    var feedLoading by mutableStateOf(false)
        private set
    var recents by mutableStateOf(loadRecents())
        private set

    val current: Song? get() = queue.getOrNull(index)
    val hasNext: Boolean get() = index in 0 until queue.lastIndex
    val hasPrevious: Boolean get() = index > 0

    init {
        if (session != null) {
            refreshSession()
            loadTrending()
        }
    }

    // =====================  Autenticación  =====================

    fun authenticate(email: String, password: String, register: Boolean) {
        val mail = email.trim()
        if (mail.isEmpty() || password.isEmpty()) {
            authError = "Escribe tu correo y tu contraseña."
            return
        }
        viewModelScope.launch {
            authLoading = true
            authError = null
            authInfo = null
            try {
                val request = AuthRequest(mail, password)
                val response = if (register) {
                    SupabaseClient.api.signUp(request)
                } else {
                    SupabaseClient.api.signIn(request)
                }
                if (response.accessToken != null && response.refreshToken != null && response.user?.id != null) {
                    startSession(response)
                } else {
                    authInfo = "Te enviamos un correo para confirmar tu cuenta. Confírmalo y vuelve a entrar."
                }
            } catch (e: HttpException) {
                authError = authMessage(e)
            } catch (e: IOException) {
                authError = "Sin conexión a internet."
            } finally {
                authLoading = false
            }
        }
    }

    fun signOut() {
        session = null
        prefs.edit()
            .remove(KEY_ACCESS).remove(KEY_REFRESH).remove(KEY_USER_ID).remove(KEY_EMAIL)
            .apply()
        favorites = emptyList()
        recents = emptyList()
        homeMode = HomeMode.MUSIC
        playlists = emptyList()
        openPlaylist = null
        openPlaylistSongs = emptyList()
        tracks = emptyList()
        queue = emptyList()
        index = -1
        results = emptyList()
        query = ""
        error = null
    }

    private fun startSession(response: AuthResponse) {
        saveSession(response)
        favorites = loadFavorites()
        recents = loadRecents()
        syncFavorites()
        loadPlaylists()
        loadTrending()
    }

    private fun refreshSession() {
        val current = session ?: return
        viewModelScope.launch {
            try {
                val response = SupabaseClient.api.refresh(RefreshRequest(current.refreshToken))
                saveSession(response)
                syncFavorites()
                loadPlaylists()
            } catch (e: HttpException) {
                // El refresh token ya no sirve: hay que volver a entrar.
                if (e.code() == 400 || e.code() == 401) signOut()
            } catch (e: IOException) {
                // Sin internet: se conserva la sesión guardada.
            }
        }
    }

    private fun saveSession(response: AuthResponse) {
        val access = response.accessToken ?: return
        val refresh = response.refreshToken ?: return
        val userId = response.user?.id ?: session?.userId ?: return
        val email = response.user?.email ?: session?.email.orEmpty()
        session = Session(access, refresh, userId, email)
        prefs.edit()
            .putString(KEY_ACCESS, access)
            .putString(KEY_REFRESH, refresh)
            .putString(KEY_USER_ID, userId)
            .putString(KEY_EMAIL, email)
            .apply()
    }

    private fun loadSession(): Session? {
        val access = prefs.getString(KEY_ACCESS, null) ?: return null
        val refresh = prefs.getString(KEY_REFRESH, null) ?: return null
        val userId = prefs.getString(KEY_USER_ID, null) ?: return null
        return Session(access, refresh, userId, prefs.getString(KEY_EMAIL, "").orEmpty())
    }

    // Ejecuta una llamada con el token; si caducó (401) lo renueva y reintenta una vez.
    private suspend fun <T> withToken(block: suspend (String) -> T): T? {
        val s = session ?: return null
        return try {
            block(s.accessToken)
        } catch (e: HttpException) {
            if (e.code() != 401) throw e
            val response = SupabaseClient.api.refresh(RefreshRequest(s.refreshToken))
            saveSession(response)
            block(session?.accessToken ?: return null)
        }
    }

    private fun authMessage(e: HttpException): String {
        val body = try {
            e.response()?.errorBody()?.string().orEmpty().lowercase()
        } catch (x: Exception) {
            ""
        }
        return when {
            "invalid login" in body -> "Correo o contraseña incorrectos."
            "already registered" in body || "user_already_exists" in body -> "Ese correo ya tiene una cuenta."
            "weak_password" in body || "at least" in body -> "La contraseña debe tener al menos 6 caracteres."
            "not confirmed" in body -> "Confirma tu correo antes de entrar."
            "rate limit" in body -> "Demasiados intentos. Espera unos minutos."
            "email" in body && "invalid" in body -> "El correo no es válido."
            else -> "No se pudo completar la operación (${e.code()})."
        }
    }

    // =====================  Búsqueda  =====================

    fun search() {
        val q = query.trim()
        if (q.isEmpty()) return
        if (BuildConfig.YOUTUBE_API_KEY.isBlank()) {
            error = "Falta la clave de YouTube (YOUTUBE_API_KEY)."
            return
        }
        viewModelScope.launch {
            loading = true
            error = null
            try {
                val response = YouTubeClient.api.search(q, BuildConfig.YOUTUBE_API_KEY)
                results = response.items.mapNotNull { it.toSong() }.distinctBy { it.youtubeId }
                if (results.isEmpty()) error = "Sin resultados para \"$q\"."
            } catch (e: HttpException) {
                error = when (e.code()) {
                    400 -> "La clave de YouTube no es válida."
                    403 -> "La clave no tiene permiso o se agotó la cuota diaria."
                    else -> "Error de YouTube (${e.code()})."
                }
            } catch (e: IOException) {
                error = "Sin conexión a internet."
            } finally {
                loading = false
            }
        }
    }

    fun clearSearch() {
        query = ""
        results = emptyList()
        error = null
    }

    // =====================  Música en línea (Audius + Jamendo)  =====================

    var onlineQuery by mutableStateOf("")
    var onlineResults by mutableStateOf<List<OnlineTrack>>(emptyList())
        private set
    var onlineLoading by mutableStateOf(false)
        private set
    var onlineError by mutableStateOf<String?>(null)
        private set
    var hot by mutableStateOf<List<OnlineTrack>>(emptyList())
        private set
    var hotLoading by mutableStateOf(false)
        private set
    var hotError by mutableStateOf<String?>(null)
        private set

    // Álbumes y listas completas que coinciden con la búsqueda.
    var collections by mutableStateOf<List<OnlineCollection>>(emptyList())
        private set
    var openCollection by mutableStateOf<OnlineCollection?>(null)
        private set
    var collectionTracks by mutableStateOf<List<OnlineTrack>>(emptyList())
        private set
    var collectionLoading by mutableStateOf(false)
        private set
    var collectionError by mutableStateOf<String?>(null)
        private set

    fun searchOnline(text: String = onlineQuery) {
        val q = text.trim()
        if (q.isEmpty()) return
        onlineQuery = q
        viewModelScope.launch {
            onlineLoading = true
            onlineError = null
            openCollection = null
            try {
                val cols = async(Dispatchers.IO) { runCatching { OnlineMusic.searchCollections(q) }.getOrDefault(emptyList()) }
                val songs = runCatching { OnlineMusic.search(q) }
                collections = cols.await()
                onlineResults = songs.getOrDefault(emptyList())
                if (onlineResults.isEmpty() && collections.isEmpty()) {
                    val e = songs.exceptionOrNull()
                    onlineError = if (e == null) "Sin resultados para \"$q\"."
                    else "No se pudo cargar la música (${e.message ?: "error"}). Revisa tu internet e intenta de nuevo."
                }
            } finally {
                onlineLoading = false
            }
        }
    }

    fun clearOnlineSearch() {
        onlineQuery = ""
        onlineResults = emptyList()
        collections = emptyList()
        openCollection = null
        onlineError = null
    }

    // Otras recopilaciones del mismo estilo que la lista abierta.
    var similarCollections by mutableStateOf<List<OnlineCollection>>(emptyList())
        private set

    fun showCollection(c: OnlineCollection) {
        openCollection = c
        collectionTracks = emptyList()
        collectionError = null
        collectionLoading = true
        similarCollections = emptyList()
        viewModelScope.launch {
            val query = c.title.replace(Regex("[\\[\\](){}|]"), " ").trim().take(60)
            val found = withContext(Dispatchers.IO) { runCatching { OnlineMusic.searchPlaylists(query) }.getOrDefault(emptyList()) }
            if (openCollection?.id == c.id) similarCollections = found.filter { it.id != c.id }
        }
        viewModelScope.launch {
            try {
                val list = OnlineMusic.collectionTracks(c)
                if (openCollection?.id == c.id) collectionTracks = list
            } catch (e: Exception) {
                if (openCollection?.id == c.id) collectionError = "No se pudo cargar \"${c.title}\". Toca para reintentar."
            } finally {
                collectionLoading = false
            }
        }
    }

    fun closeCollection() {
        similarCollections = emptyList()
        openCollection = null
        collectionTracks = emptyList()
        collectionError = null
    }

    fun loadHot(force: Boolean = false) {
        if (hotLoading || (!force && hot.isNotEmpty())) return
        viewModelScope.launch {
            hotLoading = true
            hotError = null
            try {
                hot = OnlineMusic.trending()
                if (hot.isEmpty()) hotError = "No hay tendencias por ahora."
            } catch (e: Exception) {
                hotError = "No se pudo cargar la música. Toca para reintentar."
            } finally {
                hotLoading = false
            }
        }
    }

    // ---------- Listas por tipo, historial y sugerencias (como YouTube) ----------

    val shelves = listOf(
        // Listas de éxitos / lo más tocado
        Shelf("Listas de éxitos", "top 50 éxitos globales"),
        Shelf("Top México", "top 50 méxico éxitos"),
        Shelf("Lo más escuchado en español", "los más escuchados en español"),
        Shelf("Top reguetón", "top reggaeton éxitos"),
        Shelf("Top pop", "top pop hits"),
        Shelf("Éxitos del momento", "éxitos del momento mix"),
        Shelf("Para entrenar", "música para entrenar gym"),
        Shelf("Fiesta y perreo", "fiesta reggaeton perreo mix"),
        Shelf("Relax y estudio", "lofi relax para estudiar"),
        Shelf("Románticas", "baladas románticas en español"),
        Shelf("Regional mexicano", "regional mexicano éxitos"),
        Shelf("Rock y clásicos", "rock en español clásicos"),
        Shelf("Hip hop y rap", "hip hop rap mix"),
        Shelf("Años 80 y 90", "éxitos 80s 90s en español"),
        Shelf("Para dormir", "música tranquila para dormir"),
        // Recopilaciones del mismo estilo
        Shelf("Recopilaciones de reguetón", "reggaeton recopilación lo mejor"),
        Shelf("Recopilaciones de pop", "pop recopilación grandes éxitos"),
        Shelf("Recopilaciones de rock", "rock recopilación grandes éxitos"),
        Shelf("Recopilaciones de cumbia y banda", "cumbia banda recopilación grandes éxitos"),
        Shelf("Recopilaciones electrónicas", "electronic dance recopilación mix"),
        Shelf("Recopilaciones de baladas", "baladas recopilación grandes éxitos")
    )
    var shelfData by mutableStateOf<Map<String, List<OnlineCollection>>>(emptyMap())
        private set
    private var shelvesLoading = false

    fun loadShelves() {
        if (shelvesLoading || shelfData.size >= shelves.size) return
        shelvesLoading = true
        viewModelScope.launch {
            try {
                val gate = Semaphore(3)
                shelves.filter { it.title !in shelfData }.map { sh ->
                    async(Dispatchers.IO) {
                        gate.withPermit {
                            val found = runCatching { OnlineMusic.searchPlaylists(sh.query) }.getOrDefault(emptyList())
                            if (found.isNotEmpty()) withContext(Dispatchers.Main) { shelfData = shelfData + (sh.title to found) }
                        }
                    }
                }.awaitAll()
            } finally {
                shelvesLoading = false
            }
        }
    }

    // Lo último que escuchaste (solo canciones de Piped, que se pueden volver a reproducir).
    var history by mutableStateOf(loadHistory())
        private set
    var suggestions by mutableStateOf<List<OnlineTrack>>(emptyList())
        private set
    var suggestionsFrom by mutableStateOf<String?>(null)
        private set
    private var suggestionsKey: String? = null

    private fun loadHistory(): List<OnlineTrack> = try {
        gson.fromJson(prefs.getString("history_online", null), Array<OnlineTrack>::class.java)?.toList().orEmpty()
    } catch (e: Exception) {
        emptyList()
    }

    fun recordPlayed(t: OnlineTrack) {
        if (t.provider != OnlineMusic.PIPED || history.firstOrNull()?.id == t.id) return
        history = (listOf(t) + history.filter { it.id != t.id }).take(30)
        prefs.edit().putString("history_online", gson.toJson(history)).apply()
    }

    // Sugerencias: canciones relacionadas con las últimas que escuchaste, mezcladas entre sí.
    fun loadSuggestions() {
        val seeds = history.take(3)
        if (seeds.isEmpty()) return
        val key = seeds.joinToString(",") { it.id }
        if (key == suggestionsKey && suggestions.isNotEmpty()) return
        suggestionsKey = key
        viewModelScope.launch {
            val lists = seeds.map { sd ->
                async(Dispatchers.IO) { runCatching { OnlineMusic.relatedTo(sd.streamUrl) }.getOrDefault(emptyList()) }
            }.awaitAll()
            val seen = history.map { it.id }.toSet()
            val merged = ArrayList<OnlineTrack>()
            var i = 0
            while (lists.any { i < it.size }) {
                lists.forEach { l -> if (i < l.size) merged.add(l[i]) }
                i++
            }
            val result = merged.filter { it.id !in seen }.distinctBy { it.id }.take(30)
            if (result.isNotEmpty()) {
                suggestions = result
                suggestionsFrom = seeds.first().title
            } else {
                suggestionsKey = null
            }
        }
    }

    // Álbum de la canción que suena (pantalla de reproducción).
    var nowAlbum by mutableStateOf<AlbumMatch?>(null)
        private set
    var nowAlbumLoading by mutableStateOf(false)
        private set
    private val albumCache = HashMap<String, AlbumMatch>()
    private var albumFor: String? = null

    fun loadAlbumFor(mediaId: String?, title: String, artist: String) {
        albumFor = mediaId
        nowAlbum = null
        nowAlbumLoading = false
        if (mediaId == null || !mediaId.startsWith("piped:") || title.isBlank()) return
        albumCache[mediaId]?.let { nowAlbum = it; return }
        queueAlbum?.let { a ->
            val idx = queueAlbumTracks.indexOfFirst { it.id == mediaId }
            if (idx >= 0) {
                val m = AlbumMatch(a, idx + 1, queueAlbumTracks.size)
                albumCache[mediaId] = m
                nowAlbum = m
                return
            }
        }
        nowAlbumLoading = true
        viewModelScope.launch {
            val m = withContext(Dispatchers.IO) {
                runCatching { OnlineMusic.findAlbum(mediaId.removePrefix("piped:"), title, artist) }.getOrNull()
            }
            if (m != null) albumCache[mediaId] = m
            if (albumFor == mediaId) {
                nowAlbum = m
                nowAlbumLoading = false
            }
        }
    }

    // Canciones de Piped que aún no tienen enlace de audio: se van sumando a la cola mientras suena.
    private var lazyRest: List<OnlineTrack> = emptyList()
    private var lazyAfterId: String? = null
    private val firstChunk = 3 // pocas al inicio para que empiece a sonar rápido
    private val chunk = 8
    private val queuedIds = mutableSetOf<String>()
    private var autoplayFor: String? = null
    // Los álbumes y listas terminan al acabarse; solo una canción suelta sigue con sugerencias.
    private var autoplayAllowed = true
    // Si la cola salió de un álbum, ya se sabe a qué álbum pertenece cada canción.
    private var queueAlbum: OnlineCollection? = null
    private var queueAlbumTracks: List<OnlineTrack> = emptyList()
    private var autoplayArtist: String? = null
    private var artistDone = false

    // Pide el enlace de audio; si falla lo reintenta una vez (YouTube a veces responde mal a la primera).
    private suspend fun resolveWithRetry(t: OnlineTrack): String? {
        for (attempt in 0..1) {
            val url = runCatching { OnlineMusic.resolveStream(t) }.getOrNull()
            if (url != null) return url
            if (attempt == 0) delay(700)
        }
        return null
    }

    private suspend fun buildItems(queue: List<OnlineTrack>): List<MediaItem> {
        val gate = Semaphore(3)
        val resolved = coroutineScope {
            queue.map { t -> async(Dispatchers.IO) { gate.withPermit { resolveWithRetry(t) } } }.awaitAll()
        }
        return queue.zip(resolved).mapNotNull { (t, url) ->
            if (url == null) return@mapNotNull null
            val meta = MediaMetadata.Builder()
                .setTitle(t.title)
                .setArtist(t.artist)
                .setAlbumTitle(t.provider)
            if (t.artwork.isNotBlank()) meta.setArtworkUri(Uri.parse(t.artwork))
            MediaItem.Builder()
                .setMediaId(t.id)
                .setUri(url)
                // Cast necesita saber el tipo de archivo.
                .setMimeType(if (t.provider == OnlineMusic.PIPED) "audio/mp4" else "audio/mpeg")
                .setMediaMetadata(meta.build())
                .build()
        }
    }

    // Convierte canciones en línea en una cola para el reproductor en segundo plano.
    suspend fun prepareOnline(list: List<OnlineTrack>, start: Int): Pair<List<MediaItem>, Int>? {
        return try {
            lazyRest = emptyList()
            lazyAfterId = null
            autoplayFor = null
            queuedIds.clear()
            autoplayAllowed = openCollection == null
            queueAlbum = openCollection?.takeIf { it.isAlbum }
            queueAlbumTracks = if (queueAlbum != null) collectionTracks else emptyList()
            autoplayArtist = null
            artistDone = false
            // Con Piped cada enlace se pide al momento: se prepara un tramo y el resto se suma después.
            val lazy = list.getOrNull(start)?.provider == OnlineMusic.PIPED
            var items: List<MediaItem> = emptyList()
            if (lazy) {
                val startTrack = list[start]
                if (autoplayAllowed) {
                    // Canción suelta (búsqueda, recientes, sugerencias): suena esa, luego más del mismo artista
                    // y después lo relacionado, como YouTube. No se sigue con el resto de los resultados.
                    items = buildItems(listOf(startTrack))
                    if (items.isNotEmpty()) {
                        autoplayArtist = startTrack.artist
                        lazyRest = list.filter {
                            it.id != startTrack.id && it.provider == OnlineMusic.PIPED &&
                                it.artist.equals(startTrack.artist, ignoreCase = true)
                        }
                        lazyAfterId = items.last().mediaId
                    }
                }
                if (items.isEmpty()) {
                    val rest = list.drop(start)
                    var consumed = 0
                    // Si las primeras canciones no tienen audio disponible, se salta a las siguientes.
                    while (items.isEmpty() && consumed < rest.size && consumed < firstChunk * 4) {
                        val window = rest.drop(consumed).take(firstChunk)
                        items = buildItems(window)
                        consumed += window.size
                    }
                    if (items.isNotEmpty()) {
                        lazyRest = rest.drop(consumed)
                        lazyAfterId = items.last().mediaId
                    }
                }
            } else {
                items = buildItems(list)
            }
            queuedIds.addAll(items.map { it.mediaId })
            if (items.isEmpty()) {
                notice = "No se pudo obtener el audio (${OnlineMusic.lastStreamError ?: "sin respuesta"}). Intenta de nuevo."
                null
            } else {
                val first = if (lazy) 0 else items.indexOfFirst { it.mediaId == list.getOrNull(start)?.id }.coerceAtLeast(0)
                items to first.coerceIn(0, items.lastIndex)
            }
        } catch (e: Exception) {
            notice = "No se pudo preparar la reproducción."
            null
        }
    }

    // Al activar el modo aleatorio también se revuelve lo que falta por cargar de la lista.
    fun reshuffleRest() {
        lazyRest = lazyRest.shuffled()
    }

    // Siguiente tramo de la lista (solo si la cola actual termina donde terminó el tramo anterior).
    suspend fun nextChunk(queueLastId: String?): List<MediaItem> {
        if (queueLastId == null || queueLastId != lazyAfterId) return emptyList()
        if (lazyRest.isEmpty()) {
            // Reproducción automática como YouTube (solo canciones sueltas, no álbumes ni listas).
            if (!autoplayAllowed || !queueLastId.startsWith("piped:") || autoplayFor == queueLastId) return emptyList()
            val artist = autoplayArtist
            val candidates = withContext(Dispatchers.IO) {
                val sameArtist = if (artist != null && !artistDone) {
                    runCatching { OnlineMusic.songsByArtist(artist) }.getOrDefault(emptyList())
                } else emptyList()
                sameArtist.filter { it.id !in queuedIds }.ifEmpty {
                    runCatching { OnlineMusic.relatedTo(queueLastId.removePrefix("piped:")) }.getOrDefault(emptyList())
                }
            }
            artistDone = true
            autoplayFor = queueLastId
            lazyRest = candidates.filter { it.id !in queuedIds }
            if (lazyRest.isEmpty()) return emptyList()
        }
        // Si un tramo completo no tiene audio disponible, se intenta con el siguiente en vez de cortar la lista.
        var tries = 0
        while (lazyRest.isNotEmpty() && tries < 3) {
            val queue = lazyRest.take(chunk)
            val items = buildItems(queue) // si se cancela aquí, el tramo no se pierde
            lazyRest = lazyRest.drop(queue.size)
            if (items.isNotEmpty()) {
                lazyAfterId = items.last().mediaId
                queuedIds.addAll(items.map { it.mediaId })
                return items
            }
            tries++
        }
        notice = "No se pudieron cargar las siguientes canciones. Revisa tu internet."
        return emptyList()
    }

    // "Ver video oficial": busca el video en YouTube y lo abre con su reproductor oficial.
    fun playOfficialVideo(title: String, artist: String) {
        if (BuildConfig.YOUTUBE_API_KEY.isBlank()) {
            notice = "Falta la clave de YouTube para ver videos."
            return
        }
        viewModelScope.launch {
            try {
                val response = YouTubeClient.api.search("$artist $title official video", BuildConfig.YOUTUBE_API_KEY)
                val songs = response.items.mapNotNull { it.toSong() }.distinctBy { it.youtubeId }
                if (songs.isEmpty()) notice = "No encontré el video oficial." else play(songs, 0)
            } catch (e: Exception) {
                notice = "No se pudo abrir el video de YouTube."
            }
        }
    }

    // =====================  Reproducción  =====================

    private var originalQueue: List<Song> = emptyList()

    var shuffle by mutableStateOf(false)
        private set
    var repeatMode by mutableStateOf(RepeatMode.OFF)
        private set

    // Sube cada vez que hay que repetir la misma canción (modo repetir una).
    var replayTick by mutableStateOf(0)
        private set

    val canNext: Boolean
        get() = hasNext || (repeatMode == RepeatMode.ALL && queue.size > 1)

    fun play(list: List<Song>, position: Int) {
        originalQueue = list
        val chosen = list.getOrNull(position)
        if (shuffle && chosen != null) {
            queue = listOf(chosen) + list.filter { it.youtubeId != chosen.youtubeId }.shuffled()
            index = 0
        } else {
            queue = list
            index = position
        }
    }

    fun jumpTo(position: Int) {
        if (position in queue.indices) index = position
    }

    fun next() {
        if (hasNext) {
            index += 1
        } else if (repeatMode == RepeatMode.ALL && queue.isNotEmpty()) {
            index = 0
        }
    }

    fun previous() {
        if (hasPrevious) index -= 1
    }

    // Se llama cuando termina una canción.
    fun onTrackEnded() {
        if (repeatMode == RepeatMode.ONE) replayTick += 1 else next()
    }

    fun toggleShuffle() {
        val song = current
        if (!shuffle) {
            originalQueue = queue
            if (song != null) {
                queue = listOf(song) + queue.filter { it.youtubeId != song.youtubeId }.shuffled()
                index = 0
            }
        } else if (originalQueue.isNotEmpty()) {
            queue = originalQueue
            index = queue.indexOfFirst { it.youtubeId == song?.youtubeId }.coerceAtLeast(0)
        }
        shuffle = !shuffle
    }

    fun cycleRepeat() {
        repeatMode = when (repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
    }

    // "En bucle": reproduce tus canciones favoritas una y otra vez.
    fun playFavoritesLoop() {
        if (favorites.isEmpty()) {
            notice = "Aún no tienes canciones que te gusten."
            return
        }
        shuffle = false
        play(favorites, 0)
        repeatMode = RepeatMode.ALL
    }

    // "Mix aleatorio": mezcla lo que escuchaste, tus favoritas y lo que está en tendencia.
    fun playMix() {
        val pool = (recents + favorites + trending).distinctBy { it.youtubeId }
        if (pool.isEmpty()) {
            notice = "Todavía no hay canciones para mezclar."
            return
        }
        shuffle = false
        play(pool.shuffled(), 0)
    }

    fun closePlayer() {
        queue = emptyList()
        originalQueue = emptyList()
        index = -1
    }

    // =====================  Favoritos  =====================

    fun isFavorite(song: Song) = favorites.any { it.youtubeId == song.youtubeId }

    fun toggleFavorite(song: Song) {
        val adding = !isFavorite(song)
        favorites = if (adding) {
            favorites + song
        } else {
            favorites.filterNot { it.youtubeId == song.youtubeId }
        }
        cacheFavorites()
        viewModelScope.launch {
            try {
                withToken { token ->
                    if (adding) {
                        SupabaseClient.api.addFavorite(
                            "Bearer $token",
                            FavoriteRow(song.youtubeId, song.title, song.artist, song.thumbnail)
                        )
                    } else {
                        SupabaseClient.api.removeFavorite("Bearer $token", "eq.${song.youtubeId}")
                    }
                }
            } catch (e: Exception) {
                // Queda guardado en el celular y se vuelve a sincronizar al abrir la app.
            }
        }
    }

    private fun syncFavorites() {
        viewModelScope.launch {
            try {
                val rows = withToken { token -> SupabaseClient.api.favorites("Bearer $token") } ?: return@launch
                favorites = rows.map { Song(it.youtubeId, it.title, it.artist, it.thumbnail) }
                cacheFavorites()
            } catch (e: Exception) {
                // Sin conexión: se muestran los favoritos guardados en el celular.
            }
        }
    }

    private fun cacheFavorites() {
        val userId = session?.userId ?: return
        prefs.edit().putString(favoritesKey(userId), gson.toJson(favorites)).apply()
    }

    private fun loadFavorites(): List<Song> {
        val userId = session?.userId ?: return emptyList()
        val json = prefs.getString(favoritesKey(userId), null) ?: return emptyList()
        return try {
            gson.fromJson(json, Array<Song>::class.java).toList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun favoritesKey(userId: String) = "favorites_$userId"

    // =====================  Mi música (audio propio)  =====================

    fun loadTracks() {
        viewModelScope.launch {
            try {
                val rows = withToken { token -> SupabaseClient.api.tracks("Bearer $token") } ?: return@launch
                tracks = rows.map {
                    Track(it.id, it.title, it.artist, it.storagePath, it.mimeType ?: "audio/mpeg")
                }
            } catch (e: Exception) {
                // Sin conexión: se conserva la lista que ya estaba en pantalla.
            }
        }
    }

    fun uploadTracks(resolver: ContentResolver, uris: List<Uri>) {
        if (uris.isEmpty() || uploading) return
        viewModelScope.launch {
            uploading = true
            var done = 0
            var failed = 0
            for (uri in uris) {
                try {
                    if (uploadOne(resolver, uri)) done++ else failed++
                } catch (e: Exception) {
                    failed++
                }
            }
            uploading = false
            loadTracks()
            notice = when {
                failed == 0 -> if (done == 1) "Canción subida." else "$done canciones subidas."
                done == 0 -> "No se pudo subir la música."
                else -> "$done subidas, $failed con error."
            }
        }
    }

    private suspend fun uploadOne(resolver: ContentResolver, uri: Uri): Boolean {
        val userId = session?.userId ?: return false
        var name = "Sin título"
        var size = -1L
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(0)?.let { name = it }
                    if (!cursor.isNull(1)) size = cursor.getLong(1)
                }
            }
        if (size > MAX_UPLOAD_BYTES) {
            notice = "«$name» pesa más de 50 MB."
            return false
        }
        val type = resolver.getType(uri)
        val mime = if (type != null && type.startsWith("audio/")) type else "audio/mpeg"
        val ext = name.substringAfterLast('.', "").lowercase().filter { it.isLetterOrDigit() }.take(5).ifEmpty { "mp3" }
        val path = "$userId/${UUID.randomUUID()}.$ext"
        val title = name.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { "Sin título" }.take(200)

        var status = uploadObject(resolver, uri, path, mime, size, session?.accessToken ?: return false)
        if (status == 401) {
            // El token caducó: se renueva una vez y se reintenta.
            val current = session ?: return false
            val response = SupabaseClient.api.refresh(RefreshRequest(current.refreshToken))
            saveSession(response)
            status = uploadObject(resolver, uri, path, mime, size, session?.accessToken ?: return false)
        }
        if (status !in 200..299) return false

        val saved = withToken { token ->
            SupabaseClient.api.addTrack("Bearer $token", NewTrack(title, "", path, maxOf(size, 0L), mime))
        }
        return saved?.isSuccessful == true
    }

    private suspend fun uploadObject(
        resolver: ContentResolver,
        uri: Uri,
        path: String,
        mime: String,
        size: Long,
        token: String
    ): Int = withContext(Dispatchers.IO) {
        val body = object : RequestBody() {
            // El tipo se manda como cabecera aparte (más abajo); OkHttp la respeta si esto es null.
            override fun contentType() = null
            override fun contentLength() = size
            override fun writeTo(sink: BufferedSink) {
                resolver.openInputStream(uri)?.use { input -> input.copyTo(sink.outputStream()) }
            }
        }
        val request = Request.Builder()
            .url("${BuildConfig.SUPABASE_URL}/storage/v1/object/music/$path")
            .header("apikey", BuildConfig.SUPABASE_KEY)
            .header("Authorization", "Bearer $token")
            .header("Content-Type", mime)
            .post(body)
            .build()
        uploadClient.newCall(request).execute().use { it.code }
    }

    fun deleteTrack(track: Track) {
        tracks = tracks.filterNot { it.id == track.id }
        viewModelScope.launch {
            try {
                withToken { token -> SupabaseClient.api.deleteTrack("Bearer $token", "eq.${track.id}") }
                withToken { token -> SupabaseClient.api.deleteObject("Bearer $token", track.path) }
            } catch (e: Exception) {
                notice = "No se pudo borrar la canción."
                loadTracks()
            }
        }
    }

    // Pide enlaces temporales (12 horas) para escuchar la cola desde el bucket privado.
    // Devuelve la cola lista y la posición de la canción elegida dentro de ella.
    suspend fun prepareQueue(list: List<Track>, start: Int): Pair<List<MediaItem>, Int>? {
        return try {
            val signed = withToken { token ->
                SupabaseClient.api.signUrls("Bearer $token", SignRequest(43200, list.map { it.path }))
            } ?: return null
            val urls = signed.filter { it.signedURL != null }.associate { it.path to it.signedURL!! }
            val playable = list.filter { urls.containsKey(it.path) }
            val items = playable.map { t ->
                MediaItem.Builder()
                    .setMediaId(t.id)
                    .setUri(BuildConfig.SUPABASE_URL + "/storage/v1" + urls.getValue(t.path))
                    // Cast exige el tipo de archivo para poder mandarlo a la bocina.
                    .setMimeType(t.mimeType)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle(t.title)
                            .setArtist(t.artist.ifBlank { "Mi música" })
                            .build()
                    )
                    .build()
            }
            val chosen = list.getOrNull(start)
            val startIndex = playable.indexOfFirst { it.id == chosen?.id }.coerceAtLeast(0)
            if (items.isEmpty()) {
                notice = "No se pudo preparar la reproducción."
                null
            } else {
                items to startIndex
            }
        } catch (e: Exception) {
            notice = "No se pudo preparar la reproducción."
            null
        }
    }

    // =====================  Playlists  =====================

    fun clearNotice() {
        notice = null
    }

    // =====================  Inicio  =====================

    fun selectHomeMode(mode: HomeMode) {
        homeMode = mode
        if (mode == HomeMode.PODCASTS && podcasts.isEmpty()) loadFeed(mode)
        if (mode == HomeMode.LIVE && liveNow.isEmpty()) loadFeed(mode)
    }

    fun loadTrending() {
        if (BuildConfig.YOUTUBE_API_KEY.isBlank() || trending.isNotEmpty()) return
        viewModelScope.launch {
            try {
                val response = YouTubeClient.api.trending(BuildConfig.YOUTUBE_API_KEY)
                trending = response.items
                    .filter { it.status?.embeddable != false }
                    .mapNotNull { it.toSong() }
                    .distinctBy { it.youtubeId }
            } catch (e: Exception) {
                // Si falla, el Inicio simplemente no muestra la sección de lanzamientos.
            }
        }
    }

    private fun loadFeed(mode: HomeMode) {
        if (BuildConfig.YOUTUBE_API_KEY.isBlank()) {
            notice = "Falta la clave de YouTube."
            return
        }
        viewModelScope.launch {
            feedLoading = true
            try {
                val key = BuildConfig.YOUTUBE_API_KEY
                val response = if (mode == HomeMode.PODCASTS) {
                    YouTubeClient.api.search("podcast en español", key, category = null)
                } else {
                    YouTubeClient.api.search("música en vivo", key, eventType = "live")
                }
                val songs = response.items.mapNotNull { it.toSong() }.distinctBy { it.youtubeId }
                if (mode == HomeMode.PODCASTS) podcasts = songs else liveNow = songs
            } catch (e: HttpException) {
                notice = "No se pudo cargar (${e.code()})."
            } catch (e: IOException) {
                notice = "Sin conexión a internet."
            } finally {
                feedLoading = false
            }
        }
    }

    fun addRecent(song: Song) {
        recents = (listOf(song) + recents.filter { it.youtubeId != song.youtubeId }).take(20)
        val userId = session?.userId ?: return
        prefs.edit().putString("recents_$userId", gson.toJson(recents)).apply()
    }

    private fun loadRecents(): List<Song> {
        val userId = session?.userId ?: return emptyList()
        val json = prefs.getString("recents_$userId", null) ?: return emptyList()
        return try {
            gson.fromJson(json, Array<Song>::class.java).toList()
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun VideoItem.toSong(): Song? {
        val videoId = id ?: return null
        val s = snippet ?: return null
        return Song(
            youtubeId = videoId,
            title = decode(s.title.orEmpty()),
            artist = decode(s.channelTitle.orEmpty()),
            thumbnail = s.thumbnails?.medium?.url.orEmpty()
        )
    }

    fun loadPlaylists() {
        viewModelScope.launch {
            try {
                val rows = withToken { token -> SupabaseClient.api.playlists("Bearer $token") } ?: return@launch
                playlists = rows.map { Playlist(it.id, it.name) }
            } catch (e: Exception) {
                // Sin conexión: se conservan las playlists que ya estaban en pantalla.
            }
        }
    }

    fun createPlaylist(name: String, firstSong: Song? = null) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            try {
                val created = withToken { token ->
                    SupabaseClient.api.createPlaylist("Bearer $token", NewPlaylist(clean))
                }?.firstOrNull()
                if (created == null) {
                    notice = "No se pudo crear la playlist."
                    return@launch
                }
                val playlist = Playlist(created.id, created.name)
                playlists = listOf(playlist) + playlists
                notice = "Playlist «${playlist.name}» creada."
                if (firstSong != null) addToPlaylist(playlist, firstSong)
            } catch (e: Exception) {
                notice = "No se pudo crear la playlist."
            }
        }
    }

    fun deletePlaylist(playlist: Playlist) {
        playlists = playlists.filterNot { it.id == playlist.id }
        if (openPlaylist?.id == playlist.id) closeOpenPlaylist()
        viewModelScope.launch {
            try {
                withToken { token -> SupabaseClient.api.deletePlaylist("Bearer $token", "eq.${playlist.id}") }
            } catch (e: Exception) {
                notice = "No se pudo borrar la playlist."
                loadPlaylists()
            }
        }
    }

    fun showPlaylist(playlist: Playlist) {
        openPlaylist = playlist
        openPlaylistSongs = emptyList()
        loadPlaylistSongs(playlist)
    }

    fun closeOpenPlaylist() {
        openPlaylist = null
        openPlaylistSongs = emptyList()
    }

    private fun loadPlaylistSongs(playlist: Playlist) {
        viewModelScope.launch {
            try {
                val rows = withToken { token ->
                    SupabaseClient.api.playlistSongs("Bearer $token", "eq.${playlist.id}")
                } ?: return@launch
                if (openPlaylist?.id == playlist.id) {
                    openPlaylistSongs = rows.map { Song(it.youtubeId, it.title, it.artist, it.thumbnail) }
                }
            } catch (e: Exception) {
                notice = "No se pudieron cargar las canciones."
            }
        }
    }

    fun addToPlaylist(playlist: Playlist, song: Song) {
        viewModelScope.launch {
            try {
                val response = withToken { token ->
                    SupabaseClient.api.addPlaylistSong(
                        "Bearer $token",
                        PlaylistSongRow(playlist.id, song.youtubeId, song.title, song.artist, song.thumbnail)
                    )
                }
                // 409 significa que la canción ya estaba en la playlist.
                if (response != null && !response.isSuccessful && response.code() != 409) {
                    notice = "No se pudo agregar la canción."
                    return@launch
                }
                notice = "Agregada a «${playlist.name}»."
                if (openPlaylist?.id == playlist.id) loadPlaylistSongs(playlist)
            } catch (e: Exception) {
                notice = "No se pudo agregar la canción."
            }
        }
    }

    fun removeFromPlaylist(playlist: Playlist, song: Song) {
        openPlaylistSongs = openPlaylistSongs.filterNot { it.youtubeId == song.youtubeId }
        viewModelScope.launch {
            try {
                withToken { token ->
                    SupabaseClient.api.removePlaylistSong(
                        "Bearer $token",
                        "eq.${playlist.id}",
                        "eq.${song.youtubeId}"
                    )
                }
            } catch (e: Exception) {
                notice = "No se pudo quitar la canción."
                loadPlaylistSongs(playlist)
            }
        }
    }

    private fun SearchItem.toSong(): Song? {
        val videoId = id?.videoId ?: return null
        val s = snippet ?: return null
        return Song(
            youtubeId = videoId,
            title = decode(s.title.orEmpty()),
            artist = decode(s.channelTitle.orEmpty()),
            thumbnail = s.thumbnails?.medium?.url.orEmpty()
        )
    }

    // La API devuelve entidades HTML (&amp;, &#39;) dentro de los títulos.
    private fun decode(text: String): String =
        HtmlCompat.fromHtml(text, HtmlCompat.FROM_HTML_MODE_LEGACY).toString()

    private companion object {
        const val MAX_UPLOAD_BYTES = 50L * 1024 * 1024
        val uploadClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .writeTimeout(5, TimeUnit.MINUTES)
                .readTimeout(60, TimeUnit.SECONDS)
                .build()
        }
        const val KEY_ACCESS = "s_access"
        const val KEY_REFRESH = "s_refresh"
        const val KEY_USER_ID = "s_uid"
        const val KEY_EMAIL = "s_email"
    }
}
