package app.yorin.extensionhost

import eu.kanade.tachiyomi.animesource.model.HttpServer
import eu.kanade.tachiyomi.animesource.model.Track
import eu.kanade.tachiyomi.animesource.model.Video
import eu.kanade.tachiyomi.animesource.online.AnimeHttpSource
import fi.iki.elonen.NanoHTTPD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.URI

/**
 * Aniyomi lib 17 extensions serve some videos from their own local server (`createHttpServer`), naming it
 * `HttpServer.PLACEHOLDER_URL` in the video: the host starts the server and puts its address in.
 */
class LocalVideoServersTest {
    private class Served : HttpServer() {
        override fun serve(session: IHTTPSession): Response =
            newFixedLengthResponse(Response.Status.OK, "text/plain", "served ${session.uri}")
    }

    private class Source : AnimeHttpSource() {
        override val name = "Local"
        override val lang = "en"
        override val baseUrl = "https://site.example"
        override val supportsLatest = false
        var created = 0

        override fun createHttpServer(): HttpServer = Served().also { created++ }
    }

    private fun get(url: String): String = (URI(url).toURL().openConnection() as HttpURLConnection).run {
        inputStream.use { it.readBytes().decodeToString() }
    }

    @Test
    fun aPlaceholderVideoPlaysFromTheSourcesServer() {
        val servers = LocalVideoServers()
        val source = Source()
        val video = Video(
            videoUrl = "${HttpServer.PLACEHOLDER_URL}/stream/1.m3u8",
            videoTitle = "Local 720p",
            subtitleTracks = listOf(Track("${HttpServer.PLACEHOLDER_URL}/sub/en.vtt", "English"), Track("https://cdn.example/fr.vtt", "French")),
        )
        val local = servers.onLocalServer(source, video)
        assertTrue(local.videoUrl, local.videoUrl.matches(Regex("""http://127\.0\.0\.1:\d+/stream/1\.m3u8""")))
        assertEquals("served /stream/1.m3u8", get(local.videoUrl))
        assertEquals("served /sub/en.vtt", get(local.subtitleTracks[0].url))
        assertEquals("https://cdn.example/fr.vtt", local.subtitleTracks[1].url)

        // One server per source; other videos are left alone.
        servers.onLocalServer(source, video)
        assertEquals(1, source.created)
        val plain = Video(videoUrl = "https://cdn.example/1.m3u8", videoTitle = "CDN")
        assertSame(plain, servers.onLocalServer(source, plain))

        // Stopped with its extension.
        servers.stop(listOf(source))
        try {
            get(local.videoUrl)
            throw AssertionError("the server must be stopped")
        } catch (_: ConnectException) {
        }
    }
}
