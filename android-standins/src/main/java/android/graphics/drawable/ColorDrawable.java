// Yorin stand-in for the Android class of the same name. The host draws no images (no android.graphics on the
// iPhone runtime): the class is here so extensions that mention it load, and drawing fails with a clear message.
package android.graphics.drawable;

public class ColorDrawable extends Drawable {
    public ColorDrawable() {
    }

    public ColorDrawable(int color) {
    }
}
