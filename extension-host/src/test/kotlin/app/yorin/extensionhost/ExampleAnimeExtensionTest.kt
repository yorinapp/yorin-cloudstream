package app.yorin.extensionhost

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.security.MessageDigest

/**
 * Our example Aniyomi extension end to end: built into signed APKs (lib 14, and the hosters variant as lib 16),
 * listed by a local repository, installed, and called through [ExtensionHost.call] against the made-up anime site,
 * whose streams on its "cdn" only answer with the headers the videos carry.
 */
class ExampleAnimeExtensionTest {

    private fun host(dir: File = Files.createTempDirectory("host").toFile()) = ExtensionHost(dir, OkHttpHostHttp())

    private fun ExtensionHost.ok(method: String, args: JsonObject = JsonObject(emptyMap())): JsonElement {
        val answer = Json.parseToJsonElement(call(method, args.toString())).jsonObject
        return answer["result"] ?: throw AssertionError("$method failed: ${answer["error"]}")
    }

    private fun ExtensionHost.errorCode(method: String, args: JsonObject): String {
        val answer = Json.parseToJsonElement(call(method, args.toString())).jsonObject
        assertNull("$method should fail", answer["result"])
        return answer["error"]!!.jsonObject["code"]!!.jsonPrimitive.content
    }

    private fun install(apk: String) = buildJsonObject {
        put("apkUrl", "${site.baseUrl}/repo/apk/$apk")
        putJsonArray("signingKeys") { add(JsonPrimitive(signer.fingerprint)) }
    }

    private fun JsonElement.str(key: String) = jsonObject[key]!!.jsonPrimitive.content

    private fun ExtensionHost.pointAtSite(source: String) {
        val prefs = ok("preferences", buildJsonObject {
            put("source", source)
            putJsonObject("set") { put("base_url", site.baseUrl) }
        }).jsonObject
        assertEquals(emptyList<String>(), prefs["rejected"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    /** Fetches [url] as a player would, with the video's [headers]. */
    private fun play(url: String, headers: JsonObject): Int {
        val request = HttpRequest.newBuilder(URI(url))
        headers.forEach { (name, value) -> if (!name.equals("User-Agent", true)) request.header(name, value.jsonPrimitive.content) }
        return HttpClient.newHttpClient().send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode()
    }

    @Test
    fun `repositories say which extensions are anime`() {
        val legacy = host().ok("repo", buildJsonObject { put("url", "${site.baseUrl}/repo/index.min.json") }).jsonObject
        val ext = legacy["extensions"]!!.jsonArray.single()
        assertEquals("Example Anime", ext.str("name"))
        assertEquals("anime", ext.str("family"))
        assertEquals("14.0", ext.str("libVersion"))
        assertEquals(listOf(idOf("example anime", "en"), idOf("example anime", "ja")), ext.jsonObject["sources"]!!.jsonArray.map { it.str("id") })

        // The store index (index_v2) of a repository with both kinds.
        val store = host().ok("repo", buildJsonObject { put("url", "${site.baseUrl}/repo/index-v2.json") }).jsonObject
        assertEquals(
            mapOf("app.yorin.example.mihon" to "manga", ANIME_HOSTERS_PACKAGE to "anime", "eu.kanade.tachiyomi.animeextension.en.example" to "anime"),
            store["extensions"]!!.jsonArray.associate { it.str("pkg") to it.str("family") },
        )
    }

    @Test
    fun `the support check reads Aniyomi's metadata`() {
        fun info(versionName: String, extensionLib: Int?, feature: String = "tachiyomi.animeextension"): ApkInfo {
            val meta = buildList {
                add(BinaryXmlWriter.Node("meta-data", listOf("name" to BinaryXmlWriter.Value.Str("tachiyomi.animeextension.class"), "value" to BinaryXmlWriter.Value.Str(".Example"))))
                add(BinaryXmlWriter.Node("meta-data", listOf("name" to BinaryXmlWriter.Value.Str("aniyomix.contentWarning"), "value" to BinaryXmlWriter.Value.IntValue(2))))
                extensionLib?.let { add(BinaryXmlWriter.Node("meta-data", listOf("name" to BinaryXmlWriter.Value.Str("aniyomix.extensionLib"), "value" to BinaryXmlWriter.Value.IntValue(it)))) }
            }
            val manifest = BinaryXmlWriter.Node(
                "manifest",
                listOf("package" to BinaryXmlWriter.Value.Str("org.example.anime"), "versionCode" to BinaryXmlWriter.Value.IntValue(1), "versionName" to BinaryXmlWriter.Value.Str(versionName)),
                listOf(
                    BinaryXmlWriter.Node("uses-feature", listOf("name" to BinaryXmlWriter.Value.Str(feature))),
                    BinaryXmlWriter.Node("application", listOf("label" to BinaryXmlWriter.Value.Str("Aniyomi: Example")), meta),
                ),
            )
            return ApkInfo.fromManifest(BinaryXml.parse(BinaryXmlWriter.write(manifest)))
        }

        fun verdict(info: ApkInfo) = ExtensionSupport.check(
            info.supportMetadata, info.versionName, listOf("00ff"), { true }, null, info.family ?: ExtensionFamily.MANGA,
        )

        val v14 = info("14.3", null)
        assertEquals(ExtensionFamily.ANIME, v14.family)
        assertEquals("Example", v14.name)
        assertEquals(listOf("org.example.anime.Example"), v14.sourceClasses)
        assertEquals(ExtensionSupport.Verdict(ExtensionSupport.Reason.Ok, 14.0, ContentWarning.NSFW), verdict(v14))
        // aniyomix.extensionLib (an integer) wins over the version name.
        assertEquals(17.0, verdict(info("1.0.2", 17)).libVersion)
        for (unsupported in listOf("13.1", "15.1", "1.4.3")) {
            assertEquals(unsupported, ExtensionSupport.Reason.UnsupportedLibVersion, verdict(info(unsupported, null)).reason)
        }
        // A Mihon lib is not an Aniyomi lib, and the other way round.
        assertEquals(ExtensionSupport.Reason.UnsupportedLibVersion, ExtensionSupport.check(
            ExtensionSupport.Metadata(0f, ".Example", 0, null), "14.3", listOf("00ff"), { true }, null,
        ).reason)
        assertNull(info("14.3", null, feature = "something.else").family)

        assertEquals(ExtensionFamily.ANIME, ExtensionFamily.of("eu.kanade.tachiyomi.animeextension.en.example", 14.0))
        assertEquals(ExtensionFamily.ANIME, ExtensionFamily.of("org.example", 16.0))
        assertEquals(ExtensionFamily.MANGA, ExtensionFamily.of("eu.kanade.tachiyomi.extension.en.example", 1.4))
    }

    @Test
    fun `the lib 14 example runs end to end`() {
        val dir = Files.createTempDirectory("host").toFile()
        val host = host(dir)
        assertEquals("unsupportedLibVersion", host.errorCode("install", install("anime-lib-15.apk")))
        val ext = host.ok("install", install("example-anime.apk")).jsonObject
        assertEquals(ExampleApk.ANIME_PACKAGE, ext.str("pkgName"))
        assertEquals("anime", ext.str("family"))
        assertEquals("Example Anime", ext.str("name"))
        assertEquals(14.0, ext.str("libVersion").toDouble(), 0.0)
        assertEquals("all", ext.str("lang"))

        val sources = host.ok("sources").jsonArray
        val en = idOf("example anime", "en")
        assertEquals(listOf(en, idOf("example anime", "ja")), sources.map { it.str("id") })
        assertEquals("anime", sources[0].str("family"))
        assertTrue(sources[0].jsonObject["configurable"]!!.jsonPrimitive.boolean)
        host.pointAtSite(en)
        val prefs = host.ok("preferences", buildJsonObject { put("source", en) }).jsonObject["preferences"]!!.jsonArray
        assertEquals(listOf("base_url", "preferred_quality"), prefs.map { it.str("key") })
        assertEquals("720p", prefs[1].str("value"))

        // Manga calls don't reach anime sources, nor the other way round.
        assertEquals("unknownSource", host.errorCode("popular", buildJsonObject { put("source", en) }))

        val popular = host.ok("anime.popular", buildJsonObject { put("source", en); put("page", 1) }).jsonObject
        assertEquals(listOf("Popular Show 1", "Popular Show 2", "Popular Show 3"), popular["animes"]!!.jsonArray.map { it.str("title") })
        assertEquals("/anime/1", popular["animes"]!!.jsonArray[0].str("url"))
        assertEquals("${site.baseUrl}/img/cover-1.jpg", popular["animes"]!!.jsonArray[0].str("thumbnailUrl"))
        assertTrue(popular["hasNextPage"]!!.jsonPrimitive.boolean)
        assertFalse(host.ok("anime.popular", buildJsonObject { put("source", en); put("page", 2) }).jsonObject["hasNextPage"]!!.jsonPrimitive.boolean)
        assertEquals("Latest Show 1", host.ok("anime.latest", buildJsonObject { put("source", en) }).jsonObject["animes"]!!.jsonArray[0].str("title"))

        val filters = host.ok("anime.filters", buildJsonObject { put("source", en) }).jsonArray
        assertEquals(listOf("header", "select", "checkbox", "separator", "group", "sort"), filters.map { it.str("type") })
        val state = JsonArray(
            filters.map { f ->
                val o = f.jsonObject
                when (o["type"]!!.jsonPrimitive.content) {
                    "select" -> JsonObject(o + ("state" to JsonPrimitive(2)))
                    "checkbox" -> JsonObject(o + ("state" to JsonPrimitive(true)))
                    "group" -> JsonObject(o + ("state" to buildJsonArray {
                        add(buildJsonObject { put("type", "tristate"); put("name", "Action"); put("state", 1) })
                        add(buildJsonObject { put("type", "tristate"); put("name", "Comedy"); put("state", 2) })
                    }))
                    "sort" -> JsonObject(o + ("state" to buildJsonObject { put("index", 0); put("ascending", true) }))
                    else -> o
                }
            },
        )
        val search = host.ok("anime.search", buildJsonObject { put("source", en); put("query", "one"); put("filters", state) }).jsonObject
        assertEquals("Found asc=true dub=1 q=one sort=title tag=Action type=movie without=Comedy", search["animes"]!!.jsonArray.single().str("title"))
        val plain = host.ok("anime.search", buildJsonObject { put("source", en); put("query", "two") }).jsonObject
        assertEquals("Found asc=false q=two sort=updated type=any", plain["animes"]!!.jsonArray.single().str("title"))

        val anime = popular["animes"]!!.jsonArray[0].jsonObject
        val details = host.ok("anime.details", buildJsonObject { put("source", en); put("anime", anime) }).jsonObject
        assertEquals("Example Show 1", details.str("title"))
        assertEquals("/anime/1", details.str("url"))
        assertEquals("Studio Example", details.str("author"))
        assertEquals("Action, Comedy", details.str("genre"))
        assertEquals(2, details["status"]!!.jsonPrimitive.int)
        assertTrue(details["initialized"]!!.jsonPrimitive.boolean)

        val episodes = host.ok("anime.episodes", buildJsonObject { put("source", en); put("anime", anime) }).jsonArray
        assertEquals(listOf("Episode 2", "Episode 1"), episodes.map { it.str("name") })
        assertEquals("/watch/1-2", episodes[0].str("url"))
        assertEquals(1_769_904_000_000L, episodes[0].jsonObject["dateUpload"]!!.jsonPrimitive.long)
        assertEquals("2.0", episodes[0].str("episodeNumber"))

        // Videos: the preferred quality (720p, from its player page through videoUrlParse) first, then by quality;
        // each with the headers the cdn wants, the subtitles and the audio track.
        val videos = host.ok("anime.videos", buildJsonObject { put("source", en); put("episode", episodes[1]) }).jsonArray
        assertEquals(listOf("720p", "1080p", "480p"), videos.map { it.str("quality") })
        assertEquals("${site.cdnUrl}/stream/1-1/720.m3u8", videos[0].str("url"))
        assertEquals("${site.baseUrl}/player/1-1-720", videos[0].str("pageUrl"))
        assertEquals("${site.cdnUrl}/stream/1-1/1080.m3u8", videos[1].str("url"))
        val headers = videos[0].jsonObject["headers"]!!.jsonObject
        assertEquals("${site.baseUrl}/", headers["Referer"]!!.jsonPrimitive.content)
        assertEquals("1", headers["X-Example-Stream"]!!.jsonPrimitive.content)
        assertTrue(headers["User-Agent"]!!.jsonPrimitive.content.isNotBlank())
        assertEquals(
            listOf("${site.cdnUrl}/subs/1-1.en.vtt" to "English", "${site.cdnUrl}/subs/1-1.ja.vtt" to "Japanese"),
            videos[0].jsonObject["subtitles"]!!.jsonArray.map { it.str("url") to it.str("lang") },
        )
        assertEquals("Japanese", videos[0].jsonObject["audio"]!!.jsonArray.single().str("lang"))
        assertEquals(200, play(videos[0].str("url"), headers))
        assertEquals(403, play(videos[0].str("url"), JsonObject(emptyMap())))

        // The extension's own order follows its setting.
        host.ok("preferences", buildJsonObject { put("source", en); putJsonObject("set") { put("preferred_quality", "480p") } })
        val reordered = host.ok("anime.videos", buildJsonObject { put("source", en); put("episode", episodes[1]) }).jsonArray
        assertEquals(listOf("480p", "1080p", "720p"), reordered.map { it.str("quality") })

        // After a restart: the extension, its family and its settings are still there.
        val again = host(dir)
        assertEquals("anime", again.ok("installed").jsonArray.single().str("family"))
        assertEquals("Popular Show 1", again.ok("anime.popular", buildJsonObject { put("source", en) }).jsonObject["animes"]!!.jsonArray[0].str("title"))
        assertEquals(true, again.ok("uninstall", buildJsonObject { put("pkgName", ExampleApk.ANIME_PACKAGE) }).jsonPrimitive.boolean)
        assertEquals(0, again.ok("sources").jsonArray.size)
    }

    @Test
    fun `the lib 16 example's hosters`() {
        val host = host()
        val ext = host.ok("install", install("example-hosters.apk")).jsonObject
        assertEquals(16.0, ext.str("libVersion").toDouble(), 0.0)
        val source = idOf("example hosters", "en")
        assertEquals(listOf(source), ext.jsonObject["sources"]!!.jsonArray.map { it.str("id") })
        host.pointAtSite(source)
        assertEquals("unsupported", host.errorCode("anime.latest", buildJsonObject { put("source", source) }))

        val anime = host.ok("anime.popular", buildJsonObject { put("source", source) }).jsonObject["animes"]!!.jsonArray[0].jsonObject
        val details = host.ok("anime.details", buildJsonObject { put("source", source); put("anime", anime) }).jsonObject
        assertEquals("${site.baseUrl}/img/banner-1.jpg", details.str("backgroundUrl"))
        val episodes = host.ok("anime.episodes", buildJsonObject { put("source", source); put("anime", anime) }).jsonArray
        assertEquals(listOf(false, true), episodes.map { it.jsonObject["fillermark"]!!.jsonPrimitive.boolean })

        // The inline hoster's video, the lazy hoster's two (one resolved by resolveVideo, one it refuses), nothing
        // from the broken hoster; highest first, as sortVideos orders them.
        val videos = host.ok("anime.videos", buildJsonObject { put("source", source); put("episode", episodes[1]) }).jsonArray
        assertEquals(
            listOf("Lazy Player 1080p" to "Lazy Player", "Lazy Player 720p" to "Lazy Player", "Inline Player 360p" to "Inline Player"),
            videos.map { it.str("quality") to it.str("hoster") },
        )
        assertEquals("${site.cdnUrl}/stream/1-1/1080.m3u8", videos[0].str("url"))
        videos.forEach { assertEquals(200, play(it.str("url"), it.jsonObject["headers"]!!.jsonObject)) }
        assertTrue(videos.all { it.jsonObject["subtitles"]!!.jsonArray.isEmpty() && it.jsonObject["pageUrl"] == null })
        assertTrue(site.requests.any { "/hoster/broken/1-1" in it })
    }

    companion object {
        const val ANIME_HOSTERS_PACKAGE = "app.yorin.example.aniyomi.hosters"
        private lateinit var site: FakeAnimeSite
        private lateinit var signer: ExampleApk.Signer

        /** Aniyomi's generateId, the same as Mihon's. */
        fun idOf(name: String, lang: String): String {
            val bytes = MessageDigest.getInstance("MD5").digest("$name/$lang/1".toByteArray())
            return ((0..7).map { bytes[it].toLong() and 0xff shl 8 * (7 - it) }.reduce(Long::or) and Long.MAX_VALUE).toString()
        }

        @BeforeClass
        @JvmStatic
        fun buildApks() {
            site = FakeAnimeSite()
            val work = Files.createTempDirectory("example-anime-apk").toFile()
            val apks = ExampleApk(work, jar = File(System.getProperty("yorin.exampleAnime.jar")))
            signer = apks.signer("example")
            fun build(name: String, versionName: String, sourceClass: String, packageName: String = ExampleApk.ANIME_PACKAGE) =
                apks.build(
                    name, signer, versionName = versionName, extensionLib = null, sourceClass = sourceClass,
                    family = ExtensionFamily.ANIME, packageName = packageName, label = "Example Anime",
                )
            site.repoFiles["apk/example-anime.apk"] = build("example-anime", "14.3", ".ExampleAnimeFactory").readBytes()
            site.repoFiles["apk/anime-lib-15.apk"] = build("anime-lib-15", "15.1", ".ExampleAnimeFactory").readBytes()
            site.repoFiles["apk/example-hosters.apk"] =
                build("example-hosters", "16.1", "app.yorin.example.aniyomi.ExampleHosters", ANIME_HOSTERS_PACKAGE).readBytes()

            site.repoFiles["repo.json"] = """
                {"meta": {"name": "Example Anime Repository", "website": "https://example.org",
                 "signingKeyFingerprint": "${signer.fingerprint}"}}
            """.trimIndent().toByteArray()
            site.repoFiles["index.min.json"] = """
                [{"name": "Aniyomi: Example Anime", "pkg": "${ExampleApk.ANIME_PACKAGE}", "apk": "example-anime.apk", "lang": "all",
                  "code": 3, "version": "14.3", "nsfw": 0, "sources": [
                    {"id": ${idOf("example anime", "en")}, "lang": "en", "name": "Example Anime", "baseUrl": "https://example.org"},
                    {"id": ${idOf("example anime", "ja")}, "lang": "ja", "name": "Example Anime", "baseUrl": "https://example.org"}]}]
            """.trimIndent().toByteArray()
            fun entry(pkg: String, lib: String) = """
                {"name": "Example", "packageName": "$pkg", "resources": {"apkUrl": "${site.baseUrl}/repo/apk/x.apk", "iconUrl": ""},
                 "extensionLib": "$lib", "versionCode": 1, "versionName": "$lib.1", "contentWarning": "CONTENT_WARNING_SAFE",
                 "sources": [{"id": 1, "name": "Example", "language": "en"}]}
            """.trimIndent()
            site.repoFiles["index-v2.json"] = """
                {"name": "Example Store", "badgeLabel": "Example", "signingKey": "${signer.fingerprint}",
                 "contact": {"website": "https://example.org"}, "extensionListUrl": null, "extensionList": {"extensions": [
                   ${entry("app.yorin.example.mihon", "1.4")}, ${entry(ANIME_HOSTERS_PACKAGE, "16")},
                   ${entry("eu.kanade.tachiyomi.animeextension.en.example", "14")}]}}
            """.trimIndent().toByteArray()
        }

        @AfterClass
        @JvmStatic
        fun stopSite() = site.close()
    }
}
