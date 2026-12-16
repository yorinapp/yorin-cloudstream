// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
package android.content;

import android.content.res.Resources;
import java.io.File;

public class ContextWrapper extends Context {
    private Context base;

    public ContextWrapper(Context base) {
        this.base = base;
    }

    protected void attachBaseContext(Context base) {
        if (this.base != null) throw new IllegalStateException("Base context already set");
        this.base = base;
    }

    public Context getBaseContext() {
        return base;
    }

    @Override public SharedPreferences getSharedPreferences(String name, int mode) { return base.getSharedPreferences(name, mode); }
    @Override public File getFilesDir() { return base.getFilesDir(); }
    @Override public File getCacheDir() { return base.getCacheDir(); }
    @Override public Context getApplicationContext() { return base.getApplicationContext(); }
    @Override public Resources getResources() { return base.getResources(); }
    @Override public String getPackageName() { return base.getPackageName(); }
}
