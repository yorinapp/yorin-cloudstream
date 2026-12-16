// Yorin stand-in for the Android class of the same name: the fields extensions read.
package android.content.pm;

public class PackageInfo {
    public String packageName;
    public String versionName;
    public int versionCode;
    public long firstInstallTime;
    public long lastUpdateTime;

    public long getLongVersionCode() {
        return versionCode;
    }
}
