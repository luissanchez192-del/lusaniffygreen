package com.lusanify.music

import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.localization.Localization
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.util.concurrent.TimeUnit

// Descargador HTTP que necesita NewPipeExtractor (el mismo esquema que usa la app NewPipe).
private class NpDownloader(private val client: OkHttpClient) : Downloader() {
    override fun execute(request: Request): Response {
        val body = request.dataToSend()?.let { it.toRequestBody(null, 0, it.size) }
        val builder = okhttp3.Request.Builder()
            .method(request.httpMethod(), body)
            .url(request.url())
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; rv:128.0) Gecko/20100101 Firefox/128.0")
        request.headers().forEach { (name, values) ->
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 429) throw ReCaptchaException("reCAPTCHA solicitado", request.url())
            return Response(
                response.code,
                response.message,
                response.headers.toMultimap(),
                response.body?.string(),
                response.request.url.toString()
            )
        }
    }
}

// Búsqueda, listas y audio de YouTube extraídos en el propio teléfono con NewPipeExtractor.
object Yt {
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
    @Volatile private var ready = false

    private fun init() {
        if (ready) return
        synchronized(this) {
            if (!ready) {
                NewPipe.init(NpDownloader(client), Localization("es", "MX"), ContentCountry("MX"))
                ready = true
            }
        }
    }

    private fun videoId(url: String?) = url.orEmpty().substringAfter("v=", "").substringBefore("&")

    private fun toTrack(item: StreamInfoItem): OnlineTrack? {
        val id = videoId(item.url)
        if (id.isBlank() || item.duration <= 0L) return null
        val thumb = item.thumbnails.maxByOrNull { it.height }?.url
        return OnlineMusic.videoTrack(id, item.name, item.uploaderName, item.duration.toInt(), thumb)
    }

    fun searchSongs(query: String): List<OnlineTrack> {
        init()
        val ex = ServiceList.YouTube.getSearchExtractor(query, listOf(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS), "")
        ex.fetchPage()
        return ex.initialPage.items.filterIsInstance<StreamInfoItem>().mapNotNull { toTrack(it) }.take(25)
    }

    fun collections(query: String, albums: Boolean): List<OnlineCollection> {
        init()
        val filter = if (albums) YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS else YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS
        val ex = ServiceList.YouTube.getSearchExtractor(query, listOf(filter), "")
        ex.fetchPage()
        return ex.initialPage.items.filterIsInstance<PlaylistInfoItem>().mapNotNull { p ->
            val id = p.url.orEmpty().substringAfter("list=", "").substringBefore("&")
            if (id.isBlank()) return@mapNotNull null
            OnlineCollection(
                id = id,
                title = p.name.orEmpty().ifBlank { "Sin título" },
                subtitle = p.uploaderName.orEmpty().removeSuffix(" - Topic"),
                artwork = p.thumbnails.maxByOrNull { it.height }?.url.orEmpty(),
                trackCount = p.streamCount.toInt().coerceAtLeast(0),
                isAlbum = albums
            )
        }.distinctBy { it.id }
    }

    fun collectionTracks(id: String): List<OnlineTrack> {
        init()
        val url = "https://www.youtube.com/playlist?list=$id"
        val info = PlaylistInfo.getInfo(ServiceList.YouTube, url)
        val out = ArrayList<OnlineTrack>()
        info.relatedItems.forEach { s -> toTrack(s)?.let { out.add(it) } }
        var next = info.nextPage
        var pages = 0
        while (next != null && pages < 7) {
            val page = PlaylistInfo.getMoreItems(ServiceList.YouTube, url, next)
            page.items.forEach { s -> toTrack(s)?.let { out.add(it) } }
            next = page.nextPage
            pages++
        }
        return out.distinctBy { it.id }
    }

    // Enlace directo del mejor audio (AAC/M4A de preferencia).
    fun audioUrl(videoId: String): String {
        init()
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        val best = info.audioStreams
            .filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .sortedWith(
                compareByDescending<AudioStream> { it.format == MediaFormat.M4A }
                    .thenByDescending { it.averageBitrate }
            )
            .firstOrNull() ?: throw IOException("sin audio")
        return best.content
    }

    // Canciones que YouTube sugiere después de este video.
    fun related(videoId: String): List<OnlineTrack> {
        init()
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$videoId")
        return info.relatedItems.filterIsInstance<StreamInfoItem>()
            .filter { it.duration in 60L..720L }
            .mapNotNull { toTrack(it) }
            .filter { it.id != "piped:$videoId" }
    }
}
