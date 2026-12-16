package app.yorin.extensionhost

import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.double
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File

/**
 * `contracts/fixtures/extension-host` (copied to src/test/resources/extension-host): the rules every extension host
 * follows. A port of Android's `ExtensionHostFixturesTest`, the reference.
 */
class ExtensionHostFixturesTest {

    // The app's Json (Mihon's AppBindings.providesJson)
    private val json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

    private fun fixture(name: String): JsonObject =
        Json.parseToJsonElement(File(System.getProperty("yorin.extensionHost.fixtures"), name).readText()).jsonObject

    private val JsonElement.str get() = jsonPrimitive.content
    private val JsonElement.strOrNull get() = (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content

    @Test
    fun `source ids are Mihon's generateId`() {
        val cases = fixture("source-ids.json")["cases"]!!.jsonArray
        assertEquals(17, cases.size)
        cases.map { it.jsonObject }.forEach { case ->
            val source = IdSource(case["source"]!!.str, case["lang"]!!.str, case["versionId"]!!.jsonPrimitive.int)
            val name = case["name"]!!.str
            assertEquals(name, case["id"]!!.str, source.id.toString())
            assertEquals(name, case["id"]!!.str, source.idFor(source.name, source.lang, source.versionId).toString())
        }
    }

    @Test
    fun `repository indexes`() {
        val fixture = fixture("repo-index.json")
        var count = 0
        fixture["index"]!!.jsonArray.map { it.jsonObject }.forEach { case ->
            val url = case["url"]!!.str
            val body = case["body"]!!.str
            val expect = case["expect"]!!.jsonObject
            val name = case["name"]!!.str
            count++
            when (expect["kind"]!!.str) {
                "error" -> assertThrows(name, IllegalArgumentException::class.java) { ExtensionIndex.read(json, url, body) }
                "follow" -> assertEquals(name, ExtensionIndex.Result.Follow(expect["url"]!!.str), ExtensionIndex.read(json, url, body))
                "legacyList" -> assertEquals(
                    name,
                    ExtensionIndex.Result.LegacyList(expect["repoUrl"]!!.str),
                    ExtensionIndex.read(json, url, body),
                )
                "store" -> {
                    val read = ExtensionIndex.read(json, url, body) as ExtensionIndex.Result.Store
                    assertEquals(name, store(expect["store"]!!.jsonObject), read.store)
                    val extensions = read.extensionList?.toAvailableExtensions(read.store)
                    assertEquals(name, expect["extensions"]?.let(::normalise), extensions?.let(::encode))
                }
                else -> error("unknown kind")
            }
        }
        fixture["extensions"]!!.jsonArray.map { it.jsonObject }.forEach { case ->
            val store = store(case["store"]!!.jsonObject)
            val body = case["body"]!!.str
            count++
            val extensions = if (store.isLegacy) {
                ExtensionIndex.legacyExtensions(json, store, body)
            } else {
                ExtensionIndex.storeExtensions(json, store, body)
            }
            assertEquals(case["name"]!!.str, normalise(case["expect"]!!), encode(extensions))
        }
        assert(count > 0)
    }

    private fun bytes(file: String) =
        File(File(System.getProperty("yorin.extensionHost.fixtures"), "index-v2"), file).readBytes()

    @Test
    fun `protobuf store indexes (index_v2)`() {
        val fixture = fixture("repo-index-v2.json")
        var count = 0
        fixture["index"]!!.jsonArray.map { it.jsonObject }.forEach { case ->
            val url = case["url"]!!.str
            val data = bytes(case["file"]!!.str)
            val expect = case["expect"]!!.jsonObject
            val name = case["name"]!!.str
            count++
            when (expect["kind"]!!.str) {
                "error" -> assertThrows(name, IllegalArgumentException::class.java) { ExtensionIndex.read(json, url, data) }
                "store" -> {
                    val read = ExtensionIndex.read(json, url, data) as ExtensionIndex.Result.Store
                    assertEquals(name, store(expect["store"]!!.jsonObject), read.store)
                    val extensions = read.extensionList?.toAvailableExtensions(read.store)
                    assertEquals(name, expect["extensions"]?.let(::normalise), extensions?.let(::encode))
                }
                else -> error("unknown kind")
            }
        }
        fixture["extensions"]!!.jsonArray.map { it.jsonObject }.forEach { case ->
            val store = store(case["store"]!!.jsonObject)
            count++
            assertEquals(
                case["name"]!!.str,
                normalise(case["expect"]!!),
                encode(ExtensionIndex.storeExtensions(json, store, bytes(case["file"]!!.str))),
            )
        }
        assertEquals(5, count)
    }

    /** What [responses] (a `repo-resolve.json` case's) answer, as [HostHttp]: one request, no redirects. */
    private fun site(responses: JsonObject, seen: MutableList<String> = mutableListOf()) = HostHttp { request ->
        seen += request.url
        val r = responses[request.url]?.jsonObject
        val status = r?.get("status")?.jsonPrimitive?.int ?: 404
        val body = r?.get("file")?.let { bytes(it.str) } ?: r?.get("body")?.str?.toByteArray() ?: ByteArray(0)
        val headers = r?.get("location")?.let { listOf("Location" to it.str) } ?: emptyList()
        HostResponse(status, "", headers, body)
    }

    @Test
    fun `repositories end to end`() {
        val cases = fixture("repo-resolve.json")["cases"]!!.jsonArray.map { it.jsonObject }
        assert(cases.isNotEmpty())
        cases.forEach { case ->
            val name = case["name"]!!.str
            val http = site(case["responses"]!!.jsonObject)
            val get = { url: String ->
                val r = http.execute(HostRequest("GET", url, emptyList(), null, 1000))
                RepoRedirects.Answer(r.code, r.headers.firstOrNull { it.first == "Location" }?.second, r.body)
            }
            val outcome = runCatching { ExtensionIndex.resolve(json, case["url"]!!.str, get) }
            val expect = case["expect"]!!.jsonObject
            val error = expect["error"]?.str
            if (error != null) {
                val code = when (val e = outcome.exceptionOrNull()) {
                    is RepoRedirects.FetchException -> e.code
                    is IllegalArgumentException -> "badRepository"
                    else -> "no error: ${outcome.getOrNull()?.first}"
                }
                assertEquals(name, error, code)
            } else {
                val (store, extensions) = outcome.getOrThrow()
                val s = expect["store"]!!.jsonObject
                assertEquals(name, s["indexUrl"]!!.str, store.indexUrl)
                assertEquals(name, s["name"]!!.str, store.name)
                assertEquals(name, s["isLegacy"]!!.jsonPrimitive.boolean, store.isLegacy)
                assertEquals(name, s["extensionListUrl"]?.strOrNull, store.extensionListUrl)
                assertEquals(name, expect["packages"]!!.jsonArray.map { it.str }, extensions.map { it.pkgName })
            }
        }
    }

    @Test
    fun `repository redirects`() {
        val fixture = fixture("redirects.json")
        assertEquals(RepoRedirects.MAX_REDIRECTS, fixture["maxRedirects"]!!.jsonPrimitive.int)
        fixture["cases"]!!.jsonArray.map { it.jsonObject }.forEach { case ->
            val expect = case["expect"]!!.jsonObject
            val want = when {
                "follow" in expect -> RepoRedirects.Next.Follow(expect["follow"]!!.str)
                "error" in expect -> RepoRedirects.Next.Refuse(expect["error"]!!.str)
                else -> RepoRedirects.Next.Done
            }
            val next = RepoRedirects.next(
                from = case["from"]!!.str,
                status = case["status"]!!.jsonPrimitive.int,
                location = case["location"]?.strOrNull,
                hop = case["hop"]!!.jsonPrimitive.int,
            )
            assertEquals(case["name"]!!.str, want, next)
        }
    }

    /** ExtensionHost.fetch follows the redirects itself, one HostHttp request per hop, for `repo` and `install`. */
    @Test
    fun `the host follows repository and APK redirects itself`() {
        val case = fixture("repo-resolve.json")["cases"]!!.jsonArray.map { it.jsonObject }
            .first { it["name"]!!.str.startsWith("a code-hosting /raw/ link") }
        val seen = mutableListOf<String>()
        val host = ExtensionHost(java.nio.file.Files.createTempDirectory("host").toFile(), site(case["responses"]!!.jsonObject, seen))
        val answer = Json.parseToJsonElement(host.call("repo", """{"url":"${case["url"]!!.str}"}""")).jsonObject
        val result = answer["result"]!!.jsonObject
        assertEquals(case["url"]!!.str, result["store"]!!.jsonObject["indexUrl"]!!.str)
        assertEquals(4, result["extensions"]!!.jsonArray.size)
        assertEquals(case["responses"]!!.jsonObject.keys.toList(), seen)

        fun installError(responses: String): String {
            val http = site(Json.parseToJsonElement(responses).jsonObject)
            val h = ExtensionHost(java.nio.file.Files.createTempDirectory("host").toFile(), http)
            val a = Json.parseToJsonElement(h.call("install", """{"apkUrl":"https://example.org/a.apk"}""")).jsonObject
            return a["error"]!!.jsonObject["code"]!!.str
        }
        assertEquals(
            "insecureRedirect",
            installError("""{"https://example.org/a.apk":{"status":302,"location":"http://example.org/a.apk"}}"""),
        )
        val chain = (0..5).joinToString(",") { i ->
            val from = if (i == 0) "https://example.org/a.apk" else "https://example.org/hop/$i"
            "\"$from\":{\"status\":302,\"location\":\"https://example.org/hop/${i + 1}\"}"
        }
        assertEquals("tooManyRedirects", installError("{$chain}"))
        // Followed to a body that isn't an APK: the redirect itself was fine
        assertEquals(
            "malformed",
            installError(
                """{"https://example.org/a.apk":{"status":302,"location":"/b.apk"},"https://example.org/b.apk":{"status":200,"body":"x"}}""",
            ),
        )
    }

    private fun store(o: JsonObject) = ExtensionStore(
        indexUrl = o["indexUrl"]!!.str,
        name = o["name"]!!.str,
        badgeLabel = o["badgeLabel"]!!.str,
        signingKey = o["signingKey"]!!.str,
        contact = ExtensionStore.Contact(website = o["website"]!!.str, discord = o["discord"]?.strOrNull),
        isLegacy = o["isLegacy"]!!.jsonPrimitive.boolean,
        extensionListUrl = o["extensionListUrl"]?.strOrNull,
    )

    private fun encode(extensions: List<AvailableExtension>): JsonArray = buildJsonArray {
        extensions.forEach { e ->
            add(
                buildJsonObject {
                    put("name", e.name)
                    put("pkg", e.pkgName)
                    put("apkUrl", e.apkUrl)
                    put("iconUrl", e.iconUrl)
                    put("libVersion", e.libVersion)
                    put("versionCode", e.versionCode)
                    put("versionName", e.versionName)
                    put("lang", e.lang)
                    put("contentWarning", e.contentWarning.name)
                    put(
                        "sources",
                        buildJsonArray {
                            e.sources.forEach { s ->
                                add(
                                    buildJsonObject {
                                        put("id", s.id.toString())
                                        put("name", s.name)
                                        put("lang", s.lang)
                                        put("baseUrl", s.baseUrl)
                                    },
                                )
                            }
                        },
                    )
                },
            )
        }
    }

    /** Expected extensions with libVersion and versionCode as the numbers [encode] writes. */
    private fun normalise(expected: JsonElement): JsonArray = JsonArray(
        expected.jsonArray.map { e ->
            JsonObject(
                e.jsonObject.toMutableMap().apply {
                    put("libVersion", JsonPrimitive(e.jsonObject["libVersion"]!!.jsonPrimitive.double))
                    put("versionCode", JsonPrimitive(e.jsonObject["versionCode"]!!.jsonPrimitive.long))
                },
            )
        },
    )

    @Test
    fun `filter lists encode and take a state`() {
        val fixture = fixture("filters.json")
        fixture["encode"]!!.jsonArray.map { it.jsonObject }.forEach { case ->
            val filters = FilterList(case["filters"]!!.jsonArray.map(::filter))
            assertEquals(case["name"]!!.str, case["filters"], FilterJson.encode(filters))
        }
        fixture["apply"]!!.jsonArray.map { it.jsonObject }.forEach { case ->
            val filters = case["filters"]!!.jsonArray.map(::filter)
            FilterJson.apply(filters, case["state"]!!.jsonArray)
            assertEquals(case["name"]!!.str, case["expect"], FilterJson.encode(filters))
        }
    }

    /** A source's filter, built from its fixture form. */
    private fun filter(element: JsonElement): Filter<*> {
        val o = element.jsonObject
        val name = o["name"]!!.str
        val values = o["values"]?.jsonArray?.map { it.str }?.toTypedArray()
        val state = o["state"]
        return when (o["type"]!!.str) {
            "header" -> Filter.Header(name)
            "separator" -> Filter.Separator(name)
            "text" -> object : Filter.Text(name, state!!.str) {}
            "checkbox" -> object : Filter.CheckBox(name, state!!.jsonPrimitive.boolean) {}
            "tristate" -> object : Filter.TriState(name, state!!.jsonPrimitive.int) {}
            "select" -> object : Filter.Select<String>(name, values!!, state!!.jsonPrimitive.int) {}
            "sort" -> object : Filter.Sort(
                name,
                values!!,
                (state as? JsonObject)?.let {
                    Selection(it["index"]!!.jsonPrimitive.int, it["ascending"]!!.jsonPrimitive.boolean)
                },
            ) {}
            "group" -> object : Filter.Group<Filter<*>>(name, state!!.jsonArray.map(::filter)) {}
            else -> error("unknown filter type")
        }
    }

    @Test
    fun `support check`() {
        val fixture = fixture("support-check.json")
        assertEquals(fixture["supportedLibVersions"]!!.jsonArray.map { it.jsonPrimitive.double }, ExtensionSupport.SUPPORTED_LIB_VERSIONS)
        fixture["cases"]!!.jsonArray.map { it.jsonObject }.forEach { case ->
            val ext = case["extension"]!!.jsonObject
            val meta = ext["metaData"] as? JsonObject
            val signatures = ext["signatures"]!!.jsonArray.map { it.str }
            val storeKeys = case["storeSigningKeys"]!!.jsonArray.map { it.str }
            val trusted = case["trustedExtensions"]!!.jsonArray.map { it.str }.toSet()
            val allowed = (case["allowedContentWarnings"] as? JsonArray)?.map { ContentWarning.valueOf(it.str) }?.toSet()
            val verdict = ExtensionSupport.check(
                metadata = meta?.let {
                    ExtensionSupport.Metadata(
                        extensionLib = it["tachiyomix.extensionLib"]?.jsonPrimitive?.float,
                        sourceClass = it["tachiyomi.extension.class"]?.str,
                        nsfw = it["tachiyomi.extension.nsfw"]?.jsonPrimitive?.int,
                        contentWarning = it["tachiyomix.contentWarning"]?.jsonPrimitive?.int,
                    )
                },
                versionName = ext["versionName"]?.str,
                signatures = signatures,
                isTrusted = {
                    ExtensionSupport.isTrusted(
                        pkgName = ext["pkgName"]!!.str,
                        versionCode = ext["versionCode"]!!.jsonPrimitive.long,
                        signatures = signatures,
                        storeSigningKeys = storeKeys,
                        trustedExtensions = trusted,
                    )
                },
                allowedContentWarnings = allowed,
            )
            val expect = case["expect"]!!.jsonObject
            val name = case["name"]!!.str
            assertEquals(name, expect["reason"]!!.str, verdict.reason.code)
            assertEquals(name, expect["supported"]!!.jsonPrimitive.boolean, verdict.supported)
            assertEquals(name, (expect["libVersion"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.double, verdict.libVersion)
            assertEquals(name, expect["contentWarning"]!!.str, verdict.contentWarning.name)
        }
    }

    private class IdSource(override val name: String, override val lang: String, override val versionId: Int) :
        HttpSource() {
        override val baseUrl = "https://example.org"
        override val supportsLatest = false

        fun idFor(name: String, lang: String, versionId: Int) = generateId(name, lang, versionId)
    }
}
