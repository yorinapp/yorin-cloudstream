// Yorin stand-in for the Android class of the same name. The host lays out no text (no android.graphics on the
// iPhone runtime): the class is here so extensions that mention it load, and drawing fails with a clear message.
package android.text;

public abstract class Layout {
    public enum Alignment { ALIGN_NORMAL, ALIGN_OPPOSITE, ALIGN_CENTER }

    protected Layout() {
        throw new UnsupportedOperationException("Text cannot be laid out here (android.graphics is not available in the Yorin extension host)");
    }
}
