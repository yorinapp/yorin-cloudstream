// Yorin stand-in for the Android class of the same name. The host draws no images (no android.graphics on the
// iPhone runtime): the class is here so extensions that mention it load, and drawing fails with a clear message.
package android.graphics;

public class Canvas {
    public Canvas() {
        throw new UnsupportedOperationException(Bitmap.UNSUPPORTED);
    }

    public Canvas(Bitmap bitmap) {
        throw new UnsupportedOperationException(Bitmap.UNSUPPORTED);
    }

    public void drawBitmap(Bitmap bitmap, Rect src, Rect dst, Paint paint) {
        throw new UnsupportedOperationException(Bitmap.UNSUPPORTED);
    }

    public void drawBitmap(Bitmap bitmap, float left, float top, Paint paint) {
        throw new UnsupportedOperationException(Bitmap.UNSUPPORTED);
    }
}
