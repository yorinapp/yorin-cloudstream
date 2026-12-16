package app.yorin.server.http

import app.yorin.server.TestHttp
import fi.iki.elonen.NanoHTTPD
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.net.http.WebSocketHandshakeException
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CompletionException
import java.util.concurrent.CompletionStage
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * WebSocket pass-through at `/<token>/suwayomi/` against a fake upstream speaking the WebSocket protocol by hand
 * (graphql-transport-ws style messages), with java.net.http's WebSocket client on the other side.
 */
class WebSocketProxyTest {
    private val token = "t".repeat(43)
    private lateinit var upstream: FakeWebSocketServer
    private lateinit var server: YorinHttpServer
    @Volatile private var running = true

    @Before
    fun start() {
        upstream = FakeWebSocketServer()
        server = YorinHttpServer(
            host = "127.0.0.1", port = 0, token = token,
            info = { emptyMap() }, router = null,
            suwayomi = { if (running) URI("http://127.0.0.1:${upstream.port}") else null },
            json = { it.toString() },
        // A short read timeout, so the idle test below crosses it several times.
        ).also { it.start(300, false) }
    }

    @After
    fun stop() {
        server.stop()
        upstream.close()
    }

    private val wsBase get() = "ws://127.0.0.1:${server.listeningPort}/$token/suwayomi"

    private class Collector : WebSocket.Listener {
        val messages = LinkedBlockingQueue<String>()
        val closed = CountDownLatch(1)
        private val partial = StringBuilder()

        override fun onText(ws: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
            partial.append(data)
            if (last) { messages.add(partial.toString()); partial.setLength(0) }
            ws.request(1)
            return null
        }

        override fun onClose(ws: WebSocket, statusCode: Int, reason: String): CompletionStage<*>? {
            closed.countDown()
            return null
        }

        fun next(): String = messages.poll(5, TimeUnit.SECONDS) ?: throw AssertionError("no message")
    }

    private fun connect(path: String, listener: WebSocket.Listener): WebSocket =
        HttpClient.newHttpClient().newWebSocketBuilder()
            .subprotocols("graphql-transport-ws")
            .buildAsync(URI("$wsBase$path"), listener)
            .get(5, TimeUnit.SECONDS)

    private fun handshakeStatus(url: String): Int = try {
        HttpClient.newHttpClient().newWebSocketBuilder().buildAsync(URI(url), object : WebSocket.Listener {}).join()
        fail("expected the handshake to fail")
        0
    } catch (e: CompletionException) {
        (e.cause as? WebSocketHandshakeException)?.response?.statusCode() ?: throw e
    }

    @Test
    fun subscriptionMessagesFlowBothWays() {
        val c = Collector()
        val ws = connect("/api/graphql?x=a%20b", c)
        assertEquals("graphql-transport-ws", ws.subprotocol)
        val seen = upstream.handshakes.poll(5, TimeUnit.SECONDS)!!
        assertEquals("GET /api/graphql?x=a%20b HTTP/1.1", seen["request"])
        assertEquals("127.0.0.1:${upstream.port}", seen["host"])
        assertEquals("graphql-transport-ws", seen["sec-websocket-protocol"])

        ws.sendText("""{"type":"connection_init"}""", true).get(5, TimeUnit.SECONDS)
        assertEquals("""{"type":"connection_ack"}""", c.next())

        // Idle for longer than the server's read timeout: the relay must survive it.
        Thread.sleep(1_000)
        ws.sendText("""{"id":"1","type":"subscribe","payload":{"query":"subscription { x }"}}""", true).get(5, TimeUnit.SECONDS)
        assertEquals("""{"id":"1","type":"next","payload":{"data":{"x":1}}}""", c.next())

        // A message much larger than the relay's buffer, and one the upstream sends unprompted.
        ws.sendText("big", true).get(5, TimeUnit.SECONDS)
        assertEquals("x".repeat(100_000), c.next())
        assertEquals("""{"id":"1","type":"complete"}""", c.next())

        ws.sendClose(WebSocket.NORMAL_CLOSURE, "bye").get(5, TimeUnit.SECONDS)
        assertTrue(c.closed.await(5, TimeUnit.SECONDS))
        assertTrue(upstream.closes.await(5, TimeUnit.SECONDS))
    }

    @Test
    fun theUpstreamClosingEndsTheClientSide() {
        val c = Collector()
        val ws = connect("/api/graphql", c)
        ws.sendText("close-me", true).get(5, TimeUnit.SECONDS)
        assertTrue(c.closed.await(5, TimeUnit.SECONDS))
    }

    @Test
    fun refusedUpgradeKeepsTheUpstreamStatus() {
        assertEquals(404, handshakeStatus("$wsBase/not-a-socket"))
    }

    @Test
    fun wrongTokenAndStoppedUpstream() {
        assertEquals(404, handshakeStatus("ws://127.0.0.1:${server.listeningPort}/${"x".repeat(43)}/suwayomi/api/graphql"))
        assertTrue(upstream.handshakes.isEmpty())
        running = false
        assertEquals(503, handshakeStatus("$wsBase/api/graphql"))
    }

    @Test
    fun plainHttpStillWorksNextToWebSockets() {
        // The fake upstream answers plain requests with 404; what matters is that they still go through.
        assertEquals(404, TestHttp.get("http://127.0.0.1:${server.listeningPort}/$token/suwayomi/api/graphql").statusCode())
    }

    /**
     * A WebSocket server written against RFC 6455 directly: `/api/graphql` upgrades and answers graphql-transport-ws
     * style messages; anything else is a 404.
     */
    class FakeWebSocketServer : AutoCloseable {
        private val socket = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        val port: Int get() = socket.localPort
        val handshakes = LinkedBlockingQueue<Map<String, String>>()
        val closes = CountDownLatch(1)

        init {
            Thread({
                while (!socket.isClosed) {
                    val s = try { socket.accept() } catch (_: IOException) { break }
                    Thread({ s.use { serve(it) } }, "fake-ws").apply { isDaemon = true; start() }
                }
            }, "fake-ws-accept").apply { isDaemon = true; start() }
        }

        override fun close() = socket.close()

        private fun serve(s: Socket) {
            val input = DataInputStream(s.getInputStream().buffered())
            val out = s.getOutputStream()
            val lines = ArrayList<String>()
            while (true) {
                val line = readLine(input) ?: return
                if (line.isEmpty()) break
                lines += line
            }
            val headers = lines.drop(1).associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim() }
            val path = lines[0].split(' ')[1]
            if (!path.startsWith("/api/graphql") || headers["upgrade"]?.lowercase() != "websocket") {
                out.write("HTTP/1.1 404 Not Found\r\nContent-Type: text/plain\r\nContent-Length: 4\r\nConnection: close\r\n\r\nnope".toByteArray())
                out.flush()
                return
            }
            handshakes.add(headers + ("request" to lines[0]))
            val accept = Base64.getEncoder().encodeToString(
                MessageDigest.getInstance("SHA-1").digest((headers["sec-websocket-key"] + GUID).toByteArray()),
            )
            val protocol = headers["sec-websocket-protocol"]?.split(',')?.first()?.trim()
            out.write(
                ("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                    "Sec-WebSocket-Accept: $accept\r\n" + (protocol?.let { "Sec-WebSocket-Protocol: $it\r\n" } ?: "") + "\r\n").toByteArray(),
            )
            out.flush()
            while (true) {
                val (opcode, payload) = readFrame(input) ?: return
                when (opcode) {
                    0x8 -> { writeFrame(out, 0x8, payload); closes.countDown(); return }
                    0x9 -> writeFrame(out, 0xA, payload)
                    0x1 -> when (val text = String(payload, Charsets.UTF_8)) {
                        """{"type":"connection_init"}""" -> writeText(out, """{"type":"connection_ack"}""")
                        "big" -> { writeText(out, "x".repeat(100_000)); writeText(out, """{"id":"1","type":"complete"}""") }
                        "close-me" -> { writeFrame(out, 0x8, byteArrayOf(0x03, 0xE8.toByte())); return }
                        else -> if (text.contains("\"subscribe\"")) writeText(out, """{"id":"1","type":"next","payload":{"data":{"x":1}}}""")
                    }
                }
            }
        }

        private fun readLine(input: DataInputStream): String? {
            val b = ByteArrayOutputStream()
            while (true) {
                val c = input.read()
                if (c < 0) return null
                if (c == '\n'.code) return b.toString(Charsets.ISO_8859_1).trimEnd('\r')
                b.write(c)
            }
        }

        /** One frame from the client (always masked); fragments aren't needed for these messages. */
        private fun readFrame(input: DataInputStream): Pair<Int, ByteArray>? {
            val b0 = input.read().takeIf { it >= 0 } ?: return null
            val b1 = input.readUnsignedByte()
            var length = (b1 and 0x7F).toLong()
            if (length == 126L) length = input.readUnsignedShort().toLong()
            else if (length == 127L) length = input.readLong()
            val mask = ByteArray(4).also { input.readFully(it) }
            val payload = ByteArray(length.toInt()).also { input.readFully(it) }
            for (i in payload.indices) payload[i] = (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
            return (b0 and 0x0F) to payload
        }

        private fun writeText(out: OutputStream, text: String) = writeFrame(out, 0x1, text.toByteArray())

        private fun writeFrame(out: OutputStream, opcode: Int, payload: ByteArray) {
            out.write(0x80 or opcode)
            when {
                payload.size < 126 -> out.write(payload.size)
                payload.size < 65536 -> { out.write(126); out.write(payload.size shr 8); out.write(payload.size and 0xFF) }
                else -> { out.write(127); for (shift in 56 downTo 0 step 8) out.write(((payload.size.toLong() shr shift) and 0xFF).toInt()) }
            }
            out.write(payload)
            out.flush()
        }

        companion object {
            private const val GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        }
    }
}
