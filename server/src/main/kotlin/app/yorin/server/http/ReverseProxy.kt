package app.yorin.server.http

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.Locale

/** A proxied answer: status, headers to pass on, and the body as a stream ([length] is -1 when unknown). */
class ProxyResponse(
    val status: Int,
    val headers: Map<String, List<String>>,
    val body: InputStream,
    val length: Long,
) {
    val contentType: String? get() = headers.entries.firstOrNull { it.key.equals("content-type", true) }?.value?.firstOrNull()
}

/**
 * Forwards a request to a loopback upstream (Suwayomi) and streams the answer back. Hop-by-hop headers and the
 * pseudo-headers NanoHTTPD adds are dropped; everything else passes unchanged, both ways.
 */
class ReverseProxy(
    private val client: HttpClient = HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_1_1)
        .followRedirects(HttpClient.Redirect.NEVER)
        .connectTimeout(Duration.ofSeconds(5))
        .build(),
    private val timeout: Duration = Duration.ofMinutes(5),
) {
    /**
     * @param path the upstream path, starting with `/` (already percent-decoded, as NanoHTTPD gives it)
     * @param rawQuery the query string as received, or null
     */
    fun forward(
        upstream: URI,
        method: String,
        path: String,
        rawQuery: String?,
        headers: Map<String, String>,
        body: ByteArray?,
    ): ProxyResponse {
        val encodedPath = URI(null, null, path, null).rawPath
        val target = URI(upstream.toString().trimEnd('/') + encodedPath + (rawQuery?.takeIf { it.isNotEmpty() }?.let { "?$it" } ?: ""))
        val builder = HttpRequest.newBuilder(target).timeout(timeout)
        for ((name, value) in headers) {
            if (name.lowercase(Locale.ROOT) in DROPPED_REQUEST) continue
            builder.header(name, value)
        }
        val publisher = if (body == null || body.isEmpty()) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofByteArray(body)
        builder.method(method, publisher)
        val response = try {
            client.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream())
        } catch (e: IOException) {
            val message = """{"error":"Suwayomi is not reachable: ${e.message?.replace("\"", "'") ?: "connection failed"}"}"""
            val bytes = message.toByteArray()
            return ProxyResponse(502, mapOf("Content-Type" to listOf("application/json")), ByteArrayInputStream(bytes), bytes.size.toLong())
        }
        val passed = response.headers().map().filterKeys { it.lowercase(Locale.ROOT) !in DROPPED_RESPONSE && it != ":status" }
        val length = response.headers().firstValueAsLong("content-length").orElse(-1)
        return ProxyResponse(response.statusCode(), passed, response.body(), length)
    }

    companion object {
        // java.net.http refuses some of these itself (host, connection, content-length, expect, upgrade).
        private val HOP_BY_HOP = setOf(
            "connection", "keep-alive", "proxy-authenticate", "proxy-authorization", "te", "trailer",
            "transfer-encoding", "upgrade",
        )
        val DROPPED_REQUEST = HOP_BY_HOP + setOf("host", "content-length", "expect", "remote-addr", "http-client-ip")
        val DROPPED_RESPONSE = HOP_BY_HOP + setOf("content-length")
    }
}
