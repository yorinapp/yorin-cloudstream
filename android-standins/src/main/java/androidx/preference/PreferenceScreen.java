// Yorin stand-in for the androidx.preference class of the same name: what Mihon extensions call to build their
// settings screen. Nothing is drawn: the extension host lists the preferences and sets their values.
package androidx.preference;

import android.content.Context;
import android.content.SharedPreferences;

public final class PreferenceScreen extends PreferenceGroup {
    /** Yorin: a screen whose preferences read and write [preferences], as the app's PreferenceManager sets up. */
    public PreferenceScreen(Context context, SharedPreferences preferences) {
        super(context);
        attach(preferences);
    }
}
