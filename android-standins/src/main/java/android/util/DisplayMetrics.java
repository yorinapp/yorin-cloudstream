// Yorin stand-in for the Android class of the same name. The extension host shows no Android UI: the class is here so
// extensions that build a dialog or a view link (R8 merges such code into classes that run anyway), and showing one
// fails with a clear message.
package android.util;

/** A phone's screen (1080 x 2400 at 420 dpi), for extensions that size a view or an image by it. */
public class DisplayMetrics {
    public static final int DENSITY_DEFAULT = 160;

    public int widthPixels = 1080;
    public int heightPixels = 2400;
    public float density = 2.625f;
    public int densityDpi = 420;
    public float scaledDensity = 2.625f;
    public float xdpi = 420f;
    public float ydpi = 420f;

    public void setToDefaults() {
        DisplayMetrics d = new DisplayMetrics();
        widthPixels = d.widthPixels; heightPixels = d.heightPixels; density = d.density; densityDpi = d.densityDpi;
        scaledDensity = d.scaledDensity; xdpi = d.xdpi; ydpi = d.ydpi;
    }
}
