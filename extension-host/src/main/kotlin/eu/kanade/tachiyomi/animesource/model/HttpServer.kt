// Aniyomi's source API for the Yorin extension host, written from the public surface of Aniyomi's extensions-lib
// (https://github.com/aniyomiorg/extensions-lib, Apache-2.0; tags 14, v16 and v17): what Aniyomi extensions link against.
package eu.kanade.tachiyomi.animesource.model

import fi.iki.elonen.NanoHTTPD

/**
 * A local HTTP server an extension serves its videos from (lib 17, `AnimeHttpSource.createHttpServer`), on NanoHTTPD as
 * in Aniyomi. The host starts and stops it: when a video's address or one of its tracks' starts with
 * [PLACEHOLDER_URL], the host starts the source's server and puts [url] in its place. Bound to 127.0.0.1 on a free
 * port, so only this device reaches it.
 */
open class HttpServer : NanoHTTPD("127.0.0.1", 0) {
    /** Scheme, address and port of the running server, as `http://127.0.0.1:<port>`. */
    val url: String
        get() = "http://127.0.0.1:$listeningPort"

    companion object {
        const val PLACEHOLDER_URL = "http://localhost:1"
    }
}
