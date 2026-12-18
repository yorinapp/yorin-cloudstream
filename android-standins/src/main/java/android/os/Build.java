// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
package android.os;

public class Build {
    public static final String MODEL = "Yorin Server";
    public static final String MANUFACTURER = "Yorin";
    public static final String BRAND = "Yorin";
    public static final String DEVICE = "yorin-server";
    public static final String PRODUCT = "yorin-server";
    public static final String HARDWARE = "yorin";
    public static final String BOARD = "yorin";
    public static final String ID = "YORIN";
    public static final String HOST = "yorin";
    public static final String TAGS = "release-keys";
    public static final String TYPE = "user";
    public static final String USER = "yorin";
    public static final String FINGERPRINT = "Yorin/yorin-server/yorin-server:14/YORIN/1:user/release-keys";
    public static final String[] SUPPORTED_ABIS = {"arm64-v8a"};

    public static class VERSION {
        /** Not a constant on Android either, so extensions read the field. */
        public static final int SDK_INT = Integer.getInteger("yorin.sdkInt", 34);
        public static final String RELEASE = "14";
        public static final String INCREMENTAL = "1";
        public static final String CODENAME = "REL";
    }
}
