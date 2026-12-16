package app.yorin.server.net

import app.yorin.server.ServerConfig
import app.yorin.server.TestHttp
import app.yorin.server.YorinServer
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.InetAddress
import java.net.URI
import java.net.URLDecoder
import java.nio.file.Files

class PairingTest {
    private val token = "AbC-_0123456789abcdefghijklmnopqrstuvwxyzAB"
    private val id = "7f8c1f4e-2d33-4c1e-9a55-0b6f3c1d2e4a"

    @Test
    fun payloadIsTheYorinServerUriWithEncodedValues() {
        val p = Pairing("http://192.168.1.20:4610", token, id, "Yorin Server")
        assertEquals("yorin://server?url=http%3A%2F%2F192.168.1.20%3A4610&token=$token&id=$id", p.payload)
    }

    @Test
    fun payloadRoundTrips() {
        val p = Pairing("http://[fd00::5]:4610", token, id, "Living room")
        val uri = URI(p.payload)
        assertEquals("yorin", uri.scheme)
        assertEquals("server", uri.host)
        val query = uri.rawQuery.split('&').associate { it.substringBefore('=') to URLDecoder.decode(it.substringAfter('='), Charsets.UTF_8) }
        assertEquals(listOf("url", "token", "id"), uri.rawQuery.split('&').map { it.substringBefore('=') })
        assertEquals(mapOf("url" to "http://[fd00::5]:4610", "token" to token, "id" to id), query)
    }

    @Test
    fun originsAreBracketedForIpv6() {
        assertEquals("http://192.168.1.20:4610", LanAddress.origin(InetAddress.getByName("192.168.1.20"), 4610))
        assertEquals("http://[fd00:0:0:0:0:0:0:5]:4610", LanAddress.origin(InetAddress.getByName("fd00::5"), 4610))
        assertEquals("http://127.0.0.1:1", LanAddress.advertised("127.0.0.1").let { LanAddress.origin(it, 1) })
    }

    @Test
    fun pairJsonIsServedUnderTheTokenOnly() {
        val dir = Files.createTempDirectory("pair").toFile()
        val server = YorinServer(ServerConfig(port = 0, dataDir = dir, engines = emptySet())).start()
        try {
            val base = "http://127.0.0.1:${server.port}"
            val r = TestHttp.get("$base/${server.identity.token}/pair.json")
            assertEquals(200, r.statusCode())
            val json = jacksonObjectMapper().readTree(r.body())
            assertEquals(base, json["url"].asText())
            assertEquals(server.identity.token, json["token"].asText())
            assertEquals(server.identity.serverId, json["serverId"].asText())
            assertEquals("Yorin Server", json["name"].asText())
            assertEquals(server.pairing().payload, json["payload"].asText())
            assertEquals(404, TestHttp.get("$base/${"x".repeat(43)}/pair.json").statusCode())
            assertEquals(404, TestHttp.get("$base/pair.json").statusCode())
            // Loopback only: nothing is advertised.
            assertNull(server.mdns)
        } finally {
            server.stop()
            dir.deleteRecursively()
        }
    }
}
