package app.yorin.extensionhost

import eu.kanade.tachiyomi.network.AndroidCookieJar
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** The host's cookie jar keeps persistent cookies on disk across restarts; session cookies stay in memory. */
class CookieJarTest {
    private val url = "https://manga.example/list".toHttpUrl()

    private fun cookie(header: String) = Cookie.parse(url, header)!!

    @Test
    fun persistentCookiesSurviveARestart() {
        val dir = Files.createTempDirectory("cookies").toFile()
        val file = File(dir, "cookies.json")
        val jar = AndroidCookieJar(file)
        jar.saveFromResponse(url, listOf(
            cookie("cf_clearance=abc; Max-Age=3600; Path=/; Secure; HttpOnly"),
            cookie("session=xyz; Path=/"),
            cookie("wide=1; Max-Age=3600; Domain=manga.example"),
        ))
        assertEquals(setOf("cf_clearance", "session", "wide"), jar.get(url).map { it.name }.toSet())
        assertTrue(file.isFile)

        val restarted = AndroidCookieJar(file)
        val kept = restarted.get(url).associateBy { it.name }
        assertEquals(setOf("cf_clearance", "wide"), kept.keys)
        assertTrue(kept.getValue("cf_clearance").secure)
        assertTrue(kept.getValue("cf_clearance").httpOnly)
        assertTrue(kept.getValue("cf_clearance").hostOnly)
        assertEquals(false, kept.getValue("wide").hostOnly)
        assertEquals(listOf("wide"), restarted.get("https://img.manga.example/".toHttpUrl()).map { it.name })

        restarted.remove(url, listOf("cf_clearance"))
        assertEquals(listOf("wide"), AndroidCookieJar(file).get(url).map { it.name })
        restarted.removeAll()
        assertEquals(emptyList<Cookie>(), AndroidCookieJar(file).get(url))
        dir.deleteRecursively()
    }

    @Test
    fun expiredOrUnreadableCookiesAreDropped() {
        val dir = Files.createTempDirectory("cookies").toFile()
        val file = File(dir, "cookies.json")
        val jar = AndroidCookieJar(file)
        jar.saveFromResponse(url, listOf(cookie("gone=1; Max-Age=3600")))
        jar.saveFromResponse(url, listOf(cookie("gone=1; Max-Age=0")))
        assertEquals(emptyList<Cookie>(), AndroidCookieJar(file).get(url))
        file.writeText("not json")
        assertEquals(emptyList<Cookie>(), AndroidCookieJar(file).get(url))
        assertEquals(emptyList<Cookie>(), AndroidCookieJar().get(url))
        dir.deleteRecursively()
    }
}
