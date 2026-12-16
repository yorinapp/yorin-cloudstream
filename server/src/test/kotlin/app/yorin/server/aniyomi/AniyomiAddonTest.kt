package app.yorin.server.aniyomi

import app.yorin.extensionhost.ExampleApk
import app.yorin.extensionhost.ExtensionFamily
import app.yorin.extensionhost.FakeAnimeSite
import app.yorin.server.ServerConfig
import app.yorin.server.TestHttp
import app.yorin.server.YorinServer
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.net.URLEncoder
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Base64

/**
 * Our example Aniyomi extension (extension-host's src/exampleAnime, built into a signed APK here) installed on a
 * running server through `mihon/call`, then used only through the Stremio routes, as a Yorin app would: `addons`,
 * the manifest, catalogs, the meta with its episodes and the streams with their headers and subtitles, against the
 * made-up anime site and its cdn.
 */
class AniyomiAddonTest {
    companion object {
        private val mapper = jacksonObjectMapper()
        private lateinit var site: FakeAnimeSite
        private lateinit var server: YorinServer
        private lateinit var base: String
        private lateinit var dataDir: File
        private const val PKG = ExampleApk.ANIME_PACKAGE

        private fun idOf(lang: String): String {
            val bytes = MessageDigest.getInstance("MD5").digest("example anime/$lang/1".toByteArray())
            return ((0..7).map { bytes[it].toLong() and 0xff shl 8 * (7 - it) }.reduce(Long::or) and Long.MAX_VALUE).toString()
        }

        private val EN = idOf("en")

        private fun call(method: String, args: String): JsonNode {
            val r = TestHttp.post("$base/mihon/call", """{"method": "$method", "args": $args}""")
            assertEquals(r.body(), 200, r.statusCode())
            val answer = mapper.readTree(r.body())
            assertTrue(r.body(), answer.has("result"))
            return answer["result"]
        }

        @BeforeClass
        @JvmStatic
        fun start() {
            site = FakeAnimeSite()
            val work = Files.createTempDirectory("aniyomi-apk").toFile()
            val apks = ExampleApk(work, jar = File(System.getProperty("yorin.exampleAnime.jar")))
            val signer = apks.signer("example")
            val apk = apks.build(
                "example-anime", signer, versionName = "14.3", extensionLib = null, sourceClass = ".ExampleAnimeFactory",
                family = ExtensionFamily.ANIME, packageName = PKG, label = "Example Anime",
            )
            site.repoFiles["apk/example-anime.apk"] = apk.readBytes()

            dataDir = Files.createTempDirectory("yorin-server-aniyomi").toFile()
            server = YorinServer(ServerConfig(port = 0, dataDir = dataDir, mdns = false)).start()
            base = server.baseUrl
            val ext = call("install", """{"apkUrl": "${site.baseUrl}/repo/apk/example-anime.apk", "signingKeys": ["${signer.fingerprint}"]}""")
            assertEquals("anime", ext["family"].asText())
            for (lang in listOf("en", "ja")) {
                call("preferences", """{"source": "${idOf(lang)}", "set": {"base_url": "${site.baseUrl}"}}""")
            }
        }

        @AfterClass
        @JvmStatic
        fun stop() {
            server.stop()
            site.close()
            dataDir.deleteRecursively()
        }
    }

    private fun getJson(path: String): JsonNode {
        val r = TestHttp.get("$base/$path")
        assertEquals(r.body(), 200, r.statusCode())
        return mapper.readTree(r.body())
    }

    private fun id(url: String) = "aniyomi:$PKG:$EN:" + Base64.getUrlEncoder().withoutPadding().encodeToString(url.toByteArray())

    @Test
    fun `the extension is listed with the CloudStream add-ons`() {
        val addons = getJson("addons")
        assertEquals(1, addons.size())
        assertEquals("aniyomi:$PKG", addons[0]["internalName"].asText())
        assertEquals("Example Anime", addons[0]["name"].asText())
        assertEquals("$base/aniyomi/$PKG/manifest.json", addons[0]["manifestUrl"].asText())
        // The manifest url uses the Host the client came in on.
        val (status, body) = TestHttp.rawGet(server.port, "/${server.identity.token}/addons", "192.168.1.20:4610")
        assertEquals(body, 200, status)
        assertEquals("http://192.168.1.20:4610/${server.identity.token}/aniyomi/$PKG/manifest.json", mapper.readTree(body)[0]["manifestUrl"].asText())
    }

    @Test
    fun `manifest has popular, latest and search per source`() {
        val m = getJson("aniyomi/$PKG/manifest.json")
        assertEquals("app.yorin.aniyomi.$PKG", m["id"].asText())
        assertEquals("14.3.0", m["version"].asText())
        assertEquals(listOf("series"), m["types"].map { it.asText() })
        assertEquals(listOf("aniyomi:$PKG:"), m["idPrefixes"].map { it.asText() })
        val ja = idOf("ja")
        assertEquals(
            listOf("$EN-popular", "$EN-latest", "$EN-search", "$ja-popular", "$ja-latest", "$ja-search"),
            m["catalogs"].map { it["id"].asText() },
        )
        assertEquals("Example Anime (EN): Popular", m["catalogs"][0]["name"].asText())
        assertEquals(listOf("search", "skip"), m["catalogs"][2]["extra"].map { it["name"].asText() })
        assertTrue(m["catalogs"][2]["extra"][0]["isRequired"].asBoolean())
    }

    @Test
    fun `catalogs page and search`() {
        val first = getJson("aniyomi/$PKG/catalog/series/$EN-popular.json")["metas"]
        assertEquals(listOf("Popular Show 1", "Popular Show 2", "Popular Show 3"), first.map { it["name"].asText() })
        assertEquals(id("/anime/1"), first[0]["id"].asText())
        assertEquals("${site.baseUrl}/img/cover-1.jpg", first[0]["poster"].asText())
        val second = getJson("aniyomi/$PKG/catalog/series/$EN-popular/skip=3.json")["metas"]
        assertEquals("Popular Show 4", second[0]["name"].asText())
        assertEquals("Latest Show 1", getJson("aniyomi/$PKG/catalog/series/$EN-latest.json")["metas"][0]["name"].asText())
        val search = getJson("aniyomi/$PKG/catalog/series/$EN-search/search=${URLEncoder.encode("one two", "UTF-8")}.json")["metas"]
        assertEquals("Found asc=false q=one two sort=updated type=any", search.single()["name"].asText())
        assertEquals(0, getJson("aniyomi/$PKG/catalog/series/$EN-search.json")["metas"].size())
    }

    @Test
    fun `meta has the episodes as videos`() {
        val meta = getJson("aniyomi/$PKG/meta/series/${id("/anime/1")}.json")["meta"]
        assertEquals("Example Show 1", meta["name"].asText())
        assertEquals("series", meta["type"].asText())
        assertEquals("A made-up show.", meta["description"].asText())
        assertEquals(listOf("Action", "Comedy"), meta["genres"].map { it.asText() })
        val videos = meta["videos"]
        assertEquals(listOf("Episode 2", "Episode 1"), videos.map { it["title"].asText() })
        assertEquals(listOf(2, 1), videos.map { it["episode"].asInt() })
        assertEquals(listOf(1, 1), videos.map { it["season"].asInt() })
        assertEquals("2026-01-01T00:00:00Z", videos[1]["released"].asText())
        assertEquals(id("/watch/1-1"), videos[1]["id"].asText())
    }

    @Test
    fun `streams carry the headers and subtitles`() {
        val streams = getJson("aniyomi/$PKG/stream/series/${id("/watch/1-1")}.json")["streams"]
        // The extension's order: its preferred quality (720p, through videoUrlParse) first.
        assertEquals(listOf("720p", "1080p", "480p"), streams.map { it["name"].asText() })
        assertEquals("${site.cdnUrl}/stream/1-1/720.m3u8", streams[0]["url"].asText())
        assertEquals("Example Anime", streams[0]["description"].asText())
        val hints = streams[0]["behaviorHints"]
        assertTrue(hints["notWebReady"].asBoolean())
        val headers = hints["proxyHeaders"]["request"]
        assertEquals("${site.baseUrl}/", headers["Referer"].asText())
        assertEquals("1", headers["X-Example-Stream"].asText())
        assertEquals(listOf("eng", "jpn"), streams[0]["subtitles"].map { it["lang"].asText() })
        assertEquals("${site.cdnUrl}/subs/1-1.en.vtt", streams[0]["subtitles"][0]["url"].asText())

        // A player sending the proxy headers gets the stream; without them the cdn refuses.
        val withHeaders = headers.fields().asSequence().filter { it.key != "User-Agent" }.associate { it.key to it.value.asText() }
        assertEquals(200, TestHttp.get(streams[0]["url"].asText(), withHeaders).statusCode())
        assertEquals(403, TestHttp.get(streams[0]["url"].asText()).statusCode())

        val subs = getJson("aniyomi/$PKG/subtitles/series/${id("/watch/1-1")}.json")["subtitles"]
        assertEquals(listOf("eng", "jpn"), subs.map { it["lang"].asText() })
    }

    @Test
    fun `unknown add-ons and ids`() {
        assertEquals(404, TestHttp.get("$base/aniyomi/org.example.none/manifest.json").statusCode())
        assertEquals(404, TestHttp.get("$base/aniyomi/$PKG/meta/series/cs3:Other:eA.json").statusCode())
        assertEquals(404, TestHttp.get("$base/aniyomi/$PKG/meta/series/aniyomi:$PKG:1:eA.json").statusCode())
        assertEquals(404, TestHttp.get("$base/aniyomi/$PKG/catalog/series/1-popular.json").statusCode())
        assertEquals(405, TestHttp.post("$base/aniyomi/$PKG/manifest.json", "{}").statusCode())
        // A page the site doesn't have is the extension's failure, not the server's.
        val failed = TestHttp.get("$base/aniyomi/$PKG/meta/series/${id("/anime/missing/x")}.json")
        assertEquals(failed.body(), 502, failed.statusCode())
        assertNull(mapper.readTree(failed.body())["meta"])
    }

    @Test
    fun `ids and subtitle languages`() {
        val encoded = AniyomiAddons.encode(PKG, "42", "/watch/1-1?x=y")
        assertEquals("42" to "/watch/1-1?x=y", AniyomiAddons.decode(PKG, encoded))
        assertNull(AniyomiAddons.decode("org.other", encoded))
        assertNull(AniyomiAddons.decode(PKG, "aniyomi:$PKG:x1:eA"))
        assertEquals(listOf("eng", "jpn", "spa", "por", "Klingonish"), listOf("en", "jpn", "Spanish (Latin America)", "Portuguese", "Klingonish").map(AniyomiAddons::languageCode))
    }
}
