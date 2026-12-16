package app.yorin.server.net

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * What a Yorin app needs to connect: the server's address (`http://<host>:<port>`, no token, no trailing slash), its
 * token and its server id. The QR code holds [payload], `yorin://server?url=<url>&token=<token>&id=<serverId>` with
 * each value percent-encoded; `GET /<token>/pair.json` answers [json].
 */
data class Pairing(val url: String, val token: String, val serverId: String, val name: String) {
    val payload: String
        get() = "yorin://server?url=${encode(url)}&token=${encode(token)}&id=${encode(serverId)}"

    fun json(): Map<String, Any?> = mapOf(
        "url" to url,
        "token" to token,
        "serverId" to serverId,
        "name" to name,
        "payload" to payload,
    )

    private companion object {
        /** RFC 3986 percent-encoding (URLEncoder is form encoding: a space would become '+'). */
        fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20")
    }
}
