package app.yorin.server.aniyomi

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** `contracts/fixtures/extension-host/aniyomi-stremio.json` (in extension-host's test resources) through [AniyomiAddons]. */
class AniyomiStremioFixturesTest {
    private val fixture: JsonObject = Json.parseToJsonElement(
        File(System.getProperty("yorin.extensionHost.fixtures") ?: "../extension-host/src/test/resources/extension-host", "aniyomi-stremio.json").readText(),
    ).jsonObject

    private val JsonElement.str get() = jsonPrimitive.content

    /** A host answering `installed` with [installed] and the other calls from [calls], in order. */
    private class FakeHost(private val installed: JsonElement, calls: JsonArray) {
        val left = calls.map { it.jsonObject }.toMutableList()
        fun call(method: String, args: String): String {
            if (method == "installed") return buildJsonObject { put("result", installed) }.toString()
            val next = left.removeFirstOrNull() ?: error("unexpected call $method $args")
            assertEquals("method", next["method"]!!.jsonPrimitive.content, method)
            assertEquals("args of $method", next["args"], Json.parseToJsonElement(args))
            return JsonObject(next.filterKeys { it == "result" || it == "error" }).toString()
        }
    }

    @Test
    fun replies() {
        val cases = fixture["replies"]!!.jsonArray.map { it.jsonObject }
        assertEquals(23, cases.size)
        cases.forEach { case ->
            val name = case["name"]!!.str
            val host = FakeHost(case["installed"]!!, case["calls"]!!.jsonArray)
            val query = (case["query"] as? JsonObject)?.mapValues { it.value.str }.orEmpty()
            val reply = AniyomiAddons(host::call).handle(case["path"]!!.str, query)
            val expect = case["expect"]!!.jsonObject
            assertEquals(name, expect["body"], reply.body)
            assertEquals(name, expect["status"]!!.jsonPrimitive.int, reply.status)
            assertEquals("$name: calls left", emptyList<JsonObject>(), host.left)
        }
    }

    @Test
    fun ids() {
        val ids = fixture["ids"]!!.jsonObject
        ids["encode"]!!.jsonArray.map { it.jsonObject }.forEach { c ->
            assertEquals(c["name"]!!.str, c["id"]!!.str, AniyomiAddons.encode(c["pkg"]!!.str, c["sourceId"]!!.str, c["url"]!!.str))
        }
        ids["decode"]!!.jsonArray.map { it.jsonObject }.forEach { c ->
            val got = AniyomiAddons.decode(c["pkg"]!!.str, c["id"]!!.str)
            val expect = c["expect"] as? JsonObject
            if (expect == null) assertNull(c["name"]!!.str, got) else assertEquals(c["name"]!!.str, expect["sourceId"]!!.str to expect["url"]!!.str, got)
        }
    }

    @Test
    fun languages() {
        fixture["languages"]!!.jsonArray.map { it.jsonObject }.forEach { c ->
            assertEquals(c["label"]!!.str, c["code"]!!.str, AniyomiAddons.languageCode(c["label"]!!.str))
        }
    }

    @Test
    fun `skip to page`() {
        val pkg = fixture["pkg"]!!.str
        val installed = Json.parseToJsonElement(
            """[{"pkgName":"$pkg","name":"Example","versionName":"14.3","family":"anime","sources":[{"id":"1","name":"Example","lang":"en","supportsLatest":false}]}]""",
        )
        fixture["skip"]!!.jsonArray.map { it.jsonObject }.forEach { c ->
            val size = c["firstPageSize"]!!.jsonPrimitive.int
            val pages = mutableListOf<Int>()
            val call = { method: String, args: String ->
                if (method == "installed") {
                    buildJsonObject { put("result", installed) }.toString()
                } else {
                    val page = Json.parseToJsonElement(args).jsonObject["page"]!!.jsonPrimitive.int
                    pages += page
                    val animes = (1..(if (page == 1) size else 1)).map { """{"url":"/a/$page/$it","title":"x"}""" }
                    """{"result":{"animes":[${animes.joinToString(",")}],"hasNextPage":true}}"""
                }
            }
            AniyomiAddons(call).handle("$pkg/catalog/series/1-popular.json", mapOf("skip" to c["skip"]!!.jsonPrimitive.int.toString()))
            assertEquals(c["name"]!!.str, c["page"]!!.jsonPrimitive.int, pages.last())
        }
    }
}
