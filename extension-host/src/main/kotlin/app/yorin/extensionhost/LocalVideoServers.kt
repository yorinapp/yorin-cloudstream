package app.yorin.extensionhost

import eu.kanade.tachiyomi.animesource.AnimeSource
import eu.kanade.tachiyomi.animesource.model.HttpServer
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import fi.iki.elonen.NanoHTTPD
import java.util.IdentityHashMap

/**
 * The local HTTP servers of Aniyomi sources (lib 17, `createHttpServer`), as Aniyomi runs them: a video whose address
 * or a track's starts with [HttpServer.PLACEHOLDER_URL] gets the address of its source's server instead, which is
 * started then (one per source, on 127.0.0.1) and stopped with its extension.
 */
internal class LocalVideoServers {
    private val servers = IdentityHashMap<AnimeHttpSource, HttpServer>()

    fun onLocalServer(source: AnimeHttpSource, video: Video): Video {
        val placeholder = HttpServer.PLACEHOLDER_URL
        fun Track.uses() = url.startsWith(placeholder)
        if (!video.videoUrl.startsWith(placeholder) && video.subtitleTracks.none { it.uses() } && video.audioTracks.none { it.uses() }) {
            return video
        }
        val server = synchronized(servers) {
            servers[source] ?: source.createHttpServer()?.also {
                it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, true)
                servers[source] = it
            }
        } ?: return video
        fun String.local() = if (startsWith(placeholder)) server.url + removePrefix(placeholder) else this
        fun List<Track>.local() = map { if (it.uses()) Track(it.url.local(), it.lang) else it }
        return video.copy(
            videoUrl = video.videoUrl.local(),
            subtitleTracks = video.subtitleTracks.local(),
            audioTracks = video.audioTracks.local(),
        ).also { it.url = video.url }
    }

    fun stop(sources: List<AnimeSource>) = synchronized(servers) {
        for (source in sources) (source as? AnimeHttpSource)?.let { servers.remove(it)?.stop() }
    }
}
