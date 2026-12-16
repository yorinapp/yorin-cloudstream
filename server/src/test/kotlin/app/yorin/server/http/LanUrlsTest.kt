package app.yorin.server.http

import app.yorin.cloudstream.admin.AddonInfo
import app.yorin.cloudstream.admin.AdminApi
import app.yorin.cloudstream.admin.ExtensionService
import app.yorin.cloudstream.admin.ExtensionView
import app.yorin.cloudstream.admin.RepoView
import app.yorin.cloudstream.server.Router
import app.yorin.cloudstream.stremio.StremioAddon
import app.yorin.server.TestHttp
import com.fasterxml.jackson.module.kotlin.jacksonObjectMapper
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** A server bound to every interface hands out URLs with the Host the client used, never 127.0.0.1. */
class LanUrlsTest {
    private val token = "t".repeat(43)
    private val mapper = jacksonObjectMapper()
    private lateinit var server: YorinHttpServer

    /** Only `addons` matters here; it hops to another dispatcher, as the real engine does. */
    private object OneAddon : ExtensionService {
        override suspend fun repos(refresh: Boolean) = emptyList<RepoView>()
        override suspend fun addRepo(url: String): RepoView = error("unused")
        override suspend fun removeRepo(url: String) = false
        override suspend fun install(repoUrl: String, internalName: String): ExtensionView = error("unused")
        override suspend fun update(repoUrl: String, internalName: String): ExtensionView = error("unused")
        override suspend fun uninstall(internalName: String) = false
        override suspend fun addons() = withContext(Dispatchers.IO) { listOf(AddonInfo("ExampleProvider", "Example Site")) }
        override suspend fun addon(internalName: String): StremioAddon? = null
    }

    private fun startOn(host: String) {
        lateinit var self: YorinHttpServer
        val router = Router(token, OneAddon, AdminApi(OneAddon, "test", { self.publicBaseUrl() }, mapper), mapper)
        self = YorinHttpServer(
            host = host, port = 0, token = token, info = { emptyMap() }, router = router,
            suwayomi = { null }, json = { mapper.writeValueAsString(it) },
        )
        server = self.also { it.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false) }
    }

    @After
    fun stop() {
        if (::server.isInitialized) server.stop()
    }

    private fun manifestUrl(host: String?): String {
        val (status, body) = TestHttp.rawGet(server.listeningPort, "/$token/addons", host)
        assertEquals(body, 200, status)
        return mapper.readTree(body)[0]["manifestUrl"].asText()
    }

    @Test
    fun wildcardBindUsesTheRequestHost() {
        startOn("0.0.0.0")
        assertEquals("http://192.168.1.20:4610/$token/x/ExampleProvider/manifest.json", manifestUrl("192.168.1.20:4610"))
        assertEquals("http://yorin-box.local:4610/$token/x/ExampleProvider/manifest.json", manifestUrl("yorin-box.local:4610"))
        assertEquals("http://[fe80::1]:4610/$token/x/ExampleProvider/manifest.json", manifestUrl("[fe80::1]:4610"))
    }

    @Test
    fun noOrBadHostFallsBackToLoopbackForAWildcardBind() {
        startOn("0.0.0.0")
        val fallback = "http://127.0.0.1:${server.listeningPort}/$token/x/ExampleProvider/manifest.json"
        assertEquals(fallback, manifestUrl(null))
        assertEquals(fallback, manifestUrl("evil.example/x?"))
        assertEquals(fallback, manifestUrl("a b"))
    }

    @Test
    fun outsideARequestTheBindAddressIsUsed() {
        startOn("0.0.0.0")
        assertEquals("http://127.0.0.1:${server.listeningPort}/$token", server.publicBaseUrl())
        // The request's host doesn't stick to the thread afterwards.
        manifestUrl("192.168.1.20:4610")
        assertEquals("http://127.0.0.1:${server.listeningPort}/$token", server.publicBaseUrl())
    }

    @Test
    fun loopbackBindKeepsWorking() {
        startOn("127.0.0.1")
        assertEquals("http://127.0.0.1:${server.listeningPort}/$token/x/ExampleProvider/manifest.json", manifestUrl("127.0.0.1:${server.listeningPort}"))
        assertEquals("http://localhost:${server.listeningPort}/$token/x/ExampleProvider/manifest.json", manifestUrl("localhost:${server.listeningPort}"))
    }

    @Test
    fun originOfAcceptsOnlyPlainHosts() {
        assertEquals("http://192.168.1.20:4610", YorinHttpServer.originOf("192.168.1.20:4610"))
        assertEquals("http://box.local", YorinHttpServer.originOf(" box.local "))
        assertEquals("http://[::1]:4610", YorinHttpServer.originOf("[::1]:4610"))
        assertNull(YorinHttpServer.originOf(null))
        assertNull(YorinHttpServer.originOf(""))
        assertNull(YorinHttpServer.originOf("box.local:123456"))
        assertNull(YorinHttpServer.originOf("user@box.local"))
        assertNull(YorinHttpServer.originOf("box.local/../x"))
        assertNull(YorinHttpServer.originOf("-box"))
    }
}
