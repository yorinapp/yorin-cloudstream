// Yorin stand-in for the androidx.preference class of the same name: what Mihon extensions call to build their
// settings screen. Nothing is drawn: the extension host lists the preferences and sets their values.
package androidx.preference;

import android.content.Context;

public abstract class TwoStatePreference extends Preference {
    private Boolean checked;
    private CharSequence summaryOn;
    private CharSequence summaryOff;
    private boolean disableDependentsState;

    public TwoStatePreference(Context context) {
        super(context);
    }

    public boolean isChecked() {
        if (checked != null) return checked;
        Object def = getDefaultValue();
        return getPersistedBoolean(def instanceof Boolean && (Boolean) def);
    }

    public void setChecked(boolean checked) {
        this.checked = checked;
        persistBoolean(checked);
    }

    public CharSequence getSummaryOn() { return summaryOn; }
    public void setSummaryOn(CharSequence summary) { this.summaryOn = summary; }
    public CharSequence getSummaryOff() { return summaryOff; }
    public void setSummaryOff(CharSequence summary) { this.summaryOff = summary; }
    public boolean getDisableDependentsState() { return disableDependentsState; }
    public void setDisableDependentsState(boolean state) { this.disableDependentsState = state; }

    @Override
    public CharSequence getSummary() {
        boolean on = isChecked();
        if (on && summaryOn != null) return summaryOn;
        if (!on && summaryOff != null) return summaryOff;
        return super.getSummary();
    }
}
