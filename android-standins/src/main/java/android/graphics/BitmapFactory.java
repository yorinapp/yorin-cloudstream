// Yorin stand-in for the Android class of the same name. The host draws no images (no android.graphics on the
// iPhone runtime): the class is here so extensions that mention it load, and drawing fails with a clear message.
package android.graphics;

import java.io.InputStream;

public final class BitmapFactory {
    public static class Options {
        public boolean inJustDecodeBounds;
        public int inSampleSize;
        public Bitmap.Config inPreferredConfig = Bitmap.Config.ARGB_8888;
        public boolean inMutable;
        public int outWidth;
        public int outHeight;
        public String outMimeType;
    }

    public static Bitmap decodeStream(InputStream is) {
        throw new UnsupportedOperationException(Bitmap.UNSUPPORTED);
    }

    public static Bitmap decodeStream(InputStream is, Rect outPadding, Options opts) {
        throw new UnsupportedOperationException(Bitmap.UNSUPPORTED);
    }

    public static Bitmap decodeByteArray(byte[] data, int offset, int length) {
        throw new UnsupportedOperationException(Bitmap.UNSUPPORTED);
    }

    public static Bitmap decodeByteArray(byte[] data, int offset, int length, Options opts) {
        throw new UnsupportedOperationException(Bitmap.UNSUPPORTED);
    }
}
