package android.net

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** What extensions do with Uri: subtitles written to a file and handed on as file://, query strings built up. */
class UriTest {
    @Test
    fun aFileIsAFileUri() {
        assertEquals("file:///tmp/sub%20titles/en.vtt", Uri.fromFile(File("/tmp/sub titles/en.vtt")).toString())
    }

    @Test
    fun decodeKeepsPlus() {
        assertEquals("a+b c/é", Uri.decode("a+b%20c%2F%C3%A9"))
        assertEquals("a b", Uri.parse("https://example.org/?q=a+b").getQueryParameter("q"))
    }

    @Test
    fun aUriIsBuiltUpon() {
        val built = Uri.parse("https://example.org/api?x=1").buildUpon()
            .appendPath("search")
            .appendQueryParameter("q", "one piece & co")
            .build()
        assertEquals("https://example.org/api/search?x=1&q=one%20piece%20%26%20co", built.toString())
        assertEquals("one piece & co", built.getQueryParameter("q"))
        assertEquals("https://example.org/a", Uri.Builder().scheme("https").authority("example.org").appendPath("a").toString())
    }
}
