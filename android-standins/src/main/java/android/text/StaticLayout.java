// Yorin stand-in for the Android class of the same name. The host lays out no text (no android.graphics on the
// iPhone runtime): the class is here so extensions that mention it load, and drawing fails with a clear message.
package android.text;

public class StaticLayout extends Layout {
    public static final class Builder {
        private Builder() {
        }

        public static Builder obtain(CharSequence source, int start, int end, TextPaint paint, int width) {
            throw new UnsupportedOperationException("Text cannot be laid out here (android.graphics is not available in the Yorin extension host)");
        }
    }

    public StaticLayout(CharSequence source, TextPaint paint, int width, Layout.Alignment align, float spacingmult, float spacingadd, boolean includepad) {
        super();
    }
}
