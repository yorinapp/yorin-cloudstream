// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
package androidx.preference;

import android.content.Context;
import android.content.SharedPreferences;

public class PreferenceManager {
    public static SharedPreferences getDefaultSharedPreferences(Context context) {
        return context.getSharedPreferences(context.getPackageName() + "_preferences", Context.MODE_PRIVATE);
    }
}
