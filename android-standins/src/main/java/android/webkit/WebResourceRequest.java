// Yorin stand-in for the Android class of the same name. There is no WebView here (WebView fails with a clear
// message); the class is here so extensions that set one up load.
package android.webkit;

import android.net.Uri;
import java.util.Map;

public interface WebResourceRequest {
    Uri getUrl();
    boolean isForMainFrame();
    boolean isRedirect();
    boolean hasGesture();
    String getMethod();
    Map<String, String> getRequestHeaders();
}
