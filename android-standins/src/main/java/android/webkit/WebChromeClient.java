// Yorin stand-in for the Android class of the same name. There is no WebView here (WebView fails with a clear
// message); the class is here so extensions that set one up load.
package android.webkit;

public class WebChromeClient {
    public WebChromeClient() {
    }

    public void onProgressChanged(WebView view, int newProgress) { }
    public boolean onConsoleMessage(ConsoleMessage consoleMessage) { return false; }
}
