// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
// Toasts go to the log.
package android.widget;

import android.content.Context;

public class Toast {
    public static final int LENGTH_SHORT = 0;
    public static final int LENGTH_LONG = 1;

    private final CharSequence text;

    private Toast(CharSequence text) {
        this.text = text;
    }

    public static Toast makeText(Context context, CharSequence text, int duration) {
        return new Toast(text);
    }

    public static Toast makeText(Context context, int resId, int duration) {
        return new Toast("#" + resId);
    }

    public void show() {
        android.util.Log.i("Toast", String.valueOf(text));
    }
}
