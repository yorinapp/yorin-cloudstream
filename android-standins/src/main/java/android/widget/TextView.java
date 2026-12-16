// Yorin stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
package android.widget;

import android.content.Context;
import android.text.TextWatcher;
import android.view.View;

public class TextView extends View {
    private CharSequence text = "";
    private CharSequence error;
    private CharSequence hint;
    private int textColor = 0xFF000000;

    public TextView(Context context) {
        super(context);
    }

    public CharSequence getText() { return text; }
    public void setText(CharSequence text) { this.text = text; }
    public CharSequence getError() { return error; }
    public void setError(CharSequence error) { this.error = error; }
    public CharSequence getHint() { return hint; }
    public void setHint(CharSequence hint) { this.hint = hint; }
    public void setInputType(int type) { }
    public void setText(int resId) { throw new android.content.res.Resources.NotFoundException("Android resources are not available here (id " + resId + ")"); }
    public void setHorizontallyScrolling(boolean whether) { }
    public void setSingleLine(boolean singleLine) { }
    public void setMaxLines(int maxLines) { }
    public void setTextColor(int color) { textColor = color; }
    public int getCurrentTextColor() { return textColor; }
    public int getSelectionStart() { return text.length(); }
    public int getSelectionEnd() { return text.length(); }
    public void addTextChangedListener(TextWatcher watcher) { }
    public void removeTextChangedListener(TextWatcher watcher) { }
}
