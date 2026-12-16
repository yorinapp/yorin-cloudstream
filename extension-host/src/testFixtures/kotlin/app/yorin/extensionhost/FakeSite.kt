package app.yorin.extensionhost

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.util.concurrent.ConcurrentHashMap

/**
 * A made-up manga site and extension repository on 127.0.0.1, for the example extension. The site checks what a
 * host must get right: the example client's own interceptor header, the source's headers, a cookie set on a
 * redirect and sent after it.
 */
class FakeSite(
    bind: String = "127.0.0.1",
    port: Int = 0,
    /** The address clients use (the demo binds every interface and is reached on the LAN address). */
    private val publicHost: String = bind,
) : AutoCloseable {
    private val server = HttpServer.create(InetSocketAddress(bind, port), 0)
    val baseUrl: String get() = "http://$publicHost:${server.address.port}"

    /** Files of the repository under `/repo/`. */
    val repoFiles = ConcurrentHashMap<String, ByteArray>()
    val requests = java.util.concurrent.CopyOnWriteArrayList<String>()

    init {
        server.createContext("/") { ex ->
            try {
                handle(ex)
            } catch (t: Throwable) {
                send(ex, 500, "text/plain", t.toString().toByteArray())
            }
        }
        server.start()
    }

    fun putRepoFile(path: String, file: File) {
        repoFiles[path] = file.readBytes()
    }

    private fun handle(ex: HttpExchange) {
        val path = ex.requestURI.path
        requests += "${ex.requestMethod} ${ex.requestURI}"
        if (path.startsWith("/repo/")) {
            val bytes = repoFiles[path.removePrefix("/repo/")] ?: return send(ex, 404, "text/plain", ByteArray(0))
            return send(ex, 200, "application/octet-stream", bytes)
        }
        if (ex.requestHeaders.getFirst("X-Example-Client") != "1") return html(ex, 403, "missing client header")
        if (ex.requestHeaders.getFirst("User-Agent").isNullOrBlank()) return html(ex, 403, "missing user agent")
        val query = query(ex)
        val parts = path.trim('/').split('/')
        when {
            parts.size == 2 && parts[1] in setOf("popular", "latest") -> {
                if (ex.requestHeaders.getFirst("Referer") != "$baseUrl/") return html(ex, 403, "missing referer")
                val page = query["page"]?.firstOrNull()?.toInt() ?: 1
                val lang = parts[0]
                val titles = (1..3).map { n -> (page - 1) * 3 + n to "${parts[1].replaceFirstChar(Char::uppercase)} $lang ${(page - 1) * 3 + n}" }
                html(ex, 200, list(titles, hasNext = page < 2))
            }
            parts.size == 2 && parts[1] == "search" -> {
                val describe = query.entries.filter { it.key != "page" }.sortedBy { it.key }
                    .joinToString(" ") { (k, v) -> "$k=${v.joinToString(",")}" }
                html(ex, 200, list(listOf(7 to "Found $describe"), hasNext = false))
            }
            parts.size == 2 && parts[0] == "manga" -> {
                ex.responseHeaders.add("Set-Cookie", "seen=${parts[1]}; Path=/")
                ex.responseHeaders.add("Location", "/title/${parts[1]}")
                send(ex, 302, "text/html", ByteArray(0))
            }
            parts.size == 2 && parts[0] == "title" -> {
                val cookie = ex.requestHeaders.getFirst("Cookie").orEmpty()
                if ("seen=${parts[1]}" !in cookie) return html(ex, 403, "no cookie")
                val n = parts[1]
                html(
                    ex, 200,
                    """
                    <h1>Example Title $n</h1><img class="cover" src="/img/cover-$n.png">
                    <span class="author">A. Writer</span><span class="artist">B. Drawer</span>
                    <p class="description">A made-up story.</p>
                    <span class="genre">Action</span><span class="genre">Comedy</span><span class="status">Ongoing</span>
                    <ul>
                      <li class="chapter" data-number="2"><a href="/chapter/$n-2">Chapter 2</a><span class="date">2026-02-01</span><span class="group">Group B</span></li>
                      <li class="chapter" data-number="1"><a href="/chapter/$n-1">Chapter 1</a><span class="date">2026-01-01</span><span class="group">Group A</span></li>
                    </ul>
                    """.trimIndent(),
                )
            }
            parts.size == 2 && parts[0] == "chapter" -> html(
                ex, 200,
                """<img class="page" src="/img/${parts[1]}-0.png"><img class="page" src="/img/${parts[1]}-1.png"><a class="page" href="/page/${parts[1]}-2">3</a>""",
            )
            parts.size == 2 && parts[0] == "page" -> html(ex, 200, """<img id="image" src="/img/${parts[1]}.png">""")
            parts.size == 2 && parts[0] == "img" -> send(ex, 200, "image/png", png(parts[1]))
            else -> html(ex, 404, "not found")
        }
    }

    private fun list(items: List<Pair<Int, String>>, hasNext: Boolean) = buildString {
        for ((n, title) in items) append("""<div class="manga"><a href="/manga/$n"><img src="/img/cover-$n.png"></a><h3>$title</h3></div>""")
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

    override fun close() = server.stop(0)

    companion object {
        /**
         * A small image that decodes (160 x 240, a colour from the name and the name written on it), so covers and pages
         * show in an app. Every name gives the same bytes.
         */
        fun png(name: String): ByteArray {
            val image = java.awt.image.BufferedImage(160, 240, java.awt.image.BufferedImage.TYPE_INT_RGB)
            val hue = (name.hashCode() and 0x7FFFFFFF) % 360 / 360f
            val g = image.createGraphics()
            g.paint = java.awt.GradientPaint(
                0f, 0f, java.awt.Color.getHSBColor(hue, 0.55f, 0.95f),
                0f, 240f, java.awt.Color.getHSBColor((hue + 0.12f) % 1f, 0.7f, 0.55f),
            )
            g.fillRect(0, 0, 160, 240)
            g.color = java.awt.Color.WHITE
            g.font = java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, 20)
            g.drawString(name.removeSuffix(".png"), 12, 126)
            g.dispose()
            return java.io.ByteArrayOutputStream().also { javax.imageio.ImageIO.write(image, "png", it) }.toByteArray()
        }
    }
}
