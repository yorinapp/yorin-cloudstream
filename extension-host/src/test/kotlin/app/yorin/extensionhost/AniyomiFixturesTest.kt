package app.yorin.extensionhost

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
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** The Aniyomi cases of `contracts/fixtures/extension-host`: support-check familyCases, repo-index families and animeExtensions. */
class AniyomiFixturesTest {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    private fun fixture(name: String): JsonObject =
        Json.parseToJsonElement(File(System.getProperty("yorin.extensionHost.fixtures"), name).readText()).jsonObject

    private val JsonElement.str get() = jsonPrimitive.content
    private val JsonElement.strOrNull get() = (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content

    /** The manifest a case's extension stands for, read by [ApkInfo.fromManifest] as an APK's. */
    private fun manifest(ext: JsonObject): BinaryXml.Element {
        val attrs = buildMap<String, BinaryXml.Value> {
            put("package", BinaryXml.Value.Str(ext["pkgName"]!!.str))
            put("versionCode", BinaryXml.Value.IntValue(ext["versionCode"]!!.jsonPrimitive.long.toInt()))
            ext["versionName"]?.strOrNull?.let { put("versionName", BinaryXml.Value.Str(it)) }
        }
        val root = BinaryXml.Element("manifest", attrs)
        ext["features"]!!.jsonArray.forEach { root.children += BinaryXml.Element("uses-feature", mapOf("name" to BinaryXml.Value.Str(it.str))) }
        val app = BinaryXml.Element("application", emptyMap())
        (ext["metaData"] as? JsonObject)?.forEach { (key, value) ->
            val p = value.jsonPrimitive
            val v: BinaryXml.Value = when {
                p.isString -> BinaryXml.Value.Str(p.content)
                p.content.contains('.') -> BinaryXml.Value.FloatValue(p.content.toFloat())
                else -> BinaryXml.Value.IntValue(p.intOrNull!!)
            }
            app.children += BinaryXml.Element("meta-data", mapOf("name" to BinaryXml.Value.Str(key), "value" to v))
        }
        root.children += app
        return root
    }

    @Test
    fun `support check by family`() {
        val fixture = fixture("support-check.json")
        assertEquals(fixture["supportedAnimeLibVersions"]!!.jsonArray.map { it.jsonPrimitive.double }, ExtensionSupport.SUPPORTED_ANIME_LIB_VERSIONS)
        val cases = fixture["familyCases"]!!.jsonArray.map { it.jsonObject }
        assert(cases.isNotEmpty())
        cases.forEach { case ->
            val name = case["name"]!!.str
            val ext = case["extension"]!!.jsonObject
            val info = ApkInfo.fromManifest(manifest(ext))
            val expect = case["expect"]!!.jsonObject
            assertEquals(name, expect["family"]?.strOrNull, info.family?.code)
            val family = info.family ?: return@forEach
            val signatures = ext["signatures"]!!.jsonArray.map { it.str }
            val storeKeys = case["storeSigningKeys"]!!.jsonArray.map { it.str }
            val trusted = case["trustedExtensions"]!!.jsonArray.map { it.str }.toSet()
            val allowed = (case["allowedContentWarnings"] as? JsonArray)?.map { ContentWarning.valueOf(it.str) }?.toSet()
            val verdict = ExtensionSupport.check(
                metadata = if (ext["metaData"] is JsonObject) info.supportMetadata else null,
                versionName = info.versionName,
                signatures = signatures,
                isTrusted = { ExtensionSupport.isTrusted(info.packageName, info.versionCode, signatures, storeKeys, trusted) },
                allowedContentWarnings = allowed,
                family = family,
            )
            assertEquals(name, expect["reason"]!!.str, verdict.reason.code)
            assertEquals(name, expect["supported"]!!.jsonPrimitive.boolean, verdict.supported)
            assertEquals(name, (expect["libVersion"] as? JsonPrimitive)?.doubleOrNull, verdict.libVersion)
            assertEquals(name, expect["contentWarning"]!!.str, verdict.contentWarning.name)
        }
    }

    @Test
    fun `repository families`() {
        val fixture = fixture("repo-index.json")
        fixture["families"]!!.jsonArray.map { it.jsonObject }.forEach { case ->
            assertEquals(case["name"]!!.str, case["expect"]!!.str, ExtensionFamily.of(case["pkg"]!!.str, case["libVersion"]!!.jsonPrimitive.double).code)
        }
        val anime = fixture["animeExtensions"]!!.jsonArray.map { it.jsonObject }
        assertEquals(2, anime.size)
        anime.forEach { case ->
            val store = store(case["store"]!!.jsonObject)
            val body = case["body"]!!.str
            val extensions = if (store.isLegacy) ExtensionIndex.legacyExtensions(json, store, body) else ExtensionIndex.storeExtensions(json, store, body)
            assertEquals(case["name"]!!.str, normalise(case["expect"]!!), encode(extensions))
        }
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
            add(buildJsonObject {
                put("name", e.name); put("pkg", e.pkgName); put("apkUrl", e.apkUrl); put("iconUrl", e.iconUrl)
                put("libVersion", e.libVersion); put("versionCode", e.versionCode); put("versionName", e.versionName)
                put("lang", e.lang); put("contentWarning", e.contentWarning.name); put("family", e.family.code)
                put("sources", buildJsonArray {
                    e.sources.forEach { s -> add(buildJsonObject { put("id", s.id.toString()); put("name", s.name); put("lang", s.lang); put("baseUrl", s.baseUrl) }) }
                })
            })
        }
    }

    private fun normalise(expected: JsonElement): JsonArray = JsonArray(
        expected.jsonArray.map { e ->
            JsonObject(e.jsonObject.toMutableMap().apply {
                put("libVersion", JsonPrimitive(e.jsonObject["libVersion"]!!.jsonPrimitive.double))
                put("versionCode", JsonPrimitive(e.jsonObject["versionCode"]!!.jsonPrimitive.long))
            })
        },
    )
}
