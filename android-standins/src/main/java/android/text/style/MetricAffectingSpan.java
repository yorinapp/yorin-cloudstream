// Yorin stand-in for the Android class of the same name: spans are kept, never drawn.
package android.text.style;

import android.text.TextPaint;

public abstract class MetricAffectingSpan {
    public abstract void updateMeasureState(TextPaint textPaint);

    public void updateDrawState(TextPaint textPaint) {
    }
}
