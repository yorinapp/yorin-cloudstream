// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
package android.os;

public class Build {
    public static final String MODEL = "Yorin Server";
    public static final String MANUFACTURER = "Yorin";
    public static final String BRAND = "Yorin";
    public static final String DEVICE = "yorin-server";

    public static class VERSION {
        /** Not a constant on Android either, so extensions read the field. */
        public static final int SDK_INT = Integer.getInteger("yorin.sdkInt", 34);
        public static final String RELEASE = "14";
    }
}
