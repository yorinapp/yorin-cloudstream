package app.yorin.cloudstream.server

import app.yorin.cloudstream.admin.AdminApi
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import fi.iki.elonen.NanoHTTPD
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

/** The real server on a real socket: loopback only, token in the path, JSON bodies. */
class CompanionServerTest {
    private val token = "secret-token"
    private val service = FakeService()
    private lateinit var server: CompanionServer
    private val mapper = jacksonObjectMapper()

    @Before
    fun start() {
        server = CompanionServer(Router(token, service, AdminApi(service, "9.9.9", { "http://127.0.0.1:${server.listeningPort}/$token" })))
        server.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
    }

    @After
    fun stop() = server.stop()

    private fun call(method: String, path: String, body: String? = null, contentType: String = "application/json"): Pair<Int, String> {
        val conn = URL("http://127.0.0.1:${server.listeningPort}$path").openConnection() as HttpURLConnection
        conn.requestMethod = method
        if (body != null) {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", contentType)
            conn.outputStream.use { it.write(body.toByteArray()) }
        }
        val status = conn.responseCode
        val text = (if (status < 400) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText().orEmpty()
        return status to text
    }

    @Test
    fun listensOnTheLoopbackAddressOnly() {
        assertTrue(server.listeningPort > 0)
        val bound = server.javaClass.superclass!!.getDeclaredField("hostname").also { it.isAccessible = true }.get(server)
        assertEquals("127.0.0.1", bound)
        assertTrue(InetAddress.getByName(bound as String).isLoopbackAddress)
    }

    @Test
    fun statusOverHttp() {
        val (code, text) = call("GET", "/$token/status")
        assertEquals(200, code)
        assertEquals("9.9.9", mapper.readTree(text)["versionName"].asText())
    }

    @Test
    fun wrongTokenIs404OverHttp() {
        assertEquals(404, call("GET", "/nope/status").first)
        assertEquals(404, call("GET", "/status").first)
        assertEquals(404, call("POST", "/nope/repos", """{"url":"https://r.test/repo.json"}""").first)
        assertTrue(service.calls.isEmpty())
    }

    @Test
    fun postBodyReachesTheService() {
        val (code, _) = call("POST", "/$token/repos", """{"url":"https://r.test/repo.json"}""")
        assertEquals(200, code)
        assertEquals("addRepo https://r.test/repo.json", service.calls.single())
        assertEquals(400, call("POST", "/$token/repos", """{"url":"https://bad.test/repo.json"}""").first)
    }

    @Test
    fun jsonBodyIsReadEvenWithAFormContentType() {
        // curl -d sends application/x-www-form-urlencoded; the body is still the JSON the client meant.
        val (code, _) = call("POST", "/$token/repos", """{"url":"https://r.test/repo.json"}""", "application/x-www-form-urlencoded")
        assertEquals(200, code)
        assertEquals("addRepo https://r.test/repo.json", service.calls.single())
    }

    @Test
    fun deleteWithQueryAndStremioRoute() {
        assertEquals(200, call("DELETE", "/$token/repos?url=https%3A%2F%2Fknown.test%2Frepo.json").first)
        assertEquals("removeRepo https://known.test/repo.json", service.calls.single())
        val (code, text) = call("GET", "/$token/x/FakeProvider/manifest.json")
        assertEquals(200, code)
        assertEquals("Fake Site", mapper.readTree(text)["name"].asText())
    }

    @Test
    fun badGatewayIsRepresentable() {
        val (code, _) = call("GET", "/$token/x/FakeProvider/stream/series/cs3:FakeProvider:aHR0cHM6Ly9mYWtlLnRlc3QvZmFpbA.json")
        assertEquals(502, code)
    }
}
