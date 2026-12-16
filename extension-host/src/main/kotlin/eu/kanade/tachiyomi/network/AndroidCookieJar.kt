// Yorin extension host: the API of Mihon's AndroidCookieJar (yorinapp/yorin apps/android/core/common, Apache-2.0),
// kept by the host instead of Android's WebView CookieManager: in memory, and with a [file], persistent cookies
// (those with an expiry) are also kept on disk across restarts, as Android's CookieManager keeps them.
package eu.kanade.tachiyomi.network

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.io.File

class AndroidCookieJar(private val file: File? = null) : CookieJar {

    private val cookies = ArrayList<Cookie>()

    init {
        if (file != null) cookies += load(file)
    }

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        var changed = false
        for (cookie in cookies) {
            changed = this.cookies.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path } || changed
            if (cookie.expiresAt > System.currentTimeMillis()) this.cookies += cookie
            changed = changed || cookie.persistent
        }
        if (changed) save()
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> = get(url)

    @Synchronized
    fun get(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        if (cookies.removeAll { it.expiresAt <= now }) save()
        return cookies.filter { it.matches(url) }
    }

    @Synchronized
    fun remove(url: HttpUrl, cookieNames: List<String>? = null, maxAge: Int = -1): Int {
        val matching = cookies.filter { it.matches(url) && (cookieNames == null || it.name in cookieNames) }
        cookies.removeAll(matching.toSet())
        if (matching.isNotEmpty()) save()
        return matching.size
    }

    @Synchronized
    fun removeAll() {
        cookies.clear()
        save()
    }

    @Serializable
    private class Stored(
        val name: String,
        val value: String,
        val expiresAt: Long,
        val domain: String,
        val path: String,
        val secure: Boolean,
        val httpOnly: Boolean,
        val hostOnly: Boolean,
    )

    /** Writes the persistent cookies (session cookies stay in memory) to [file], through a temporary file. */
    private fun save() {
        val target = file ?: return
        val stored = cookies.filter { it.persistent }.map {
            Stored(it.name, it.value, it.expiresAt, it.domain, it.path, it.secure, it.httpOnly, it.hostOnly)
        }
        try {
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, target.name + ".tmp")
            tmp.writeText(json.encodeToString(serializer, stored))
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        } catch (_: Exception) {
            // Cookies are a convenience: a failed write keeps them in memory.
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val serializer = ListSerializer(Stored.serializer())

        fun load(file: File): List<Cookie> {
            if (!file.isFile) return emptyList()
            val now = System.currentTimeMillis()
            return try {
                json.decodeFromString(serializer, file.readText()).filter { it.expiresAt > now }.map {
                    Cookie.Builder().name(it.name).value(it.value).expiresAt(it.expiresAt).path(it.path).apply {
                        if (it.hostOnly) hostOnlyDomain(it.domain) else domain(it.domain)
                        if (it.secure) secure()
                        if (it.httpOnly) httpOnly()
                    }.build()
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
