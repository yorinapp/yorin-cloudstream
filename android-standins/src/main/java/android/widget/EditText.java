// Yorin stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
package android.widget;

import android.content.Context;

public class EditText extends TextView {
    public EditText(Context context) {
        super(context);
    }

    public void setSelection(int index) { }
    public void setSelection(int start, int stop) { }
    public void selectAll() { }
}
