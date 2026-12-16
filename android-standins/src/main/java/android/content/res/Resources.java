// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
// Extensions with requiresResources (layouts, drawables) need Android's resource system and are not supported.
package android.content.res;

public class Resources {
    private static final Resources SYSTEM = new Resources();
    private final android.util.DisplayMetrics displayMetrics = new android.util.DisplayMetrics();
    private final Configuration configuration = new Configuration();

    public static Resources getSystem() {
        return SYSTEM;
    }

    public android.util.DisplayMetrics getDisplayMetrics() {
        return displayMetrics;
    }

    public Configuration getConfiguration() {
        return configuration;
    }

    public String getString(int id) {
        throw new NotFoundException("Android resources are not available on Yorin Server (id " + id + ")");
    }

    public static class NotFoundException extends RuntimeException {
        public NotFoundException(String message) {
            super(message);
        }
    }
}
