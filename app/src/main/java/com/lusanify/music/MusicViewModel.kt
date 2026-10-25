package com.lusanify.music

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.text.HtmlCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.io.IOException

enum class RepeatMode { OFF, ALL, ONE }

enum class HomeMode { MUSIC, PODCASTS, LIVE }

data class Playlist(val id: String, val name: String)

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
        const val KEY_ACCESS = "s_access"
        const val KEY_REFRESH = "s_refresh"
        const val KEY_USER_ID = "s_uid"
        const val KEY_EMAIL = "s_email"
    }
}
