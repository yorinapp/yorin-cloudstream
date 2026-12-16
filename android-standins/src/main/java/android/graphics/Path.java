// Yorin stand-in for the Android class of the same name. The host draws no images (no android.graphics on the
// iPhone runtime): it holds its values, so extensions can set it up, and drawing fails with a clear message.
package android.graphics;

public class Path {
    public Path() {
    }

    public void reset() {
    }

    public void moveTo(float x, float y) {
    }

    public void lineTo(float x, float y) {
    }

    public void quadTo(float x1, float y1, float x2, float y2) {
    }

    public void cubicTo(float x1, float y1, float x2, float y2, float x3, float y3) {
    }

    public void close() {
    }
}
