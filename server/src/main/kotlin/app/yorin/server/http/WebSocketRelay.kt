package app.yorin.server.http

import fi.iki.elonen.NanoHTTPD
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.util.Locale

/**
 * WebSocket pass-through for the Suwayomi proxy (its GraphQL subscriptions use graphql-ws over WebSocket).
 *
 * The client's upgrade request is replayed to the loopback upstream on a plain socket, with the upstream's Host. If
 * the upstream switches protocols, its handshake answer goes back to the client byte for byte and from then on the
 * bytes are relayed both ways unchanged, so frames, the subprotocol (`graphql-transport-ws`) and extensions are
 * whatever the two ends agree on. Any other answer is passed back as a plain response.
 */
class WebSocketRelay(
    private val connectTimeoutMs: Int = 5_000,
    private val handshakeTimeoutMs: Int = 30_000,
) {
    /**
     * @param path the upstream path, starting with `/` (percent-decoded, as NanoHTTPD gives it)
     * @param clientIn the client connection's input, positioned after the request head
     */
    fun relay(
        upstream: URI,
        path: String,
        rawQuery: String?,
        headers: Map<String, String>,
        clientIn: InputStream,
    ): NanoHTTPD.Response {
        val socket = Socket()
        try {
            socket.connect(InetSocketAddress(upstream.host, upstream.port), connectTimeoutMs)
            socket.soTimeout = handshakeTimeoutMs
            val out = socket.getOutputStream()
            out.write(requestHead(upstream, path, rawQuery, headers))
            out.flush()
            val upstreamIn = socket.getInputStream().buffered()
            val head = readHead(upstreamIn) ?: throw IOException("no handshake answer")
            val status = statusOf(head)
            if (status != 101) return refused(status, head, upstreamIn).also { socket.close() }
            socket.soTimeout = 0
            return Upgraded(head, socket, upstreamIn, clientIn)
        } catch (e: IOException) {
            socket.close()
            val body = """{"error":"Suwayomi is not reachable: ${e.message?.replace("\"", "'") ?: "connection failed"}"}"""
            return NanoHTTPD.newFixedLengthResponse(Status(502, "Bad Gateway"), "application/json", body)
        }
    }

    private fun requestHead(upstream: URI, path: String, rawQuery: String?, headers: Map<String, String>): ByteArray {
        val target = URI(null, null, path, null).rawPath + (rawQuery?.takeIf { it.isNotEmpty() }?.let { "?$it" } ?: "")
        val sb = StringBuilder("GET ").append(target).append(" HTTP/1.1\r\n")
        sb.append("Host: ").append(upstream.host).append(':').append(upstream.port).append("\r\n")
        for ((name, value) in headers) {
            if (name.lowercase(Locale.ROOT) in DROPPED) continue
            if (name.any { it == '\r' || it == '\n' } || value.any { it == '\r' || it == '\n' }) continue
            sb.append(name).append(": ").append(value).append("\r\n")
        }
        sb.append("\r\n")
        return sb.toString().toByteArray(Charsets.ISO_8859_1)
    }

    /** The response head up to and including the blank line, or null when the upstream closed first. */
    private fun readHead(input: InputStream): ByteArray? {
        val buffer = ByteArrayOutputStream()
        var matched = 0
        while (true) {
            val b = input.read()
            if (b < 0) return null
            buffer.write(b)
            if (buffer.size() > MAX_HEAD) throw IOException("handshake answer too large")
            matched = when {
                b == '\r'.code && (matched == 0 || matched == 2) -> matched + 1
                b == '\n'.code && (matched == 1 || matched == 3) -> matched + 1
                b == '\r'.code -> 1
                else -> 0
            }
            if (matched == 4) return buffer.toByteArray()
        }
    }

    private fun statusOf(head: ByteArray): Int =
        String(head, Charsets.ISO_8859_1).substringBefore("\r\n").split(' ').getOrNull(1)?.toIntOrNull()
            ?: throw IOException("bad handshake answer")

    /** A non-101 answer (e.g. 404, 400) as a plain response with its body, when it has a Content-Length. */
    private fun refused(status: Int, head: ByteArray, input: InputStream): NanoHTTPD.Response {
        val lines = String(head, Charsets.ISO_8859_1).split("\r\n").drop(1).filter { it.isNotEmpty() }
        val headers = lines.map { it.substringBefore(':').trim() to it.substringAfter(':', "").trim() }
        val length = headers.firstOrNull { it.first.equals("content-length", true) }?.second?.toLongOrNull() ?: 0
        val body = if (length in 1..MAX_REFUSED_BODY) input.readNBytes(length.toInt()) else ByteArray(0)
        val type = headers.firstOrNull { it.first.equals("content-type", true) }?.second
        val response = NanoHTTPD.newFixedLengthResponse(Status(status, "Status"), type, ByteArrayInputStream(body), body.size.toLong())
        for ((name, value) in headers) {
            if (name.lowercase(Locale.ROOT) in DROPPED_RESPONSE) continue
            response.addHeader(name, value)
        }
        return response
    }

    /** Sends the upstream's 101 answer, then relays bytes both ways until either side closes. */
    private class Upgraded(
        private val head: ByteArray,
        private val upstream: Socket,
        private val upstreamIn: InputStream,
        private val clientIn: InputStream,
    ) : NanoHTTPD.Response(Status(101, "Switching Protocols"), null, null, 0) {
        @Volatile private var done = false

        init {
            // NanoHTTPD closes the client connection once send() returns.
            closeConnection(true)
        }

        override fun send(clientOut: OutputStream) {
            try {
                clientOut.write(head)
                clientOut.flush()
            } catch (_: IOException) {
                upstream.close()
                return
            }
            val down = Thread({
                pump(upstreamIn, clientOut)
                done = true
                // Closing the client's stream closes its socket, which ends the read below.
                closeQuietly(clientOut)
            }, "suwayomi-ws-down").apply { isDaemon = true; start() }

            val upstreamOut = upstream.getOutputStream()
            val buffer = ByteArray(BUFFER)
            while (!done) {
                val n = try {
                    clientIn.read(buffer)
                } catch (_: SocketTimeoutException) {
                    // NanoHTTPD's read timeout; an idle subscription is fine.
                    continue
                } catch (_: IOException) {
                    break
                }
                if (n < 0) break
                try {
                    upstreamOut.write(buffer, 0, n)
                    upstreamOut.flush()
                } catch (_: IOException) {
                    break
                }
            }
            done = true
            closeQuietly(upstream)
            down.join(1_000)
        }

        private fun pump(from: InputStream, to: OutputStream) {
            val buffer = ByteArray(BUFFER)
            try {
                while (true) {
                    val n = from.read(buffer)
                    if (n < 0) break
                    to.write(buffer, 0, n)
                    to.flush()
                }
            } catch (_: IOException) {
                // Either side went away.
            }
        }

        private fun closeQuietly(c: AutoCloseable) {
            try {
                c.close()
            } catch (_: Exception) {
            }
        }
    }

    private class Status(private val code: Int, private val reason: String) : NanoHTTPD.Response.IStatus {
        override fun getRequestStatus() = code
        override fun getDescription() = "$code $reason"
    }

    companion object {
        private const val BUFFER = 16 * 1024
        private const val MAX_HEAD = 64 * 1024
        private const val MAX_REFUSED_BODY = 1024 * 1024L
        /** NanoHTTPD's pseudo-headers and the client's Host; the upgrade headers themselves pass. */
        private val DROPPED = setOf("host", "remote-addr", "http-client-ip", "content-length")
        private val DROPPED_RESPONSE = setOf("content-length", "content-type", "connection", "transfer-encoding", "keep-alive", "upgrade")
    }
}
