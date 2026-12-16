// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
package android.os;

public final class Looper {
    private static final Looper MAIN = new Looper();

    private Looper() {
    }

    public static Looper getMainLooper() {
        return MAIN;
    }

    /** For the main looper: whether this is the thread Handler runs main-thread work on. */
    public boolean isCurrentThread() {
        return Handler.onMainThread();
    }

    public static Looper myLooper() {
        return MAIN;
    }
}
