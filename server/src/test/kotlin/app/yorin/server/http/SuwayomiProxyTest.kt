package app.yorin.server.http

import app.yorin.server.TestHttp
import fi.iki.elonen.NanoHTTPD
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse

/** The `/<token>/suwayomi/` proxy against a fake upstream that records what it got. */
class SuwayomiProxyTest {
    private val token = "t".repeat(43)
    private lateinit var upstream: NanoHTTPD
    private lateinit var server: YorinHttpServer
    @Volatile private var running = true
    private val seen = ArrayList<Map<String, String?>>()

    @Before
    fun start() {
        upstream = object : NanoHTTPD("127.0.0.1", 0) {
            override fun serve(session: IHTTPSession): Response {
                val length = session.headers["content-length"]?.toInt() ?: 0
                val body = ByteArray(length).also { var r = 0; while (r < length) { val n = session.inputStream.read(it, r, length - r); if (n < 0) break; r += n } }
                synchronized(seen) {
                    seen += mapOf(
                        "method" to session.method.name, "uri" to session.uri, "query" to session.queryParameterString,
                        "body" to String(body), "auth" to session.headers["authorization"], "host" to session.headers["host"],
                        "ct" to session.headers["content-type"],
                    )
                }
                return when (session.uri) {
                    "/api/graphql" -> newFixedLengthResponse(Response.Status.OK, "application/json", """{"data":{"echo":${String(body)}}}""")
                        .apply { addHeader("X-Upstream", "suwayomi") }
                    "/api/v1/manga/1/thumbnail" -> {
                        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0, 1, 2, 3, 0xFF.toByte())
                        newFixedLengthResponse(Response.Status.OK, "image/png", png.inputStream(), png.size.toLong())
                    }
                    "/stream" -> newChunkedResponse(Response.Status.OK, "text/plain", "chunked body".byteInputStream())
                    else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "nope")
                }
            }
        }.also { it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }
        server = YorinHttpServer(
            host = "127.0.0.1", port = 0, token = token,
            info = { mapOf("name" to "test") }, router = null,
            suwayomi = { if (running) URI("http://127.0.0.1:${upstream.listeningPort}") else null },
            json = { it.toString() },
        ).also { it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }
    }

    @After
    fun stop() {
        server.stop()
        upstream.stop()
    }

    private val base get() = "http://127.0.0.1:${server.listeningPort}/$token/suwayomi"

    @Test
    fun graphqlPostIsPassedThrough() {
        val query = """{"query":"{ sources { nodes { id } } }"}"""
        val r = TestHttp.post("$base/api/graphql", query, mapOf("Content-Type" to "application/json", "Authorization" to "Basic abc"))
        assertEquals(200, r.statusCode())
        assertEquals("""{"data":{"echo":$query}}""", r.body())
        assertEquals("suwayomi", r.headers().firstValue("X-Upstream").orElse(null))
        assertTrue(r.headers().firstValue("Content-Type").get().startsWith("application/json"))
        val got = seen.single()
        assertEquals("POST", got["method"])
        assertEquals("/api/graphql", got["uri"])
        assertEquals(query, got["body"])
        assertEquals("Basic abc", got["auth"])
        assertEquals("application/json", got["ct"])
        assertEquals("127.0.0.1:${upstream.listeningPort}", got["host"])
    }

    @Test
    fun binaryBodiesAndQueriesSurvive() {
        val client = HttpClient.newHttpClient()
        val r = client.send(HttpRequest.newBuilder(URI("$base/api/v1/manga/1/thumbnail?useCache=true&x=a%20b")).build(), HttpResponse.BodyHandlers.ofByteArray())
        assertEquals(200, r.statusCode())
        assertEquals(listOf(0x89, 0x50, 0x4E, 0x47, 0, 1, 2, 3, 0xFF), r.body().map { it.toInt() and 0xff })
        assertEquals("image/png", r.headers().firstValue("Content-Type").get())
        assertEquals("useCache=true&x=a%20b", seen.single()["query"])
    }

    @Test
    fun chunkedUpstreamAndStatuses() {
        assertEquals("chunked body", TestHttp.get("$base/stream").body())
        assertEquals(404, TestHttp.get("$base/missing").statusCode())
    }

    @Test
    fun wrongTokenNeverReachesUpstream() {
        val r = TestHttp.post("http://127.0.0.1:${server.listeningPort}/${"x".repeat(43)}/suwayomi/api/graphql", "{}")
        assertEquals(404, r.statusCode())
        assertTrue(seen.isEmpty())
    }

    @Test
    fun notRunningIs503() {
        running = false
        assertEquals(503, TestHttp.post("$base/api/graphql", "{}").statusCode())
        assertTrue(seen.isEmpty())
    }

    @Test
    fun upstreamDownIs502() {
        upstream.stop()
        assertEquals(502, TestHttp.post("$base/api/graphql", "{}").statusCode())
    }

    @Test
    fun yorinJsonNeedsNoToken() {
        val r = TestHttp.get("http://127.0.0.1:${server.listeningPort}/yorin.json")
        assertEquals(200, r.statusCode())
        assertNull(seen.firstOrNull())
    }
}
