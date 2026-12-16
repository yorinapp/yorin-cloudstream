// Yorin stand-in for the androidx.preference class of the same name: what Mihon extensions call to build their
// settings screen. Nothing is drawn: the extension host lists the preferences and sets their values.
package androidx.preference;

import android.content.Context;
import java.util.ArrayList;
import java.util.List;

public abstract class PreferenceGroup extends Preference {
    private final List<Preference> preferences = new ArrayList<>();

    public PreferenceGroup(Context context) {
        super(context);
    }

    public boolean addPreference(Preference preference) {
        preferences.add(preference);
        preference.attach(getSharedPreferences());
        return true;
    }

    public boolean removePreference(Preference preference) {
        return preferences.remove(preference);
    }

    public void removeAll() {
        preferences.clear();
    }

    public int getPreferenceCount() {
        return preferences.size();
    }

    public Preference getPreference(int index) {
        return preferences.get(index);
    }

    @SuppressWarnings("unchecked")
    public <T extends Preference> T findPreference(CharSequence key) {
        for (Preference p : preferences) {
            if (key.toString().equals(p.getKey())) return (T) p;
            if (p instanceof PreferenceGroup) {
                Preference found = ((PreferenceGroup) p).findPreference(key);
                if (found != null) return (T) found;
            }
        }
        return null;
    }

    @Override
    void attach(android.content.SharedPreferences sharedPreferences) {
        super.attach(sharedPreferences);
        for (Preference p : preferences) p.attach(sharedPreferences);
    }
}
