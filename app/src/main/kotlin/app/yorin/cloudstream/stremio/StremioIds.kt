package app.yorin.cloudstream.stremio

import java.util.Base64

/**
 * Ids of the Stremio add-on of one extension: `cs3:<internalName>:<base64url of the CloudStream url or data>`.
 * The payload is a title url for metas and a movie's stream, and an episode's `data` for series streams.
 */
object StremioIds {
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    fun prefix(internalName: String) = "cs3:$internalName:"

    fun encode(internalName: String, payload: String): String =
        prefix(internalName) + encoder.encodeToString(payload.toByteArray(Charsets.UTF_8))

    /** The payload of [id], or null when [id] isn't an id of this extension or isn't valid base64url. */
    fun decode(internalName: String, id: String): String? {
        val prefix = prefix(internalName)
        if (!id.startsWith(prefix)) return null
        return try {
            String(decoder.decode(id.removePrefix(prefix)), Charsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
