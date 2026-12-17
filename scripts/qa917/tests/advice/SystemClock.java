package android.os;
public final class SystemClock {
    public static volatile long now = 5000L;
    public static long elapsedRealtime() { return now; }
}
