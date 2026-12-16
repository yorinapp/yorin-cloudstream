// Yorin Server stand-in for the Android class of the same name: only what CloudStream and Mihon extensions call.
package android.util;

public final class Log {
    public static final int VERBOSE = 2, DEBUG = 3, INFO = 4, WARN = 5, ERROR = 6, ASSERT = 7;

    /** Messages below this level are dropped. */
    public static volatile int level = Integer.getInteger("yorin.logLevel", INFO);

    private Log() {
    }

    private static int print(int priority, String tag, String msg, Throwable tr) {
        if (priority < level) return 0;
        int i = Math.max(0, Math.min(7, priority));
        String p = "??VDIWEA".substring(i, i + 1);
        StringBuilder line = new StringBuilder(p).append('/').append(tag).append(": ").append(msg);
        if (tr != null) line.append('\n').append(getStackTraceString(tr));
        System.err.println(line);
        return line.length();
    }

    public static int v(String tag, String msg) { return print(VERBOSE, tag, msg, null); }
    public static int v(String tag, String msg, Throwable tr) { return print(VERBOSE, tag, msg, tr); }
    public static int d(String tag, String msg) { return print(DEBUG, tag, msg, null); }
    public static int d(String tag, String msg, Throwable tr) { return print(DEBUG, tag, msg, tr); }
    public static int i(String tag, String msg) { return print(INFO, tag, msg, null); }
    public static int i(String tag, String msg, Throwable tr) { return print(INFO, tag, msg, tr); }
    public static int w(String tag, String msg) { return print(WARN, tag, msg, null); }
    public static int w(String tag, String msg, Throwable tr) { return print(WARN, tag, msg, tr); }
    public static int w(String tag, Throwable tr) { return print(WARN, tag, "", tr); }
    public static int e(String tag, String msg) { return print(ERROR, tag, msg, null); }
    public static int e(String tag, String msg, Throwable tr) { return print(ERROR, tag, msg, tr); }
    public static int wtf(String tag, String msg) { return print(ASSERT, tag, msg, null); }
    public static int println(int priority, String tag, String msg) { return print(priority, tag, msg, null); }
    public static boolean isLoggable(String tag, int priority) { return priority >= level; }

    public static String getStackTraceString(Throwable tr) {
        if (tr == null) return "";
        java.io.StringWriter sw = new java.io.StringWriter();
        tr.printStackTrace(new java.io.PrintWriter(sw));
        return sw.toString();
    }
}
