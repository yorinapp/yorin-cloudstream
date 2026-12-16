package app.yorin.extensionhost

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

/**
 * The default client is set up as Mihon's: extension libraries look its interceptors up by simple name and refuse to
 * build their client without them ("UncaughtExceptionInterceptor must be present in default client").
 */
class NetworkHelperTest {
    private val sent = ArrayList<HostRequest>()

    private fun network(answer: (HostRequest) -> HostResponse) = NetworkHelper({ sent += it; answer(it) }, { "Test UA" })

    private val ok = HostResponse(200, "OK", listOf("Content-Type" to "text/plain"), "fine".toByteArray())

    @Test
    fun theDefaultClientHasMihonsInterceptors() {
        val client = network { ok }.client
        val names = client.interceptors.map { it.javaClass.simpleName }
        assertEquals(listOf("UncaughtExceptionInterceptor", "UserAgentInterceptor", "CloudflareInterceptor"), names.drop(1))
        // An extension that moves the Cloudflare interceptor last and adds its own still goes through the host.
        val builder = client.newBuilder()
        val cloudflare = builder.interceptors().first { it.javaClass.simpleName == "CloudflareInterceptor" }
        builder.interceptors().remove(cloudflare)
        builder.interceptors().add(cloudflare)
        val names2 = client.networkInterceptors.map { it.javaClass.simpleName }
        assertTrue(names2.none { it == "IgnoreGzipInterceptor" || it == "BrotliInterceptor" })
        builder.build().newCall(GET("https://site.example/")).execute().use { assertEquals("fine", it.body.string()) }
        assertEquals("Test UA", sent.single().headers.first { it.first == "User-Agent" }.second)
    }

    @Test
    fun aCloudflareChallengeFailsClearly() {
        val client = network { HostResponse(403, "Forbidden", listOf("Server" to "cloudflare"), "<html>challenge</html>".toByteArray()) }.client
        try {
            client.newCall(GET("https://site.example/")).execute()
            fail("a challenge must fail")
        } catch (e: IOException) {
            assertTrue(e.message!!, "Cloudflare" in e.message!!)
        }
        // A 403 from another server is the site's answer.
        val other = network { HostResponse(403, "Forbidden", listOf("Server" to "nginx"), ByteArray(0)) }.client
        other.newCall(GET("https://site.example/")).execute().use { assertEquals(403, it.code) }
    }

    @Test
    fun anExceptionInAnInterceptorBecomesAnIOException() {
        val client = network { ok }.client.newBuilder().addInterceptor { throw IllegalStateException("broken") }.build()
        try {
            client.newCall(GET("https://site.example/")).execute()
            fail("must throw")
        } catch (e: IOException) {
            assertEquals("broken", e.cause?.message)
        }
    }

    /** Extension libraries add `CompressionInterceptor(Gzip, Brotli, Zstd)`, as Mihon's app has those modules. */
    @Test
    fun anExtensionsCompressionInterceptorWorks() {
        val client = network { ok }.client.newBuilder()
            .addInterceptor(okhttp3.CompressionInterceptor(okhttp3.Gzip, okhttp3.brotli.Brotli, okhttp3.zstd.Zstd))
            .build()
        client.newCall(GET("https://site.example/")).execute().use { assertEquals("fine", it.body.string()) }
        // The transport negotiates compression itself.
        assertTrue(sent.single().headers.none { it.first.equals("Accept-Encoding", true) })
    }
}
