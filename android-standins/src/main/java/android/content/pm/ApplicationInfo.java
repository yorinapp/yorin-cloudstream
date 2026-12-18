// Yorin Server stand-in for the Android class of the same name: only what CloudStream extensions read.
package android.content.pm;

public class ApplicationInfo {
    public static final int FLAG_DEBUGGABLE = 1 << 1;

    public String packageName;
    public String dataDir;
    public String nativeLibraryDir;
    public String sourceDir;
    public int flags;
    public int targetSdkVersion = 35;
    public int minSdkVersion = 23;
}
