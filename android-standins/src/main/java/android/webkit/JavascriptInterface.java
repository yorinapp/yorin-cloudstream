// Yorin stand-in for the Android class of the same name. There is no WebView here (WebView fails with a clear
// message); the class is here so extensions that set one up load.
package android.webkit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD})
public @interface JavascriptInterface {
}
