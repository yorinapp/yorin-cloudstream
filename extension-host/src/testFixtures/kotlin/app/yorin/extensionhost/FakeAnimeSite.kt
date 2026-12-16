package app.yorin.extensionhost

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/**
 * A made-up anime site for the example Aniyomi extension, on two local hosts as such sites are spread: the site
 * itself (lists, details, episode pages, a player page, hoster pages, the repository under `/repo/`) and a "cdn"
 * for streams and subtitles. Both are 127.0.0.1 servers standing in for example.org-style hosts; nothing real is
 * reached. The site checks the example client's header and the source's Referer; the cdn serves a stream only with
 * the headers the video carries, as a player would have to send them.
 */
class FakeAnimeSite : AutoCloseable {
    private val site = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val cdn = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)

    val baseUrl: String get() = "http://127.0.0.1:${site.address.port}"
    val cdnUrl: String get() = "http://127.0.0.1:${cdn.address.port}"

    /** Files of the repository under `/repo/`. */
    val repoFiles = ConcurrentHashMap<String, ByteArray>()
    val requests = CopyOnWriteArrayList<String>()

    init {
        site.createContext("/") { ex -> guard(ex) { handleSite(ex) } }
        cdn.createContext("/") { ex -> guard(ex) { handleCdn(ex) } }
        site.start()
        cdn.start()
    }

    private fun guard(ex: HttpExchange, block: () -> Unit) = try {
        requests += "${ex.requestMethod} ${ex.localAddress.port} ${ex.requestURI}"
        block()
    } catch (t: Throwable) {
        send(ex, 500, "text/plain", t.toString().toByteArray())
    }

    private fun handleSite(ex: HttpExchange) {
        val path = ex.requestURI.path
        if (path.startsWith("/repo/")) {
            val bytes = repoFiles[path.removePrefix("/repo/")] ?: return send(ex, 404, "text/plain", ByteArray(0))
            return send(ex, 200, "application/octet-stream", bytes)
        }
        if (ex.requestHeaders.getFirst("X-Example-Client") != "1") return html(ex, 403, "missing client header")
        if (ex.requestHeaders.getFirst("Referer") != "$baseUrl/") return html(ex, 403, "missing referer")
        val query = query(ex)
        val parts = path.trim('/').split('/')
        when {
            parts.size == 1 && parts[0] in setOf("popular", "latest") -> {
                val page = query["page"]?.firstOrNull()?.toInt() ?: 1
                val kind = parts[0].replaceFirstChar(Char::uppercase)
                val items = (1..3).map { n -> (page - 1) * 3 + n }.map { it to "$kind Show $it" }
                html(ex, 200, list(items, hasNext = page < 2))
            }
            parts.size == 1 && parts[0] == "search" -> {
                val describe = query.entries.filter { it.key != "page" }.sortedBy { it.key }
                    .joinToString(" ") { (k, v) -> "$k=${v.joinToString(",")}" }
                html(ex, 200, list(listOf(7 to "Found $describe"), hasNext = false))
            }
            parts.size == 2 && parts[0] == "anime" -> {
                val n = parts[1]
                html(
                    ex, 200,
                    """
                    <h1>Example Show $n</h1><img class="cover" src="/img/cover-$n.jpg"><img class="banner" src="/img/banner-$n.jpg">
                    <span class="studio">Studio Example</span><p class="description">A made-up show.</p>
                    <span class="genre">Action</span><span class="genre">Comedy</span><span class="status">Completed</span>
                    <ul>
                      <li class="episode" data-number="2"><a href="/watch/$n-2">Episode 2</a><span class="date">2026-02-01</span></li>
                      <li class="episode filler" data-number="1"><a href="/watch/$n-1">Episode 1</a><span class="date">2026-01-01</span></li>
                    </ul>
                    """.trimIndent(),
                )
            }
            // An episode page as lib 14 extensions read it: two videos with a stream address, one with only a player
            // page (resolved by videoUrlParse), subtitles and an audio track.
            parts.size == 2 && parts[0] == "watch" -> {
                val id = parts[1]
                html(
                    ex, 200,
                    """
                    <div class="video" data-quality="1080p" data-src="$cdnUrl/stream/$id/1080.m3u8"></div>
                    <div class="video" data-quality="480p" data-src="$cdnUrl/stream/$id/480.m3u8"></div>
                    <div class="video" data-quality="720p" data-page="/player/$id-720"></div>
                    <track kind="subtitles" srclang="English" src="$cdnUrl/subs/$id.en.vtt">
                    <track kind="subtitles" srclang="Japanese" src="$cdnUrl/subs/$id.ja.vtt">
                    <audio data-lang="Japanese" src="$cdnUrl/audio/$id.ja.m4a"></audio>
                    """.trimIndent(),
                )
            }
            parts.size == 2 && parts[0] == "player" -> {
                val (id, quality) = parts[1].substringBeforeLast('-') to parts[1].substringAfterLast('-')
                html(ex, 200, """<video><source src="$cdnUrl/stream/$id/$quality.m3u8"></video>""")
            }
            // Hosters, as lib 16 extensions read them: one with its videos inline, one lazy (its own page), one
            // whose page fails.
            parts.size == 2 && parts[0] == "hosters" -> {
                val id = parts[1]
                html(
                    ex, 200,
                    """
                    <div class="hoster" data-name="Inline Player"><source data-quality="360p" src="$cdnUrl/stream/$id/360.m3u8"></div>
                    <div class="hoster" data-name="Lazy Player" data-url="/hoster/lazy/$id"></div>
                    <div class="hoster" data-name="Broken Player" data-url="/hoster/broken/$id"></div>
                    """.trimIndent(),
                )
            }
            parts.size == 3 && parts[0] == "hoster" && parts[1] == "lazy" -> {
                val id = parts[2]
                html(
                    ex, 200,
                    """
                    <source data-quality="720p" src="$cdnUrl/stream/$id/720.m3u8">
                    <source data-quality="1080p" data-resolve="$cdnUrl/stream/$id/1080.m3u8">
                    <source data-quality="240p" data-resolve="gone">
                    """.trimIndent(),
                )
            }
            parts.size == 3 && parts[0] == "hoster" && parts[1] == "broken" -> html(ex, 500, "down")
            parts.size == 2 && parts[0] == "img" -> send(ex, 200, "image/jpeg", parts[1].toByteArray())
            else -> html(ex, 404, "not found")
        }
    }

    private fun handleCdn(ex: HttpExchange) {
        val parts = ex.requestURI.path.trim('/').split('/')
        when {
            parts.size == 3 && parts[0] == "stream" -> {
                if (ex.requestHeaders.getFirst("Referer") != "$baseUrl/" ||
                    ex.requestHeaders.getFirst("X-Example-Stream") != "1"
                ) {
                    return send(ex, 403, "text/plain", "missing stream headers".toByteArray())
                }
                send(ex, 200, "application/vnd.apple.mpegurl", "#EXTM3U\n# ${parts[1]} ${parts[2]}\n".toByteArray())
            }
            parts.size == 2 && parts[0] == "subs" -> send(ex, 200, "text/vtt", "WEBVTT\n".toByteArray())
            parts.size == 2 && parts[0] == "audio" -> send(ex, 200, "audio/mp4", ByteArray(4))
            else -> send(ex, 404, "text/plain", ByteArray(0))
        }
    }

    private fun list(items: List<Pair<Int, String>>, hasNext: Boolean) = buildString {
        for ((n, title) in items) append("""<div class="anime"><a href="/anime/$n"><img src="/img/cover-$n.jpg"></a><h3>$title</h3></div>""")
        if (hasNext) append("""<a class="next" href="#">Next</a>""")
    }

    private fun query(ex: HttpExchange): Map<String, List<String>> =
        ex.requestURI.rawQuery.orEmpty().split('&').filter { it.isNotEmpty() }.map {
            val (k, v) = (it.split('=', limit = 2) + "").take(2)
            URLDecoder.decode(k, "UTF-8") to URLDecoder.decode(v, "UTF-8")
        }.groupBy({ it.first }, { it.second })

    private fun html(ex: HttpExchange, code: Int, body: String) =
        send(ex, code, "text/html; charset=utf-8", "<html><body>$body</body></html>".toByteArray())

    private fun send(ex: HttpExchange, code: Int, type: String, body: ByteArray) {
        ex.responseHeaders.add("Content-Type", type)
        ex.sendResponseHeaders(code, if (body.isEmpty()) -1 else body.size.toLong())
        if (body.isNotEmpty()) ex.responseBody.use { it.write(body) } else ex.close()
    }

    override fun close() {
        site.stop(0)
        cdn.stop(0)
    }
}
