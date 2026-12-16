// Yorin stand-in for the Android class of the same name. The extension host shows no Android UI: the class is here so
// extensions that build a dialog or a view link (R8 merges such code into classes that run anyway), and showing one
// fails with a clear message.
package android.content.res;

import android.os.LocaleList;
import java.util.Locale;

public class Configuration {
    public static final int ORIENTATION_PORTRAIT = 1;
    public static final int ORIENTATION_LANDSCAPE = 2;
    public static final int UI_MODE_NIGHT_MASK = 0x30;
    public static final int UI_MODE_NIGHT_NO = 0x10;
    public static final int UI_MODE_NIGHT_YES = 0x20;

    public Locale locale = Locale.getDefault();
    public int orientation = ORIENTATION_PORTRAIT;
    public int uiMode = UI_MODE_NIGHT_NO;
    public int screenWidthDp = 411;
    public int screenHeightDp = 914;
    public int densityDpi = 420;
    public float fontScale = 1f;

    public LocaleList getLocales() {
        return new LocaleList(locale);
    }
}
