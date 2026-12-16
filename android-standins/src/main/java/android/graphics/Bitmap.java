// Yorin stand-in for the Android class of the same name. The host draws no images (no android.graphics on the
// iPhone runtime): the class is here so extensions that mention it load, and drawing fails with a clear message.
package android.graphics;

import java.io.OutputStream;

public final class Bitmap {
    static final String UNSUPPORTED = "Images cannot be decoded or drawn here (android.graphics is not available in the Yorin extension host)";

    public enum Config { ALPHA_8, RGB_565, ARGB_4444, ARGB_8888, RGBA_F16, HARDWARE, RGBA_1010102 }

    public enum CompressFormat { JPEG, PNG, WEBP, WEBP_LOSSY, WEBP_LOSSLESS }

    private Bitmap() {
    }

    public static Bitmap createBitmap(int width, int height, Config config) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    public static Bitmap createBitmap(Bitmap source, int x, int y, int width, int height) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    public static Bitmap createBitmap(Bitmap source, int x, int y, int width, int height, Matrix m, boolean filter) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    public static Bitmap createScaledBitmap(Bitmap src, int dstWidth, int dstHeight, boolean filter) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    public int getWidth() {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    public int getHeight() {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    public boolean compress(CompressFormat format, int quality, OutputStream stream) {
        throw new UnsupportedOperationException(UNSUPPORTED);
    }

    public void recycle() {
    }
}
