package app.yorin.server

import fi.iki.elonen.NanoHTTPD
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

/** Small helpers shared by the tests: an HTTP client and a static file server. */
object TestHttp {
    private val client = HttpClient.newHttpClient()

    fun get(url: String, headers: Map<String, String> = emptyMap()): HttpResponse<String> {
        val b = HttpRequest.newBuilder(URI(url)).GET()
        headers.forEach { (k, v) -> b.header(k, v) }
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString())
    }

    fun post(url: String, body: String, headers: Map<String, String> = mapOf("Content-Type" to "application/json")): HttpResponse<String> {
        val b = HttpRequest.newBuilder(URI(url)).POST(HttpRequest.BodyPublishers.ofString(body))
        headers.forEach { (k, v) -> b.header(k, v) }
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString())
    }

    /** Serves the files under [root] on a random loopback port; [extra] answers paths that aren't files. */
    fun staticServer(root: File, extra: (String) -> Pair<String, ByteArray>? = { null }): NanoHTTPD =
        object : NanoHTTPD("127.0.0.1", 0) {
            override fun serve(session: IHTTPSession): Response {
                extra(session.uri)?.let { (type, bytes) ->
                    return newFixedLengthResponse(Response.Status.OK, type, bytes.inputStream(), bytes.size.toLong())
                }
                val file = File(root, session.uri.trimStart('/'))
                return if (file.isFile && file.canonicalPath.startsWith(root.canonicalPath)) {
                    val bytes = file.readBytes()
                    newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", bytes.inputStream(), bytes.size.toLong())
                } else {
                    newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "not found")
                }
            }
        }.also { it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }

    /**
     * A GET written by hand, so the Host header can be anything (java.net.http won't set it). With [host] null the
     * request is HTTP/1.0 without a Host. Returns the status and the body.
     */
    fun rawGet(port: Int, path: String, host: String?): Pair<Int, String> {
        java.net.Socket("127.0.0.1", port).use { s ->
            val head = if (host == null) "GET $path HTTP/1.0\r\n\r\n" else "GET $path HTTP/1.1\r\nHost: $host\r\nConnection: close\r\n\r\n"
            s.getOutputStream().write(head.toByteArray(Charsets.ISO_8859_1))
            s.getOutputStream().flush()
            val text = String(s.getInputStream().readBytes(), Charsets.UTF_8)
            return text.substringBefore("\r\n").split(' ')[1].toInt() to text.substringAfter("\r\n\r\n")
        }
    }

    fun resource(path: String): File = File(TestHttp::class.java.getResource(path)!!.toURI())
}
