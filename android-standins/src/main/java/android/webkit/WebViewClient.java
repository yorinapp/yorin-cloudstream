// Yorin stand-in for the Android class of the same name. There is no WebView here (WebView fails with a clear
// message); the class is here so extensions that set one up load.
package android.webkit;

import android.graphics.Bitmap;

public class WebViewClient {
    public static final int ERROR_UNKNOWN = -1;

    public WebViewClient() {
    }

    public boolean shouldOverrideUrlLoading(WebView view, String url) { return false; }
    public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) { return false; }
    public void onPageStarted(WebView view, String url, Bitmap favicon) { }
    public void onPageFinished(WebView view, String url) { }
    public void onLoadResource(WebView view, String url) { }
    public WebResourceResponse shouldInterceptRequest(WebView view, String url) { return null; }
    public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) { return null; }
    public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) { }
    public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) { }
    public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse errorResponse) { }
    public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) { return false; }
}
