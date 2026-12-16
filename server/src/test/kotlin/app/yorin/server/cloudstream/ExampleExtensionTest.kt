package app.yorin.server.cloudstream

import app.yorin.server.ServerConfig
import app.yorin.server.TestHttp
import app.yorin.server.YorinServer
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import com.lagradost.cloudstream3.APIHolder
import fi.iki.elonen.NanoHTTPD
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.net.URLEncoder
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Base64

/**
 * End to end on the JVM: the example extension's `.cs3` (built by yorin-cloudstream's `:example-extension:buildCs3`,
 * dex code) is installed from a local example repository through the Bridge v1 API, converted with dex2jar, loaded
 * against the Android stand-ins, and served as a Stremio add-on against the local example site.
 */
class ExampleExtensionTest {
    companion object {
        private val mapper = jacksonObjectMapper()
        private lateinit var site: NanoHTTPD
        private lateinit var server: YorinServer
        private lateinit var siteUrl: String
        private lateinit var base: String
        private lateinit var dataDir: File

        @BeforeClass
        @JvmStatic
        fun start() {
            val cs3 = TestHttp.resource("/example/ExampleProvider.cs3")
            val hash = MessageDigest.getInstance("SHA-256").digest(cs3.readBytes()).joinToString("") { "%02x".format(it) }
            lateinit var url: String
            site = TestHttp.staticServer(TestHttp.resource("/example/site")) { path ->
                when (path) {
                    "/repo.json" -> "application/json" to
                        """{"name":"Example repository","manifestVersion":1,"pluginLists":["$url/plugins.json"]}""".toByteArray()
                    "/plugins.json" -> "application/json" to
                        """[{"name":"Example Site","internalName":"ExampleProvider","url":"$url/ExampleProvider.cs3","version":1,"apiVersion":1,"status":1,"authors":["example"],"description":"A fictional site for tests","tvTypes":["Movie","TvSeries"],"language":"en","fileSize":${cs3.length()},"fileHash":"sha256-$hash"}]""".toByteArray()
                    "/ExampleProvider.cs3" -> "application/octet-stream" to cs3.readBytes()
                    else -> null
                }
            }
            url = "http://127.0.0.1:${site.listeningPort}"
            siteUrl = url
            dataDir = Files.createTempDirectory("yorin-server-test").toFile()
            server = YorinServer(ServerConfig(port = 0, dataDir = dataDir)).start()
            base = server.baseUrl

            val repo = TestHttp.post("$base/repos", """{"url":"$siteUrl/repo.json"}""")
            assertEquals(repo.body(), 200, repo.statusCode())
            val install = TestHttp.post("$base/extensions/install", """{"repoUrl":"$siteUrl/repo.json","internalName":"ExampleProvider"}""")
            assertEquals(install.body(), 200, install.statusCode())
            assertTrue(install.body(), mapper.readTree(install.body()).get("error").isNull)
            // The example provider's mainUrl is fixed; point it at this test's site, as CloudStream's override does.
            APIHolder.allProviders.first { it.name == "Example Site" }.mainUrl = siteUrl
        }

        @AfterClass
        @JvmStatic
        fun stop() {
            server.stop()
            site.stop()
            dataDir.deleteRecursively()
        }
    }

    private fun getJson(path: String): JsonNode {
        val r = TestHttp.get("$base/$path")
        assertEquals(r.body(), 200, r.statusCode())
        return mapper.readTree(r.body())
    }

    private fun id(url: String) = "cs3:ExampleProvider:" + Base64.getUrlEncoder().withoutPadding().encodeToString(url.toByteArray())

    @Test
    fun addonIsListedWithItsManifestUrl() {
        val addons = getJson("addons")
        assertEquals(1, addons.size())
        assertEquals("ExampleProvider", addons[0]["internalName"].asText())
        assertEquals("$base/x/ExampleProvider/manifest.json", addons[0]["manifestUrl"].asText())
    }

    @Test
    fun manifestUrlUsesTheHostTheClientCameIn() {
        val (status, body) = TestHttp.rawGet(server.port, "/${server.identity.token}/addons", "192.168.1.20:4610")
        assertEquals(body, 200, status)
        assertEquals(
            "http://192.168.1.20:4610/${server.identity.token}/x/ExampleProvider/manifest.json",
            mapper.readTree(body)[0]["manifestUrl"].asText(),
        )
    }

    @Test
    fun manifestHasRowsAndSearchPerType() {
        val m = getJson("x/ExampleProvider/manifest.json")
        assertEquals("app.yorin.cloudstream.ExampleProvider", m["id"].asText())
        assertEquals(listOf("cs3:ExampleProvider:"), m["idPrefixes"].map { it.asText() })
        val catalogs = m["catalogs"].map { it["type"].asText() + "/" + it["id"].asText() }
        assertEquals(listOf("movie/a0r0", "series/a0r0", "movie/a0r1", "series/a0r1", "movie/a0s", "series/a0s"), catalogs)
    }

    @Test
    fun catalogPagesAndSearch() {
        val first = getJson("x/ExampleProvider/catalog/movie/a0r0.json")["metas"]
        assertEquals(listOf("Sample Movie One", "Sample Movie Two"), first.map { it["name"].asText() })
        assertEquals(id("$siteUrl/title/movie-1.html"), first[0]["id"].asText())
        val second = getJson("x/ExampleProvider/catalog/movie/a0r0/skip=2.json")["metas"]
        assertEquals(listOf("Sample Movie Three", "Sample Movie Four"), second.map { it["name"].asText() })
        val search = getJson("x/ExampleProvider/catalog/series/a0s/search=${URLEncoder.encode("series", "UTF-8")}.json")["metas"]
        assertEquals(listOf("Sample Series One"), search.map { it["name"].asText() })
    }

    @Test
    fun seriesMetaHasEpisodes() {
        val meta = getJson("x/ExampleProvider/meta/series/${id("$siteUrl/title/series-1.html")}.json")["meta"]
        assertEquals("Sample Series One", meta["name"].asText())
        assertEquals(listOf("Arrival", "Low tide", "Return"), meta["videos"].map { it["title"].asText() })
    }

    @Test
    fun movieStreamsAndSubtitles() {
        val streams = getJson("x/ExampleProvider/stream/movie/${id("$siteUrl/title/movie-1.html")}.json")["streams"]
        assertEquals(2, streams.size())
        assertEquals("$siteUrl/", streams[0]["behaviorHints"]["proxyHeaders"]["request"]["Referer"].asText())
        val subs = getJson("x/ExampleProvider/subtitles/movie/${id("$siteUrl/title/movie-1.html")}.json")["subtitles"]
        assertEquals(listOf("eng", "jpn"), subs.map { it["lang"].asText() })
    }

    @Test
    fun catalogLatency() {
        // Warm once, then time a handful of catalog calls (each one fetches the page from the local site).
        getJson("x/ExampleProvider/catalog/series/a0r1.json")
        val times = (1..10).map {
            val t = System.nanoTime()
            getJson("x/ExampleProvider/catalog/series/a0r1.json")
            (System.nanoTime() - t) / 1_000_000.0
        }.sorted()
        println("MEASURE catalog latency ms: median=${times[times.size / 2]} min=${times.first()} max=${times.last()}")
    }

    @Test
    fun yorinJsonListsTheEngine() {
        val r = TestHttp.get("http://127.0.0.1:${server.port}/yorin.json")
        assertEquals(200, r.statusCode())
        val info = mapper.readTree(r.body())
        assertEquals(server.identity.serverId, info["serverId"].asText())
        assertEquals(1, info["apiVersion"].asInt())
        val cs = info["engines"].single { it["id"].asText() == "cloudstream" }
        assertEquals("running", cs["status"].asText())
        assertEquals(1, cs["extensions"].asInt())
        assertTrue("the token must not leak", !r.body().contains(server.identity.token))
    }

    @Test
    fun wrongTokenIsNotFound() {
        val r = TestHttp.get("http://127.0.0.1:${server.port}/${"x".repeat(43)}/addons")
        assertEquals(404, r.statusCode())
        assertEquals(404, TestHttp.get("http://127.0.0.1:${server.port}/addons").statusCode())
    }
}
