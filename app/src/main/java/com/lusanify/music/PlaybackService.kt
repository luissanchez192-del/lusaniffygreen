package com.lusanify.music

import android.content.Intent
import androidx.media3.cast.CastPlayer
import androidx.media3.cast.SessionAvailabilityListener
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import android.net.Uri
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.android.gms.cast.framework.CastContext

// Servicio de primer plano: mantiene la música sonando con la pantalla apagada y
// reparte la reproducción entre el teléfono (ExoPlayer) y una bocina (CastPlayer).
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var castPlayer: CastPlayer? = null

    override fun onCreate() {
        super.onCreate()
        // Los enlaces de audio de YouTube solo responden bien con el User-Agent del cliente que los generó.
        val http = ResolvingDataSource.Factory(DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)) { spec ->
            val ua = youtubeUserAgent(spec.uri)
            if (ua != null) spec.withAdditionalHeaders(mapOf("User-Agent" to ua)) else spec
        }
        val exo = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        exoPlayer = exo
        // Si una canción no se puede reproducir (enlace caído), se pasa a la siguiente en vez de detener la lista.
        exo.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (exo.hasNextMediaItem()) {
                    exo.seekToNextMediaItem()
                    exo.prepare()
                    exo.play()
                }
            }
        })

        // Si el teléfono no tiene Google Play Services, simplemente no hay Cast.
        val cast = try {
            CastPlayer(CastContext.getSharedInstance(this))
        } catch (e: Exception) {
            null
        }
        castPlayer = cast

        val start: Player = if (cast != null && cast.isCastSessionAvailable) cast else exo
        session = MediaSession.Builder(this, start).build()

        cast?.setSessionAvailabilityListener(object : SessionAvailabilityListener {
            override fun onCastSessionAvailable() = switchTo(cast)
            override fun onCastSessionUnavailable() = switchTo(exo)
        })
    }

    private fun youtubeUserAgent(uri: Uri): String? {
        if (uri.host?.contains("googlevideo.com") != true) return null
        return when (uri.getQueryParameter("c")) {
            "IOS" -> "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
            "ANDROID" -> "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip"
            "ANDROID_VR" -> "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
            else -> null
        }
    }

    // Pasa la cola, la canción y la posición de un reproductor al otro.
    private fun switchTo(target: Player) {
        val current = session?.player ?: return
        if (current === target) return
        val items = (0 until current.mediaItemCount).map { current.getMediaItemAt(it) }
        val index = current.currentMediaItemIndex
        val position = current.currentPosition
        val wasPlaying = current.playWhenReady
        current.stop()
        current.clearMediaItems()
        if (items.isNotEmpty()) {
            target.setMediaItems(items, index, position)
            target.playWhenReady = wasPlaying
            target.prepare()
        }
        session?.player = target
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    // Si cierras la app desde recientes: sigue sonando solo si había música reproduciéndose.
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        castPlayer?.setSessionAvailabilityListener(null)
        castPlayer?.release()
        exoPlayer?.release()
        session?.release()
        session = null
        super.onDestroy()
    }
}
