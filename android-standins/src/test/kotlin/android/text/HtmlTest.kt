package android.text

import org.junit.Assert.assertEquals
import org.junit.Test

/** Extensions turn description HTML into text with Html.fromHtml. */
class HtmlTest {
    @Test
    fun fromHtmlKeepsTheTextAndItsLines() {
        val text = Html.fromHtml("<p>One &amp; <b>two</b></p><p>Three<br>four&#33;</p><script>x()</script>", Html.FROM_HTML_MODE_LEGACY)
        assertEquals("One & two\n\nThree\nfour!", text.toString())
        assertEquals("a\nb", Html.fromHtml("<p>a</p><p>b</p>", Html.FROM_HTML_MODE_COMPACT).toString())
    }
}
