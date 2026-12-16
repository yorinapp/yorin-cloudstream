// Yorin stand-in for the androidx.preference class of the same name: what Mihon extensions call to build their
// settings screen. Nothing is drawn: the extension host lists the preferences and sets their values.
package androidx.preference;

import android.content.Context;
import android.widget.EditText;

public class EditTextPreference extends DialogPreference {
    public interface OnBindEditTextListener {
        void onBindEditText(EditText editText);
    }

    private String text;
    private OnBindEditTextListener onBindEditTextListener;

    public EditTextPreference(Context context) {
        super(context);
    }

    public String getText() {
        if (text != null) return text;
        Object def = getDefaultValue();
        return getPersistedString(def == null ? null : def.toString());
    }

    public void setText(String text) {
        this.text = text;
        persistString(text);
    }

    public OnBindEditTextListener getOnBindEditTextListener() { return onBindEditTextListener; }
    public void setOnBindEditTextListener(OnBindEditTextListener listener) { this.onBindEditTextListener = listener; }
}
