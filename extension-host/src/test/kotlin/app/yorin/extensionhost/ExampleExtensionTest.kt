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
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Base64

/**
 * The example extension end to end: built into a signed APK, listed by a local repository, installed (downloaded,
 * checked, dex2jar, loaded) and called through [ExtensionHost.call] against the local example site.
 */
class ExampleExtensionTest {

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

    private fun install(apk: String, signingKeys: List<String> = listOf(signer.fingerprint), extra: JsonObject.() -> JsonObject = { this }) =
        buildJsonObject {
            put("apkUrl", "${site.baseUrl}/repo/apk/$apk")
            putJsonArray("signingKeys") { signingKeys.forEach { add(JsonPrimitive(it)) } }
        }.extra()

    private fun JsonElement.str(key: String) = jsonObject[key]!!.jsonPrimitive.content

    @Test
    fun `a repository lists the example`() {
        val repo = host().ok("repo", buildJsonObject { put("url", "${site.baseUrl}/repo/index.min.json") }).jsonObject
        assertEquals("Example Repository", repo["store"]!!.str("name"))
        assertEquals(signer.fingerprint, repo["store"]!!.str("signingKey"))
        val ext = repo["extensions"]!!.jsonArray.single()
        assertEquals(ExampleApk.PACKAGE, ext.str("pkg"))
        assertEquals("${site.baseUrl}/repo/apk/example.apk", ext.str("apkUrl"))
        assertEquals(listOf(idOf("en"), idOf("ja")), ext.jsonObject["sources"]!!.jsonArray.map { it.str("id") })
    }

    @Test
    fun `refused APKs say why`() {
        val host = host()
        assertEquals("unsigned", host.errorCode("install", install("unsigned.apk")))
        assertEquals("unsigned", host.errorCode("install", install("tampered.apk")))
        assertEquals("untrusted", host.errorCode("install", install("example.apk", signingKeys = emptyList())))
        assertEquals("untrusted", host.errorCode("install", install("other-signer.apk")))
        assertEquals("unsupportedLibVersion", host.errorCode("install", install("lib-1.5.apk")))
        val filtered = install("nsfw.apk") { JsonObject(this + ("allowedContentWarnings" to buildJsonArray { add(JsonPrimitive("SAFE")) })) }
        assertEquals("filtered", host.errorCode("install", filtered))
        assertEquals(0, host.ok("installed").jsonArray.size)

        // The user may trust one version of an extension by its signature, as on Android.
        val trusted = install("other-signer.apk", signingKeys = emptyList()) {
            JsonObject(this + ("trustedExtensions" to buildJsonArray { add(JsonPrimitive("${ExampleApk.PACKAGE}:3:${otherSigner.fingerprint}")) }))
        }
        assertEquals(ExampleApk.PACKAGE, host.ok("install", trusted).str("pkgName"))
    }

    @Test
    fun `the example runs end to end`() {
        val dir = Files.createTempDirectory("host").toFile()
        val host = host(dir)
        val ext = host.ok("install", install("example.apk")).jsonObject
        assertEquals("Example Manga", ext.str("name"))
        assertEquals("1.4.3", ext.str("versionName"))
        assertEquals(1.4, ext["libVersion"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals("all", ext.str("lang"))
        assertEquals(listOf(signer.fingerprint), ext["signatures"]!!.jsonArray.map { it.jsonPrimitive.content })

        val sources = host.ok("sources").jsonArray
        assertEquals(listOf(idOf("en"), idOf("ja")), sources.map { it.str("id") })
        val en = idOf("en")
        assertTrue(sources[0].jsonObject["configurable"]!!.jsonPrimitive.boolean)

        // Settings: the listener refuses a value, accepts the site's address; unknown keys are refused too.
        val prefs = host.ok("preferences", buildJsonObject {
            put("source", en)
            putJsonObject("set") {
                put("base_url", site.baseUrl)
                put("quality", "low")
                put("scanlator", false)
                put("missing", "x")
            }
        }).jsonObject
        assertEquals(listOf("missing"), prefs["rejected"]!!.jsonArray.map { it.jsonPrimitive.content })
        val byKey = prefs["preferences"]!!.jsonArray.associateBy { it.str("key") }
        assertEquals("editText", byKey["base_url"]!!.str("type"))
        assertEquals(site.baseUrl, byKey["base_url"]!!.str("value"))
        assertEquals("low", byKey["quality"]!!.str("value"))
        assertEquals("Low", byKey["quality"]!!.str("summary"))
        assertEquals("switch", byKey["scanlator"]!!.str("type"))
        assertFalse(byKey["scanlator"]!!.jsonObject["value"]!!.jsonPrimitive.boolean)
        val refused = host.ok("preferences", buildJsonObject {
            put("source", en)
            putJsonObject("set") { put("base_url", "ftp://example.org") }
        }).jsonObject
        assertEquals(listOf("base_url"), refused["rejected"]!!.jsonArray.map { it.jsonPrimitive.content })

        val popular = host.ok("popular", buildJsonObject { put("source", en); put("page", 1) }).jsonObject
        assertEquals(listOf("Popular en 1", "Popular en 2", "Popular en 3"), popular["mangas"]!!.jsonArray.map { it.str("title") })
        assertEquals("/manga/1", popular["mangas"]!!.jsonArray[0].str("url"))
        assertEquals("${site.baseUrl}/img/cover-1.png", popular["mangas"]!!.jsonArray[0].str("thumbnailUrl"))
        assertTrue(popular["hasNextPage"]!!.jsonPrimitive.boolean)
        val page2 = host.ok("popular", buildJsonObject { put("source", en); put("page", 2) }).jsonObject
        assertFalse(page2["hasNextPage"]!!.jsonPrimitive.boolean)
        val latest = host.ok("latest", buildJsonObject { put("source", en) }).jsonObject
        assertEquals("Latest en 1", latest["mangas"]!!.jsonArray[0].str("title"))

        val filters = host.ok("filters", buildJsonObject { put("source", en) }).jsonArray
        assertEquals(listOf("header", "select", "checkbox", "text", "separator", "group", "sort"), filters.map { it.str("type") })
        val state = JsonArray(
            filters.map { f ->
                val o = f.jsonObject
                when (o["type"]!!.jsonPrimitive.content) {
                    "select" -> JsonObject(o + ("state" to JsonPrimitive(1)))
                    "checkbox" -> JsonObject(o + ("state" to JsonPrimitive(true)))
                    "text" -> JsonObject(o + ("state" to JsonPrimitive("A. Writer")))
                    "group" -> JsonObject(o + ("state" to buildJsonArray {
                        add(buildJsonObject { put("type", "tristate"); put("name", "Action"); put("state", 1) })
                        add(buildJsonObject { put("type", "tristate"); put("name", "Comedy"); put("state", 2) })
                    }))
                    "sort" -> JsonObject(o + ("state" to buildJsonObject { put("index", 0); put("ascending", true) }))
                    else -> o
                }
            },
        )
        val search = host.ok("search", buildJsonObject { put("source", en); put("query", "one"); put("filters", state) }).jsonObject
        assertEquals(
            "Found asc=true author=A. Writer completed=1 exclude=Comedy genre=Action q=one sort=title status=ongoing",
            search["mangas"]!!.jsonArray.single().str("title"),
        )
        val plain = host.ok("search", buildJsonObject { put("source", en); put("query", "two") }).jsonObject
        assertEquals("Found asc=false q=two sort=updated status=any", plain["mangas"]!!.jsonArray.single().str("title"))

        // Details: a redirect that sets a cookie the next page needs.
        val manga = popular["mangas"]!!.jsonArray[0].jsonObject
        val details = host.ok("details", buildJsonObject { put("source", en); put("manga", manga) }).jsonObject
        assertEquals("Example Title 1", details.str("title"))
        assertEquals("/manga/1", details.str("url"))
        assertEquals("A. Writer", details.str("author"))
        assertEquals("Action, Comedy", details.str("genre"))
        assertEquals(1, details["status"]!!.jsonPrimitive.int)
        assertTrue(details["initialized"]!!.jsonPrimitive.boolean)

        val chapters = host.ok("chapters", buildJsonObject { put("source", en); put("manga", manga) }).jsonArray
        assertEquals(listOf("Chapter 2", "Chapter 1"), chapters.map { it.str("name") })
        assertEquals("/chapter/1-2", chapters[0].str("url"))
        assertEquals(1_769_904_000_000L, chapters[0].jsonObject["dateUpload"]!!.jsonPrimitive.long)
        assertEquals("2.0", chapters[0].str("chapterNumber"))
        assertNull(chapters[0].jsonObject["scanlator"]?.takeUnless { it is kotlinx.serialization.json.JsonNull })

        val pages = host.ok("pages", buildJsonObject { put("source", en); put("chapter", chapters[1]) }).jsonArray
        assertEquals(3, pages.size)
        assertEquals("${site.baseUrl}/img/1-1-0.png", pages[0].str("imageUrl"))
        assertEquals("${site.baseUrl}/page/1-1-2", pages[2].str("url"))
        val image = host.ok("image", buildJsonObject { put("source", en); put("page", pages[2]) }).jsonObject
        assertEquals("${site.baseUrl}/img/1-1-2.png", image.str("imageUrl"))
        assertEquals("image/png", image.str("contentType"))
        assertTrue(Base64.getDecoder().decode(image.str("data")).contentEquals(FakeSite.png("1-1-2.png")))
        // A cover as Mihon loads it: with the source's headers (the site wants its Referer).
        val cover = host.ok("cover", buildJsonObject { put("source", en); put("url", "${site.baseUrl}/img/cover-1.png") }).jsonObject
        assertEquals("image/png", cover.str("contentType"))
        assertTrue(Base64.getDecoder().decode(cover.str("data")).contentEquals(FakeSite.png("cover-1.png")))

        assertEquals("unknownSource", host.errorCode("popular", buildJsonObject { put("source", "1") }))
        assertEquals("unknownMethod", host.errorCode("nothing", JsonObject(emptyMap())))

        // After a restart: the extension and its settings are still there.
        val again = host(dir)
        assertEquals(2, again.ok("sources").jsonArray.size)
        val afterRestart = again.ok("popular", buildJsonObject { put("source", en) }).jsonObject
        assertEquals("Popular en 1", afterRestart["mangas"]!!.jsonArray[0].str("title"))
        assertEquals(true, again.ok("uninstall", buildJsonObject { put("pkgName", ExampleApk.PACKAGE) }).jsonPrimitive.boolean)
        assertEquals(0, again.ok("sources").jsonArray.size)
    }

    @Test
    fun `the example is dexed as real extensions are`() {
        // dex 035 (min API 21): Suwayomi-Server refuses the Java 8 classes dex2jar makes of a 037 (ExampleApk.MIN_SDK).
        val apk = File.createTempFile("example", ".apk").apply { writeBytes(site.repoFiles.getValue("apk/example.apk")) }
        try {
            val magic = java.util.zip.ZipFile(apk).use { zip -> zip.getInputStream(zip.getEntry("classes.dex")).readNBytes(8) }
            assertEquals("dex\n035\u0000", String(magic, Charsets.ISO_8859_1))
        } finally {
            apk.delete()
        }
    }

    companion object {
        private lateinit var site: FakeSite
        private lateinit var signer: ExampleApk.Signer
        private lateinit var otherSigner: ExampleApk.Signer

        /** Mihon's generateId for the example's sources. */
        fun idOf(lang: String): String {
            val bytes = MessageDigest.getInstance("MD5").digest("example manga/$lang/1".toByteArray())
            return ((0..7).map { bytes[it].toLong() and 0xff shl 8 * (7 - it) }.reduce(Long::or) and Long.MAX_VALUE).toString()
        }

        @BeforeClass
        @JvmStatic
        fun buildApks() {
            site = FakeSite()
            val work = Files.createTempDirectory("example-apk").toFile()
            val apks = ExampleApk(work)
            signer = apks.signer("example")
            otherSigner = apks.signer("other")
            val example = apks.build("example", signer)
            site.putRepoFile("apk/example.apk", example)
            site.putRepoFile("apk/unsigned.apk", apks.build("unsigned", null))
            site.putRepoFile("apk/other-signer.apk", apks.build("other-signer", otherSigner))
            site.putRepoFile("apk/lib-1.5.apk", apks.build("lib-1.5", signer, versionName = "1.5.1", extensionLib = null))
            site.putRepoFile("apk/nsfw.apk", apks.build("nsfw", signer, nsfw = 1))
            // A signed APK whose dex changed afterwards (a byte of its compressed data).
            val tampered = example.readBytes()
            val dexAt = indexOf(tampered, "classes.dex".toByteArray()) + "classes.dex".length + 64
            tampered[dexAt] = (tampered[dexAt].toInt() xor 0x55).toByte()
            site.repoFiles["apk/tampered.apk"] = tampered

            site.repoFiles["repo.json"] = """
                {"meta": {"name": "Example Repository", "shortName": "Example", "website": "https://example.org",
                 "signingKeyFingerprint": "${signer.fingerprint}"}}
            """.trimIndent().toByteArray()
            site.repoFiles["index.min.json"] = """
                [{"name": "Tachiyomi: Example Manga", "pkg": "${ExampleApk.PACKAGE}", "apk": "example.apk", "lang": "all",
                  "code": 3, "version": "1.4.3", "nsfw": 0, "sources": [
                    {"id": ${idOf("en")}, "lang": "en", "name": "Example Manga", "baseUrl": "https://example.org"},
                    {"id": ${idOf("ja")}, "lang": "ja", "name": "Example Manga", "baseUrl": "https://example.org"}]}]
            """.trimIndent().toByteArray()
        }

        private fun indexOf(haystack: ByteArray, needle: ByteArray): Int =
            (0..haystack.size - needle.size).first { i -> needle.indices.all { haystack[i + it] == needle[it] } }

        @AfterClass
        @JvmStatic
        fun stopSite() = site.close()
    }
}
