// Yorin stand-in for the Android class of the same name. The host draws no images (no android.graphics on the
// iPhone runtime): the class is here so extensions that mention it load, and drawing fails with a clear message.
package android.graphics.drawable;

public abstract class Drawable {
    private final android.graphics.Rect bounds = new android.graphics.Rect();

    public final android.graphics.Rect getBounds() { return bounds; }
    public void setBounds(int left, int top, int right, int bottom) { bounds.set(left, top, right, bottom); }
    public void setBounds(android.graphics.Rect bounds) { this.bounds.set(bounds.left, bounds.top, bounds.right, bounds.bottom); }
    public void invalidateSelf() { }
    public int getIntrinsicWidth() { return -1; }
    public int getIntrinsicHeight() { return -1; }
}
