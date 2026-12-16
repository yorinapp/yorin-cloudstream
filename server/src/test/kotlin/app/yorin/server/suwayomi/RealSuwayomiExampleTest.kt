package app.yorin.server.suwayomi

import app.yorin.extensionhost.ExampleApk
import app.yorin.extensionhost.FakeSite
import app.yorin.server.TestHttp
import app.yorin.server.http.YorinHttpServer
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import fi.iki.elonen.NanoHTTPD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Our own example Mihon extension in the real Suwayomi-Server, by hand only:
 * `YORIN_REAL_SUWAYOMI_JAR=<the pinned jar> ./gradlew :server:test --tests '*RealSuwayomiExampleTest'` (or
 * `YORIN_REAL_SUWAYOMI_DIR=<dir>` holding it, as RealSuwayomiTest leaves it). Nothing is downloaded: the jar is
 * checked against the pinned SHA-256 and started with its data in a temporary folder. Through the proxy, the example
 * APK is uploaded (`installExternalExtension`: Suwayomi's own dex2jar and bytecode rewrite, then class loading), its
 * Base URL set to the local example site, and popular, details and chapters fetched. Skipped when neither is set.
 *
 * This is the check that the example's dex is one Suwayomi takes, as it takes real extensions': see
 * [ExampleApk.MIN_SDK] for why a min API 24 dex was refused (VerifyError in `chapterFromElement`).
 */
class RealSuwayomiExampleTest {
    private val mapper = jacksonObjectMapper()

    @Test
    fun installsTheExampleAndListsPopular() {
        val jar = System.getenv("YORIN_REAL_SUWAYOMI_JAR")?.takeIf { it.isNotBlank() }?.let(::File)
            ?: System.getenv("YORIN_REAL_SUWAYOMI_DIR")?.takeIf { it.isNotBlank() }?.let { File(it, SuwayomiRelease.PINNED.fileName) }
        assumeTrue("set YORIN_REAL_SUWAYOMI_JAR (or YORIN_REAL_SUWAYOMI_DIR) to run", jar != null)
        assertTrue("no Suwayomi-Server jar at $jar", jar!!.isFile)

        val work = Files.createTempDirectory("suwayomi-example").toFile()
        val site = FakeSite()
        val engine = SuwayomiEngine(File(work, "suwayomi"), localJar = jar)
        var server: YorinHttpServer? = null
        try {
            val apks = ExampleApk(work)
            val apk = apks.build("example", apks.signer("example"))

            engine.start()
            assertEquals(engine.error + "\n" + engine.lastLogLines().joinToString("\n"), SuwayomiEngine.Status.RUNNING, engine.status)
            val token = "e".repeat(43)
            server = YorinHttpServer(
                host = "127.0.0.1", port = 0, token = token, info = { emptyMap() }, router = null,
                suwayomi = { engine.upstream() }, json = { it.toString() },
            ).also { it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }
            val graphql = "http://127.0.0.1:${server.listeningPort}/$token/suwayomi/api/graphql"

            val installed = upload(
                graphql,
                "mutation(\$f: Upload!) { installExternalExtension(input: {extensionFile: \$f}) " +
                    "{ extension { pkgName isInstalled source { nodes { id lang } } } } }",
                apk,
            )["installExternalExtension"]["extension"]
            assertEquals(ExampleApk.PACKAGE, installed["pkgName"].asText())
            assertTrue(installed["isInstalled"].asBoolean())
            val sources = installed["source"]["nodes"].associate { it["lang"].asText() to it["id"].asText() }
            assertEquals(setOf("en", "ja"), sources.keys)
            val en = sources.getValue("en")

            // The Base URL is the example's first preference (an EditTextPreference). Suwayomi changes a preference
            // only on a screen it has built, so the screen is read first.
            val screen = query(graphql, """{ source(id: "$en") { isConfigurable preferences { __typename } } }""")["source"]
            assertTrue(screen["isConfigurable"].asBoolean())
            assertEquals("EditTextPreference", screen["preferences"][0]["__typename"].asText())
            query(graphql, """mutation { updateSourcePreference(input: {source: "$en", change: {position: 0, editTextState: "${site.baseUrl}"}}) { source { id } } }""")

            val popular = query(graphql, """mutation { fetchSourceManga(input: {source: "$en", type: POPULAR, page: 1}) { hasNextPage mangas { id title } } }""")["fetchSourceManga"]
            println("popular: $popular")
            assertEquals(listOf("Popular en 1", "Popular en 2", "Popular en 3"), popular["mangas"].map { it["title"].asText() })
            assertTrue(popular["hasNextPage"].asBoolean())
            val mangaId = popular["mangas"][0]["id"].asInt()

            val details = query(graphql, """mutation { fetchManga(input: {id: $mangaId}) { manga { title author status } } }""")["fetchManga"]["manga"]
            assertEquals("Example Title 1", details["title"].asText())
            assertEquals("A. Writer", details["author"].asText())
            assertEquals("ONGOING", details["status"].asText())

            // chapterFromElement: the method Suwayomi refused, with its SimpleDateFormat (which Suwayomi swaps for its own).
            val chapters = query(graphql, """mutation { fetchChapters(input: {mangaId: $mangaId}) { chapters { name chapterNumber uploadDate scanlator } } }""")["fetchChapters"]["chapters"]
            println("chapters: $chapters")
            val first = chapters.single { it["name"].asText() == "Chapter 1" }
            assertEquals(1.0, first["chapterNumber"].asDouble(), 0.0)
            assertEquals(utc("2026-01-01"), first["uploadDate"].asText().toLong())
            assertEquals("Group A", first["scanlator"].asText())
            assertEquals(2, chapters.size())
        } finally {
            server?.stop()
            engine.stop()
            site.close()
            work.deleteRecursively()
        }
    }

    private fun utc(date: String): Long =
        SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(date).time

    /** A GraphQL query or mutation; its `data`, failing on any error. */
    private fun query(url: String, query: String): JsonNode {
        val r = TestHttp.post(url, mapper.writeValueAsString(mapOf("query" to query)))
        return data(r)
    }

    /** A mutation with one file, as a GraphQL multipart request (the file is variable `f`). */
    private fun upload(url: String, query: String, file: File): JsonNode {
        val boundary = "yorin-${System.nanoTime()}"
        val body = ByteArrayOutputStream()
        fun part(name: String, value: String) = body.write(
            "--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray(),
        )
        part("operations", mapper.writeValueAsString(mapOf("query" to query, "variables" to mapOf("f" to null))))
        part("map", """{"0": ["variables.f"]}""")
        body.write(
            ("--$boundary\r\nContent-Disposition: form-data; name=\"0\"; filename=\"${file.name}\"\r\n" +
                "Content-Type: application/vnd.android.package-archive\r\n\r\n").toByteArray(),
        )
        body.write(file.readBytes())
        body.write("\r\n--$boundary--\r\n".toByteArray())
        val request = HttpRequest.newBuilder(URI(url))
            .header("Content-Type", "multipart/form-data; boundary=$boundary")
            .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
            .build()
        return data(HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString()))
    }

    private fun data(r: HttpResponse<String>): JsonNode {
        assertEquals(r.body(), 200, r.statusCode())
        val answer = mapper.readTree(r.body())
        assertTrue(r.body(), answer["errors"] == null || answer["errors"].isEmpty)
        return answer["data"]
    }
}
