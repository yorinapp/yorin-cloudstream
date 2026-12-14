package app.yorin.cloudstream.server

import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.runBlocking

/**
 * The embedded HTTP server, bound to the loopback address only (never to a network interface). Requests are
 * handed to the [Router] on NanoHTTPD's own worker threads, so blocking on the suspend calls is fine here.
 */
class CompanionServer(private val router: Router, port: Int = 0) : NanoHTTPD(LOOPBACK, port) {

    override fun serve(session: IHTTPSession): Response {
        val method = session.method.name
        @Suppress("DEPRECATION")
        val query = session.parms.orEmpty()
        val body = try {
            readBody(session)
        } catch (_: Exception) {
            return reply(HttpReply(400, """{"error":"bad request"}"""))
        }
        if (method == "OPTIONS") return reply(HttpReply(204, ""))
        val reply = try {
            runBlocking { router.route(method, session.uri, query, body) }
        } catch (e: Throwable) {
            HttpReply(500, """{"error":"internal error"}""")
        }
        return reply(reply)
    }

    /** The raw body, whatever its content type (NanoHTTPD's parseBody would take a form-typed body apart). */
    private fun readBody(session: IHTTPSession): String? {
        if (session.method != Method.POST && session.method != Method.PUT) return null
        val length = session.headers["content-length"]?.toIntOrNull() ?: return null
        if (length < 0 || length > MAX_BODY_BYTES) throw IllegalArgumentException("body too large")
        val bytes = ByteArray(length)
        var read = 0
        while (read < length) {
            val n = session.inputStream.read(bytes, read, length - read)
            if (n < 0) break
            read += n
        }
        return String(bytes, 0, read, Charsets.UTF_8)
    }

    private fun reply(r: HttpReply): Response {
        return newFixedLengthResponse(HttpStatus(r.status), r.contentType, r.body).apply {
            // Stremio web clients need CORS; the token in the path is the access control.
            addHeader("Access-Control-Allow-Origin", "*")
            addHeader("Access-Control-Allow-Headers", "*")
            addHeader("Cache-Control", "no-store")
        }
    }

    /** NanoHTTPD's own enum lacks 502, so statuses are carried as plain codes. */
    private class HttpStatus(private val code: Int) : Response.IStatus {
        override fun getRequestStatus() = code
        override fun getDescription() = "$code ${REASONS[code] ?: "Status"}"
    }

    companion object {
        private val REASONS = mapOf(
            200 to "OK", 204 to "No Content", 400 to "Bad Request", 404 to "Not Found",
            405 to "Method Not Allowed", 500 to "Internal Server Error", 502 to "Bad Gateway",
        )
        const val LOOPBACK = "127.0.0.1"
        private const val MAX_BODY_BYTES = 1024 * 1024
    }
}
