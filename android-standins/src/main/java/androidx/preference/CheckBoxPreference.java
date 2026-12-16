// Yorin stand-in for the androidx.preference class of the same name: what Mihon extensions call to build their
// settings screen. Nothing is drawn: the extension host lists the preferences and sets their values.
package androidx.preference;

import android.content.Context;

public class CheckBoxPreference extends TwoStatePreference {
    public CheckBoxPreference(Context context) {
        super(context);
    }
}
