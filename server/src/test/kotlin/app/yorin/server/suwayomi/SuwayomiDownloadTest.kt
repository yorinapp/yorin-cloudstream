package app.yorin.server.suwayomi

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

/**
 * The real download path ([SuwayomiEngine.httpDownload] through [SuwayomiEngine.ensureJar]) against a local fake
 * release server: redirects are followed (GitHub answers with one), the SHA-256 is checked, and nothing but a
 * verified jar is ever left in the folder.
 */
class SuwayomiDownloadTest {
    private val payload = ByteArray(200_000) { (it * 31 % 251).toByte() }
    private val payloadHash = SuwayomiEngine.sha256(payload.inputStream())
    private lateinit var server: ServerSocket
    private lateinit var dir: File
    private val requests = AtomicInteger()

    @Before
    fun start() {
        dir = Files.createTempDirectory("suwayomi-download").toFile()
        server = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        Thread({
            while (!server.isClosed) {
                val s = try { server.accept() } catch (_: IOException) { break }
                Thread({ s.use { handle(it) } }, "fake-release").apply { isDaemon = true; start() }
            }
        }, "fake-release-accept").apply { isDaemon = true; start() }
    }

    @After
    fun stop() {
        server.close()
        dir.deleteRecursively()
    }

    private val base get() = "http://127.0.0.1:${server.localPort}"

    private fun handle(s: Socket) {
        val input = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
        val path = input.readLine()?.split(' ')?.getOrNull(1) ?: return
        while (input.readLine()?.isNotEmpty() == true) Unit
        requests.incrementAndGet()
        val out = s.getOutputStream()
        fun head(status: String, vararg headers: String) =
            out.write(("HTTP/1.1 $status\r\n" + headers.joinToString("") { "$it\r\n" } + "Connection: close\r\n\r\n").toByteArray())
        when (path) {
            "/releases/download/v0/Suwayomi-Server-v0.jar" -> head("302 Found", "Location: $base/objects/jar", "Content-Length: 0")
            "/objects/jar" -> { head("200 OK", "Content-Type: application/java-archive", "Content-Length: ${payload.size}"); out.write(payload) }
            "/tampered/Suwayomi-Server-v0.jar" -> {
                val bad = payload.copyOf().also { it[1000] = (it[1000] + 1).toByte() }
                head("200 OK", "Content-Length: ${bad.size}"); out.write(bad)
            }
            "/cut/Suwayomi-Server-v0.jar" -> {
                // Promises the whole jar, sends a fifth of it and hangs up.
                head("200 OK", "Content-Length: ${payload.size}"); out.write(payload, 0, payload.size / 5)
            }
            else -> head("404 Not Found", "Content-Length: 0")
        }
        out.flush()
    }

    private fun engine(path: String) =
        SuwayomiEngine(dir, SuwayomiRelease("v0", "$base$path", payloadHash, payload.size.toLong()))

    private fun assertFails(engine: SuwayomiEngine, messagePart: String) {
        try {
            engine.ensureJar()
            fail("expected the download to fail")
        } catch (e: IOException) {
            assertTrue(e.message, e.message!!.contains(messagePart, ignoreCase = true))
        }
        assertEquals("nothing may be left behind", emptyList<String>(), dir.list()!!.toList())
    }

    @Test
    fun downloadsFollowsTheRedirectAndVerifies() {
        val jar = engine("/releases/download/v0/Suwayomi-Server-v0.jar").ensureJar()
        assertEquals(File(dir, "Suwayomi-Server-v0.jar"), jar)
        assertTrue(payload.contentEquals(jar.readBytes()))
        assertEquals(listOf("Suwayomi-Server-v0.jar"), dir.list()!!.toList())
        assertEquals(2, requests.get())
        // A second start uses the verified jar without asking the server again.
        engine("/releases/download/v0/Suwayomi-Server-v0.jar").ensureJar()
        assertEquals(2, requests.get())
    }

    @Test
    fun aWrongHashIsRejectedAndDeleted() {
        assertFails(engine("/tampered/Suwayomi-Server-v0.jar"), "checksum")
    }

    @Test
    fun aCutDownloadLeavesNoPartialFile() {
        try {
            engine("/cut/Suwayomi-Server-v0.jar").ensureJar()
            fail("expected the download to fail")
        } catch (_: IOException) {
            // The connection's end before Content-Length, or the checksum: either way it fails.
        }
        assertEquals(emptyList<String>(), dir.list()!!.toList())
    }

    @Test
    fun aMissingReleaseIsAnHttpError() {
        assertFails(engine("/nothing/Suwayomi-Server-v0.jar"), "HTTP 404")
    }

    @Test
    fun startReportsTheChecksumFailure() {
        val engine = engine("/tampered/Suwayomi-Server-v0.jar")
        engine.start()
        assertEquals(SuwayomiEngine.Status.FAILED, engine.status)
        assertTrue(engine.error!!, engine.error!!.contains("checksum"))
        assertEquals(null, engine.upstream())
        assertEquals(emptyList<String>(), dir.list()!!.toList())
    }
}
