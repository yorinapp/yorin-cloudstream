// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
package android.content;

import android.content.res.Resources;
import java.io.File;

public abstract class Context {
    public static final int MODE_PRIVATE = 0;
    public static final String ACTIVITY_SERVICE = "activity";

    public abstract SharedPreferences getSharedPreferences(String name, int mode);

    public abstract File getFilesDir();

    public abstract File getCacheDir();

    public abstract Context getApplicationContext();

    public abstract Resources getResources();

    public ClassLoader getClassLoader() {
        return getClass().getClassLoader();
    }

    public String getPackageName() {
        return "app.yorin.server";
    }

    public File getDataDir() {
        return getFilesDir().getParentFile();
    }

    public File getExternalCacheDir() {
        return getCacheDir();
    }

    public final String getString(int resId) {
        return getResources().getString(resId);
    }

    /** There are no activities in the extension host. */
    public void startActivity(Intent intent) {
        throw new ActivityNotFoundException("The Yorin extension host has no activities (" + intent.getAction() + ")");
    }

    public File getCodeCacheDir() {
        return getCacheDir();
    }

    public Object getSystemService(String name) {
        return ACTIVITY_SERVICE.equals(name) ? new android.app.ActivityManager() : null;
    }

    public android.content.pm.PackageManager getPackageManager() {
        return new android.content.pm.PackageManager(getPackageName());
    }

    public android.content.pm.ApplicationInfo getApplicationInfo() {
        android.content.pm.ApplicationInfo info = new android.content.pm.ApplicationInfo();
        info.packageName = getPackageName();
        File data = getDataDir();
        info.dataDir = data == null ? null : data.getPath();
        return info;
    }
}
