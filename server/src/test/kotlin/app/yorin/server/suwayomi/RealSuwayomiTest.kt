package app.yorin.server.suwayomi

import app.yorin.server.TestHttp
import app.yorin.server.http.YorinHttpServer
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import fi.iki.elonen.NanoHTTPD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.util.concurrent.CompletionStage
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * The real first run, by hand only: `YORIN_REAL_SUWAYOMI_DIR=<dir> ./gradlew :server:test --tests '*RealSuwayomiTest'`.
 * Downloads the pinned official Suwayomi-Server into `<dir>` (about 183 MB, kept for later runs), checks its SHA-256,
 * starts it headless, and talks to it through the proxy: GraphQL `aboutServer` over HTTP and a graphql-transport-ws
 * handshake over WebSocket. No extension or repository is involved. Skipped when the variable isn't set.
 */
class RealSuwayomiTest {
    @Test
    fun firstRunThroughTheProxy() {
        val dirName = System.getenv("YORIN_REAL_SUWAYOMI_DIR")
        assumeTrue("set YORIN_REAL_SUWAYOMI_DIR to run", !dirName.isNullOrBlank())
        val dir = File(dirName!!)
        val engine = SuwayomiEngine(dir)
        val began = System.nanoTime()
        engine.start()
        assertEquals(engine.error + "\n" + engine.lastLogLines().joinToString("\n"), SuwayomiEngine.Status.RUNNING, engine.status)
        println("MEASURE suwayomi first run (download if needed + start) ms: ${(System.nanoTime() - began) / 1_000_000}")
        assertEquals(SuwayomiRelease.PINNED.sha256, SuwayomiEngine.sha256(File(dir, SuwayomiRelease.PINNED.fileName)))

        val token = "r".repeat(43)
        val server = YorinHttpServer(
            host = "127.0.0.1", port = 0, token = token, info = { emptyMap() }, router = null,
            suwayomi = { engine.upstream() }, json = { it.toString() },
        ).also { it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }
        try {
            val base = "127.0.0.1:${server.listeningPort}/$token/suwayomi"
            val r = TestHttp.post("http://$base/api/graphql", """{"query":"{ aboutServer { name version buildType } }"}""")
            println("aboutServer: ${r.body()}")
            assertEquals(r.body(), 200, r.statusCode())
            val about = jacksonObjectMapper().readTree(r.body())["data"]["aboutServer"]
            assertEquals(SuwayomiRelease.PINNED.version, about["version"].asText())

            val messages = LinkedBlockingQueue<String>()
            val ws = HttpClient.newHttpClient().newWebSocketBuilder()
                .subprotocols("graphql-transport-ws")
                .buildAsync(URI("ws://$base/api/graphql"), object : WebSocket.Listener {
                    private val partial = StringBuilder()
                    override fun onText(ws: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
                        partial.append(data)
                        if (last) { messages.add(partial.toString()); partial.setLength(0) }
                        ws.request(1)
                        return null
                    }
                })
                .get(10, TimeUnit.SECONDS)
            println("subprotocol: ${ws.subprotocol}")
            ws.sendText("""{"type":"connection_init"}""", true).get(5, TimeUnit.SECONDS)
            val ack = messages.poll(10, TimeUnit.SECONDS)
            println("ws: $ack")
            assertTrue(ack, ack!!.contains("connection_ack"))
            ws.sendText("""{"type":"ping"}""", true).get(5, TimeUnit.SECONDS)
            val pong = messages.poll(10, TimeUnit.SECONDS)
            println("ws: $pong")
            assertTrue(pong, pong!!.contains("pong"))
            ws.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS)
        } finally {
            server.stop()
            engine.stop()
        }
    }
}
