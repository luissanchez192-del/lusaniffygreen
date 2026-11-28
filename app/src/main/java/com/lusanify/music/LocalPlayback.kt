package com.lusanify.music

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

// Controla el PlaybackService desde la interfaz. Lo que se ve en pantalla (título, progreso,
// si suena en una bocina) sale de aquí.
class LocalPlayback(private val context: Context) {

    private var future: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private val pending = mutableListOf<(MediaController) -> Unit>()

    // Hay una canción propia cargada (sonando o en pausa).
    var active by mutableStateOf(false)
        private set
    var playing by mutableStateOf(false)
        private set
    var title by mutableStateOf("")
        private set
    var artist by mutableStateOf("")
        private set
    var mediaId by mutableStateOf<String?>(null)
        private set
    var artwork by mutableStateOf("")
        private set
    // De dónde viene la canción: Audius, Jamendo o Mi música.
    var source by mutableStateOf("")
        private set
    var position by mutableStateOf(0L)
        private set
    var duration by mutableStateOf(0L)
        private set
    var hasNext by mutableStateOf(false)
        private set
    var hasPrevious by mutableStateOf(false)
        private set
    // Cuántas canciones faltan en la cola después de la actual y cuál es la última de la cola.
    var itemsAhead by mutableStateOf(0)
        private set
    var lastMediaId by mutableStateOf<String?>(null)
        private set
    var queueSize by mutableStateOf(0)
        private set
    // Modo aleatorio del reproductor.
    var shuffle by mutableStateOf(false)
        private set

    // La música está sonando en una bocina Google Home / Chromecast y no en el teléfono.
    var casting by mutableStateOf(false)
        private set

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = sync(player)
    }

    fun connect() {
        if (future != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val built = MediaController.Builder(context, token).buildAsync()
        future = built
        built.addListener({
            val ready = try {
                built.get()
            } catch (e: Exception) {
                null
            }
            if (ready != null) {
                controller = ready
                ready.addListener(listener)
                sync(ready)
                pending.forEach { it(ready) }
                pending.clear()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun withController(block: (MediaController) -> Unit) {
        connect()
        val ready = controller
        if (ready != null) block(ready) else pending.add(block)
    }

    private fun sync(player: Player) {
        val item = player.currentMediaItem
        active = player.mediaItemCount > 0 && item != null
        playing = player.isPlaying
        title = item?.mediaMetadata?.title?.toString().orEmpty()
        artist = item?.mediaMetadata?.artist?.toString().orEmpty()
        mediaId = item?.mediaId
        artwork = item?.mediaMetadata?.artworkUri?.toString().orEmpty()
        source = item?.mediaMetadata?.albumTitle?.toString().orEmpty()
        duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
        position = player.currentPosition.coerceAtLeast(0L)
        hasNext = player.hasNextMediaItem()
        hasPrevious = player.hasPreviousMediaItem()
        queueSize = player.mediaItemCount
        shuffle = player.shuffleModeEnabled
        itemsAhead = (player.mediaItemCount - player.currentMediaItemIndex - 1).coerceAtLeast(0)
        lastMediaId = if (player.mediaItemCount > 0) player.getMediaItemAt(player.mediaItemCount - 1).mediaId else null
        casting = player.deviceInfo.playbackType == DeviceInfo.PLAYBACK_TYPE_REMOTE
    }

    fun refreshPosition() {
        controller?.let {
            position = it.currentPosition.coerceAtLeast(0L)
            duration = it.duration.takeIf { d -> d != C.TIME_UNSET && d > 0 } ?: duration
        }
    }

    fun playQueue(items: List<MediaItem>, startIndex: Int) = withController { c ->
        c.setMediaItems(items, startIndex, 0L)
        c.prepare()
        c.play()
    }

    fun appendItems(items: List<MediaItem>) = withController { c ->
        if (items.isNotEmpty()) c.addMediaItems(items)
    }

    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    fun toggle() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    fun previous() {
        controller?.seekToPreviousMediaItem()
    }

    fun seekTo(ms: Long) {
        controller?.seekTo(ms)
        position = ms
    }

    // Para y vacía la cola (por ejemplo, al empezar una canción de YouTube).
    fun stop() {
        controller?.let {
            it.pause()
            it.clearMediaItems()
        }
        active = false
        playing = false
    }

    fun release() {
        future?.let { MediaController.releaseFuture(it) }
        future = null
        controller = null
        pending.clear()
    }
}
