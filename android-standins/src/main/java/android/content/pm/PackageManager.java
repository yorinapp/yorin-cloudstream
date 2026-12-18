// Yorin Server stand-in for the Android class of the same name: only what CloudStream extensions call (the app's own
// version, whether this is a TV). There is no other app to ask about.
package android.content.pm;

public class PackageManager {
    public static final String FEATURE_LEANBACK = "android.software.leanback";
    public static final String FEATURE_TELEVISION = "android.hardware.type.television";

    public static class NameNotFoundException extends Exception {
        public NameNotFoundException(String name) {
            super(name);
        }
    }

    private final String ownPackage;

    public PackageManager(String ownPackage) {
        this.ownPackage = ownPackage;
    }

    public PackageInfo getPackageInfo(String packageName, int flags) throws NameNotFoundException {
        if (!ownPackage.equals(packageName)) throw new NameNotFoundException(packageName);
        PackageInfo info = new PackageInfo();
        info.packageName = packageName;
        info.versionName = "4.5.0";
        info.versionCode = 1;
        return info;
    }

    public boolean hasSystemFeature(String name) {
        return false;
    }
}
