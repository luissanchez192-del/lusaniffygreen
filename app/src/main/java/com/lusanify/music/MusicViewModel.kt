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

class MusicViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("lusanify", Context.MODE_PRIVATE)
    private val gson = Gson()

    var query by mutableStateOf("")
    var results by mutableStateOf<List<Song>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var favorites by mutableStateOf(loadFavorites())
        private set

    var queue by mutableStateOf<List<Song>>(emptyList())
        private set
    var index by mutableStateOf(-1)
        private set

    val current: Song? get() = queue.getOrNull(index)
    val hasNext: Boolean get() = index in 0 until queue.lastIndex
    val hasPrevious: Boolean get() = index > 0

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
                results = response.items.mapNotNull { it.toSong() }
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

    fun play(list: List<Song>, position: Int) {
        queue = list
        index = position
    }

    fun next() {
        if (hasNext) index += 1
    }

    fun previous() {
        if (hasPrevious) index -= 1
    }

    fun isFavorite(song: Song) = favorites.any { it.youtubeId == song.youtubeId }

    fun toggleFavorite(song: Song) {
        favorites = if (isFavorite(song)) {
            favorites.filterNot { it.youtubeId == song.youtubeId }
        } else {
            favorites + song
        }
        prefs.edit().putString(FAVORITES_KEY, gson.toJson(favorites)).apply()
    }

    private fun loadFavorites(): List<Song> {
        val json = prefs.getString(FAVORITES_KEY, null) ?: return emptyList()
        return try {
            gson.fromJson(json, Array<Song>::class.java).toList()
        } catch (e: Exception) {
            emptyList()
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
        const val FAVORITES_KEY = "favorites"
    }
}
