// Yorin extension host: Mihon's NetworkHelper (yorinapp/yorin apps/android/core/common, Apache-2.0) with the members
// extensions use. Requests go through the host's HostHttp; no disk cache, no DNS-over-HTTPS, no Cloudflare WebView
// (CloudflareInterceptor only says so).
// Cookies persist in [cookieFile] when the host gives one.
package eu.kanade.tachiyomi.network

import app.yorin.extensionhost.HostHttp
import app.yorin.extensionhost.HostHttpInterceptor
import eu.kanade.tachiyomi.network.interceptor.CloudflareInterceptor
import eu.kanade.tachiyomi.network.interceptor.UncaughtExceptionInterceptor
import eu.kanade.tachiyomi.network.interceptor.UserAgentInterceptor
import okhttp3.OkHttpClient
import java.io.File
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class NetworkHelper(
    http: HostHttp,
    private val userAgent: () -> String,
    cookieFile: File? = null,
) {

    val cookieJar = AndroidCookieJar(cookieFile)

    /**
     * Mihon's client: after the host's transport (which runs the rest of the chain), the interceptors Mihon's app puts
     * on it, in its order: UncaughtExceptionInterceptor, UserAgentInterceptor, CloudflareInterceptor last. Extension
     * libraries check for them by simple name ("UncaughtExceptionInterceptor must be present in default client"), and
     * that IgnoreGzipInterceptor and BrotliInterceptor are not among the network interceptors (they add their own
     * decompression); the transport decompresses itself.
     */
    val client: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(HostHttpInterceptor(http))
        .cookieJar(cookieJar)
        .connectTimeout(30.seconds)
        .readTimeout(30.seconds)
        .callTimeout(2.minutes)
        .addInterceptor(UncaughtExceptionInterceptor())
        .addInterceptor(UserAgentInterceptor(::defaultUserAgentProvider))
        .addInterceptor(CloudflareInterceptor())
        .build()

    /**
     * @deprecated Since extension-lib 1.5
     */
    @Deprecated("The regular client handles Cloudflare by default")
    @Suppress("UNUSED")
    val cloudflareClient: OkHttpClient get() = client

    fun defaultUserAgentProvider() = userAgent().trim()
}
