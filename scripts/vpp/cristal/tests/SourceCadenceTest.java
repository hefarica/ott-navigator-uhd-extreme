package com.hfrc.ottnavigator.uhdextreme.uhd.vpp;

/** Standalone Java 8 test. No Android or JUnit dependency. */
public final class SourceCadenceTest {
    private static void unknown(Float actual) {
        if (actual != null) throw new AssertionError("Unexpected fps " + actual);
    }

    private static void rate(double expected, Float actual) {
        if (actual == null || Math.abs(actual - expected) > .00001)
            throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    private static long pts(int i, double hz, int ticks) {
        return 9_000_000_123L + Math.round(Math.round(i * (double) ticks / hz) * 1_000_000.0 / ticks);
    }

    private static void stable(double hz, int ticks) {
        SourceCadence source = new SourceCadence();
        int window = (int) Math.round(3 * hz);
        for (int i = 0; i <= 4 * window; i++) {
            source.add(pts(i, hz, ticks));
            Float measured = source.resolve(-1);
            if (i < window) unknown(measured);
            else rate(hz, measured);
        }
        unknown(source.resolve(0)); // no new PTS in this telemetry window
        source.add(pts(4 * window + 1, hz, ticks));
        unknown(source.resolve(-1));
    }

    public static void main(String[] args) {
        for (double hz : new double[]{24000.0/1001, 24, 25, 30000.0/1001, 30,
                                      48000.0/1001, 48, 50, 60000.0/1001, 60})
            for (int ticks : new int[]{1000, 90000, 1000000}) stable(hz, ticks);

        SourceCadence source = new SourceCadence();
        for (float invalid : new float[]{-1, 0, Float.NaN, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY})
            unknown(source.resolve(invalid));
        rate(72.5, source.resolve(72.5f));
        source.reset();
        for (int i = 0; i <= 150; i++) source.add(i * 20000L);
        rate(50, source.resolve(Float.NaN));
        source.add(3020000);
        rate(59.94, source.resolve(59.94f)); // metadata wins
        source.add(3060000); // missing slot
        unknown(source.resolve(-1));
        for (int i = 1; i <= 200; i++) source.add(3060000 + i * 40000L);
        unknown(source.resolve(-1)); // a gap followed by every other frame
        source.reset();
        for (int i = 0; i <= 75; i++) source.add(i * 40000L);
        rate(25, source.resolve(0));

        for (long cut : new long[]{3000000, 2800000, 6000000, -1, Long.MIN_VALUE, Long.MAX_VALUE}) {
            source.reset();
            for (int i = 0; i <= 150; i++) source.add(i * 20000L);
            rate(50, source.resolve(-1));
            source.add(cut);
            unknown(source.resolve(-1));
        }
        source.reset();
        long now = 0;
        for (int i = 0; i < 500; i++) {
            source.add(now);
            now += i % 2 == 0 ? 20000 : 40000;
            unknown(source.resolve(0));
        }
        source.reset();
        for (int i = 0; i < 500; i++) source.add(pts(i, 59.97, 1000000));
        unknown(source.resolve(-1)); // do not round an intermediate rate to either nominal
        System.out.println("PASS SourceCadence: metadata, 30 clock/rate pairs, gaps, aliases, resets, mixed rates");
    }
}
