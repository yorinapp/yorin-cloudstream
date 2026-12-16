// Yorin extension host: stands in for Mihon's CloudflareInterceptor (yorinapp/yorin apps/android/core/common,
// Apache-2.0), which solves Cloudflare's challenge in a WebView. The host has no WebView: it recognises the challenge
// as Mihon does and fails with a clear message instead.
package eu.kanade.tachiyomi.network.interceptor

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * The last interceptor of the default client, as in Mihon; extension libraries check that it is there (by its simple
 * name) and keep it last. A Cloudflare challenge (403 or 503 from a Cloudflare server) ends in [IOException]; every
 * other answer passes through.
 */
class CloudflareInterceptor : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)
        if (response.code in ERROR_CODES && response.header("Server") in SERVER_CHECK) {
            response.close()
            throw IOException("${request.url.host} answers with a Cloudflare challenge, which needs a WebView: not available here")
        }
        return response
    }

    private companion object {
        val ERROR_CODES = listOf(403, 503)
        val SERVER_CHECK = arrayOf("cloudflare-nginx", "cloudflare")
    }
}
