package app.yorin.server.mihon

import app.yorin.extensionhost.ExtensionHost
import app.yorin.extensionhost.OkHttpHostHttp
import app.yorin.server.TestHttp
import app.yorin.server.http.YorinHttpServer
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import fi.iki.elonen.NanoHTTPD
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.nio.file.Files

/**
 * `POST /<token>/mihon/call` reaches the Mihon extension host. The host itself, the example extension included, is
 * tested in extension-host; here a local example repository is read through the server.
 */
class MihonCallTest {
    private val token = "m".repeat(43)
    private val mapper = jacksonObjectMapper()
    private lateinit var repo: NanoHTTPD
    private lateinit var server: YorinHttpServer

    private val base get() = "http://127.0.0.1:${server.listeningPort}/$token"

    @Before
    fun start() {
        val root = Files.createTempDirectory("repo").toFile()
        root.resolve("index.min.json").writeText(
            """[{"name": "Tachiyomi: Example", "pkg": "org.example.ext", "apk": "example.apk", "lang": "en", "code": 1,
               "version": "1.4.1", "nsfw": 0, "sources": [{"id": 123, "lang": "en", "name": "Example", "baseUrl": "https://example.org"}]}]""",
        )
        root.resolve("repo.json").writeText(
            """{"meta": {"name": "Example Repository", "website": "https://example.org", "signingKeyFingerprint": "00ff"}}""",
        )
        repo = TestHttp.staticServer(root).also { it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }
        val host = ExtensionHost(Files.createTempDirectory("mihon").toFile(), OkHttpHostHttp())
        server = YorinHttpServer(
            host = "127.0.0.1", port = 0, token = token,
            info = { mapOf("name" to "test") }, router = null, suwayomi = { null }, mihon = host,
            json = { mapper.writeValueAsString(it) },
        ).also { it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }
    }

    @After
    fun stop() {
        server.stop()
        repo.stop()
    }

    @Test
    fun `calls reach the host`() {
        val url = "http://127.0.0.1:${repo.listeningPort}/index.min.json"
        val r = TestHttp.post("$base/mihon/call", """{"method": "repo", "args": {"url": "$url"}}""")
        assertEquals(200, r.statusCode())
        val result = mapper.readTree(r.body())["result"]
        assertEquals("Example Repository", result["store"]["name"].asText())
        assertEquals("http://127.0.0.1:${repo.listeningPort}/apk/example.apk", result["extensions"][0]["apkUrl"].asText())
        assertEquals("123", result["extensions"][0]["sources"][0]["id"].asText())

        val sources = TestHttp.post("$base/mihon/call", """{"method": "sources"}""")
        assertEquals("""{"result":[]}""", sources.body())

        val unknown = mapper.readTree(TestHttp.post("$base/mihon/call", """{"method": "nothing", "args": {}}""").body())
        assertEquals("unknownMethod", unknown["error"]["code"].asText())
    }

    @Test
    fun `bad requests`() {
        assertEquals(400, TestHttp.post("$base/mihon/call", "not json").statusCode())
        assertEquals(400, TestHttp.post("$base/mihon/call", """{"args": {}}""").statusCode())
        assertEquals(400, TestHttp.post("$base/mihon/call", """{"method": "sources", "args": []}""").statusCode())
        assertEquals(405, TestHttp.get("$base/mihon/call").statusCode())
        assertEquals(404, TestHttp.post("http://127.0.0.1:${server.listeningPort}/${"x".repeat(43)}/mihon/call", """{"method": "sources"}""").statusCode())
    }
}
