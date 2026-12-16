// Yorin stand-in for the androidx.preference class of the same name: what Mihon extensions call to build their
// settings screen. Nothing is drawn: the extension host lists the preferences and sets their values.
package androidx.preference;

import android.content.Context;
import android.content.SharedPreferences;

public class Preference {
    public interface OnPreferenceChangeListener {
        boolean onPreferenceChange(Preference preference, Object newValue);
    }

    public interface OnPreferenceClickListener {
        boolean onPreferenceClick(Preference preference);
    }

    private final Context context;
    private String key;
    private CharSequence title;
    private CharSequence summary;
    private Object defaultValue;
    private boolean enabled = true;
    private boolean visible = true;
    private boolean persistent = true;
    private int order = Integer.MAX_VALUE;
    private OnPreferenceChangeListener changeListener;
    private OnPreferenceClickListener clickListener;
    private SharedPreferences sharedPreferences;

    public Preference(Context context) {
        this.context = context;
    }

    public Context getContext() { return context; }
    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }
    public boolean hasKey() { return key != null && !key.isEmpty(); }
    public CharSequence getTitle() { return title; }
    public void setTitle(CharSequence title) { this.title = title; }
    public void setTitle(int titleResId) { throw new UnsupportedOperationException("Android resources are not available"); }
    public CharSequence getSummary() { return summary; }
    public void setSummary(CharSequence summary) { this.summary = summary; }
    public void setSummary(int summaryResId) { throw new UnsupportedOperationException("Android resources are not available"); }
    public Object getDefaultValue() { return defaultValue; }
    public void setDefaultValue(Object defaultValue) { this.defaultValue = defaultValue; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean isVisible() { return visible; }
    public void setVisible(boolean visible) { this.visible = visible; }
    public boolean isPersistent() { return persistent; }
    public void setPersistent(boolean persistent) { this.persistent = persistent; }
    public int getOrder() { return order; }
    public void setOrder(int order) { this.order = order; }
    public void setIconSpaceReserved(boolean reserved) { }
    public void setSingleLineTitle(boolean singleLine) { }
    public void setDependency(String key) { }
    public void setShouldDisableView(boolean disable) { }
    public OnPreferenceChangeListener getOnPreferenceChangeListener() { return changeListener; }
    public void setOnPreferenceChangeListener(OnPreferenceChangeListener listener) { this.changeListener = listener; }
    public OnPreferenceClickListener getOnPreferenceClickListener() { return clickListener; }
    public void setOnPreferenceClickListener(OnPreferenceClickListener listener) { this.clickListener = listener; }

    public SharedPreferences getSharedPreferences() { return sharedPreferences; }

    /** Yorin: set when the preference is added to a screen. */
    void attach(SharedPreferences preferences) {
        this.sharedPreferences = preferences;
    }

    public boolean callChangeListener(Object newValue) {
        return changeListener == null || changeListener.onPreferenceChange(this, newValue);
    }

    protected boolean shouldPersist() {
        return sharedPreferences != null && persistent && hasKey();
    }

    protected String getPersistedString(String defaultReturnValue) {
        return shouldPersist() ? sharedPreferences.getString(key, defaultReturnValue) : defaultReturnValue;
    }

    protected boolean persistString(String value) {
        if (!shouldPersist()) return false;
        sharedPreferences.edit().putString(key, value).apply();
        return true;
    }

    protected boolean getPersistedBoolean(boolean defaultReturnValue) {
        return shouldPersist() ? sharedPreferences.getBoolean(key, defaultReturnValue) : defaultReturnValue;
    }

    protected boolean persistBoolean(boolean value) {
        if (!shouldPersist()) return false;
        sharedPreferences.edit().putBoolean(key, value).apply();
        return true;
    }

    protected java.util.Set<String> getPersistedStringSet(java.util.Set<String> defaultReturnValue) {
        return shouldPersist() ? sharedPreferences.getStringSet(key, defaultReturnValue) : defaultReturnValue;
    }

    protected boolean persistStringSet(java.util.Set<String> values) {
        if (!shouldPersist()) return false;
        sharedPreferences.edit().putStringSet(key, values).apply();
        return true;
    }

    @Override
    public String toString() {
        return getClass().getSimpleName() + "(" + key + ")";
    }
}
