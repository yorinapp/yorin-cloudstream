// Yorin stand-in for the androidx.preference class of the same name: what Mihon extensions call to build their
// settings screen. Nothing is drawn: the extension host lists the preferences and sets their values.
package androidx.preference;

import android.content.Context;

public abstract class DialogPreference extends Preference {
    private CharSequence dialogTitle;
    private CharSequence dialogMessage;
    private CharSequence positiveButtonText;
    private CharSequence negativeButtonText;

    public DialogPreference(Context context) {
        super(context);
    }

    public CharSequence getDialogTitle() { return dialogTitle; }
    public void setDialogTitle(CharSequence title) { this.dialogTitle = title; }
    public CharSequence getDialogMessage() { return dialogMessage; }
    public void setDialogMessage(CharSequence message) { this.dialogMessage = message; }
    public CharSequence getPositiveButtonText() { return positiveButtonText; }
    public void setPositiveButtonText(CharSequence text) { this.positiveButtonText = text; }
    public CharSequence getNegativeButtonText() { return negativeButtonText; }
    public void setNegativeButtonText(CharSequence text) { this.negativeButtonText = text; }
}
