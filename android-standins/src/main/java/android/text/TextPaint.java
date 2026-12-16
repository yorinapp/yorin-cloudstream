// Yorin stand-in for the Android class of the same name. The host lays out no text (no android.graphics on the
// iPhone runtime): the class is here so extensions that mention it load, and drawing fails with a clear message.
package android.text;

import android.graphics.Paint;

public class TextPaint extends Paint {
    public TextPaint() {
        super();
    }

    public TextPaint(int flags) {
        super(flags);
    }
}
