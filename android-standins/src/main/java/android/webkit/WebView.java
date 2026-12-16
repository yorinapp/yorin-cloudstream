// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
// A WebView needs Android: creating one fails with a clear message.
package android.webkit;

import android.content.Context;
import android.view.ViewGroup;

/** A ViewGroup, as on Android, so code that adds one to a layout verifies. */
public class WebView extends ViewGroup {
    /** Android answers null when the device has no WebView. */
    public static android.content.pm.PackageInfo getCurrentWebViewPackage() {
        return null;
    }

    public static ClassLoader getWebViewClassLoader() {
        throw new UnsupportedOperationException("This extension needs a WebView, which the Yorin extension host does not have");
    }

    public static void setWebContentsDebuggingEnabled(boolean enabled) {
    }

    public WebView(Context context) {
        super(context);
        throw new UnsupportedOperationException("This extension needs a WebView, which the Yorin extension host does not have");
    }
}
