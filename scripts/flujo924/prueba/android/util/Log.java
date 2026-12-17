package android.util;

/** Host-JVM test classpath only. No sensitive Android log text escapes the test. */
public final class Log {
    private Log() {}
    public static int i(String tag, String text) { return 0; }
    public static int d(String tag, String text) { return 0; }
    public static int v(String tag, String text) { return 0; }
    public static int w(String tag, String text) { return 0; }
    public static int e(String tag, String text) { return 0; }
    public static int w(String tag, String text, Throwable error) { return 0; }
    public static int e(String tag, String text, Throwable error) { return 0; }
    public static boolean isLoggable(String tag, int level) { return false; }
}
