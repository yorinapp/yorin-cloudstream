// Yorin stand-in for the androidx.preference class of the same name: what Mihon extensions call to build their
// settings screen. Nothing is drawn: the extension host lists the preferences and sets their values.
package androidx.preference;

import android.content.Context;

public class ListPreference extends DialogPreference {
    private CharSequence[] entries = new CharSequence[0];
    private CharSequence[] entryValues = new CharSequence[0];
    private String value;

    public ListPreference(Context context) {
        super(context);
    }

    public CharSequence[] getEntries() { return entries; }
    public void setEntries(CharSequence[] entries) { this.entries = entries; }
    public CharSequence[] getEntryValues() { return entryValues; }
    public void setEntryValues(CharSequence[] entryValues) { this.entryValues = entryValues; }

    public String getValue() {
        if (value != null) return value;
        Object def = getDefaultValue();
        return getPersistedString(def == null ? null : def.toString());
    }

    public void setValue(String value) {
        this.value = value;
        persistString(value);
    }

    public void setValueIndex(int index) {
        setValue(entryValues[index].toString());
    }

    public int findIndexOfValue(String value) {
        if (value == null) return -1;
        for (int i = entryValues.length - 1; i >= 0; i--) {
            if (entryValues[i].toString().equals(value)) return i;
        }
        return -1;
    }

    public CharSequence getEntry() {
        int index = findIndexOfValue(getValue());
        return index >= 0 && index < entries.length ? entries[index] : null;
    }

    @Override
    public CharSequence getSummary() {
        CharSequence summary = super.getSummary();
        if (summary == null) return null;
        CharSequence entry = getEntry();
        return summary.toString().replace("%s", entry == null ? "" : entry);
    }
}
