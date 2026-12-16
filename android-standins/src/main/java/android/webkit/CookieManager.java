// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
// There is no WebView, so there are no WebView cookies.
package android.webkit;

public class CookieManager {
    private static final CookieManager INSTANCE = new CookieManager();

    public static CookieManager getInstance() {
        return INSTANCE;
    }

    public String getCookie(String url) {
        return null;
    }

    public void setCookie(String url, String value) {
    }

    public void removeAllCookies(ValueCallback<Boolean> callback) {
    }

    public void flush() {
    }
}
