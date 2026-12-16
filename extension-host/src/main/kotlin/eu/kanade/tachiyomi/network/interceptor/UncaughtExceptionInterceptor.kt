// Yorin extension host: Mihon's UncaughtExceptionInterceptor (yorinapp/yorin apps/android/core/common, Apache-2.0).
package eu.kanade.tachiyomi.network.interceptor

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Catches any uncaught exception from later interceptors and turns it into an [IOException], which OkHttp hands to
 * the caller instead of crashing its dispatcher thread. Extension libraries check that the default client has it
 * (by its simple name).
 */
class UncaughtExceptionInterceptor : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        return try {
            chain.proceed(chain.request())
        } catch (e: Exception) {
            if (e is IOException) {
                throw e
            } else {
                throw IOException(e)
            }
        }
    }
}
