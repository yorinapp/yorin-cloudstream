// Yorin stand-in for the Android class of the same name. There is no WebView here (WebView fails with a clear
// message); the class is here so extensions that set one up load.
package android.webkit;

public abstract class WebSettings {
    public static final int LOAD_DEFAULT = -1;
    public static final int LOAD_NO_CACHE = 2;
    public static final int MIXED_CONTENT_ALWAYS_ALLOW = 0;

    public static String getDefaultUserAgent(android.content.Context context) {
        return System.getProperty("http.agent", "Mozilla/5.0");
    }

    public abstract void setJavaScriptEnabled(boolean flag);
    public abstract void setDomStorageEnabled(boolean flag);
    public abstract void setUserAgentString(String ua);
    public abstract String getUserAgentString();
    public abstract void setBlockNetworkImage(boolean flag);
    public abstract void setLoadsImagesAutomatically(boolean flag);
    public abstract void setCacheMode(int mode);
    public abstract void setDatabaseEnabled(boolean flag);
    public abstract void setMixedContentMode(int mode);
    public abstract void setUseWideViewPort(boolean use);
    public abstract void setLoadWithOverviewMode(boolean overview);
}
