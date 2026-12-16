// Yorin stand-in for the androidx.preference class of the same name: what Mihon extensions call to build their
// settings screen. Nothing is drawn: the extension host lists the preferences and sets their values.
package androidx.preference;

import android.content.Context;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public class MultiSelectListPreference extends DialogPreference {
    private CharSequence[] entries = new CharSequence[0];
    private CharSequence[] entryValues = new CharSequence[0];
    private Set<String> values;

    public MultiSelectListPreference(Context context) {
        super(context);
    }

    public CharSequence[] getEntries() { return entries; }
    public void setEntries(CharSequence[] entries) { this.entries = entries; }
    public CharSequence[] getEntryValues() { return entryValues; }
    public void setEntryValues(CharSequence[] entryValues) { this.entryValues = entryValues; }

    @SuppressWarnings("unchecked")
    public Set<String> getValues() {
        if (values != null) return values;
        Object def = getDefaultValue();
        Set<String> fallback = def instanceof Set ? (Set<String>) def : Collections.<String>emptySet();
        Set<String> persisted = getPersistedStringSet(fallback);
        return persisted == null ? Collections.<String>emptySet() : persisted;
    }

    public void setValues(Set<String> values) {
        this.values = new LinkedHashSet<>(values);
        persistStringSet(this.values);
    }

    public int findIndexOfValue(String value) {
        if (value == null) return -1;
        for (int i = entryValues.length - 1; i >= 0; i--) {
            if (entryValues[i].toString().equals(value)) return i;
        }
        return -1;
    }
}
