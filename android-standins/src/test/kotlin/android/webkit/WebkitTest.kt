package android.webkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Extensions that solve a challenge in a WebView set up a WebViewClient and WebChromeClient: those classes are here so
 * the extension loads, and its first WebView fails with a clear message instead of NoClassDefFoundError.
 */
class WebkitTest {
    private class Client : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? = null
    }

    @Test
    fun clientsLoadAndAWebViewFailsClearly() {
        Client()
        WebChromeClient().onConsoleMessage(ConsoleMessage("m", "s", 1, ConsoleMessage.MessageLevel.LOG))
        assertEquals(404, WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), null).statusCode)
        try {
            WebView(null)
            fail("there is no WebView")
        } catch (e: UnsupportedOperationException) {
            assertTrue(e.message!!, "WebView" in e.message!!)
        }
        // Asked before one is made: no WebView package, as on a device without one
        assertEquals(null, WebView.getCurrentWebViewPackage())
        // Code that adds a WebView to a layout verifies only if it is a View
        assertTrue(android.view.ViewGroup::class.java.isAssignableFrom(WebView::class.java))
    }
}
