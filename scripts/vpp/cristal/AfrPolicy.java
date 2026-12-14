package com.hfrc.ottnavigator.uhdextreme.uhd.vpp;

/** Source clock for the existing live-mode selector. Never infer source fps from display Hz. */
final class AfrPolicy {
    private static final double[] RATES = {24000d/1001, 24, 25, 30000d/1001, 30,
        48000d/1001, 48, 50, 60000d/1001, 60};
    private final SourceCadence strict = new SourceCadence();
    private final int[] slots = new int[RATES.length];
    private long anchor = -1, previous = -1;
    private int possible, intervals, fresh;
    private float format, gapped, stable;
    private String reason = "WAIT";

    void reset() {
        strict.reset();
        previous = -1;
        fresh = 0;
        stable = format = gapped = 0;
        reason = "WAIT";
    }

    private void start(long pts) {
        previous = anchor = pts;
        intervals = 0;
        gapped = 0;
        possible = (1 << RATES.length) - 1;
        java.util.Arrays.fill(slots, 0);
    }

    void frame(long pts, float declared) {
        float rate = declared >= 12 && declared <= 120.1f ? declared : 0;
        if (rate != format || pts < 0 || pts <= previous || pts - previous > 150000) {
            reset();
            format = rate;
        }
        if (pts < 0) return;
        fresh++;
        strict.add(pts);
        if (previous < 0) { start(pts); return; }
        // For missing frames, fit integer multiples of the source period, never wall time.
        // Require >=80% slot coverage and a single unambiguous clock over three seconds.
        long delta = pts - previous, span = pts - anchor;
        previous = pts;
        intervals++;
        for (int bits = possible; bits != 0; bits &= bits - 1) {
            int i = Integer.numberOfTrailingZeros(bits);
            double hz = RATES[i];
            int count = (int)Math.round(delta * hz / 1e6);
            slots[i] += count;
            if (count < 1 || count > 4 || Math.abs(span - slots[i] * 1e6 / hz) > 1050)
                possible &= ~(1 << i);
        }
        if (possible == 0) { start(pts); return; }
        if (span >= 3000000) {
            int winner = -1;
            for (int bits = possible; bits != 0; bits &= bits - 1) {
                int i = Integer.numberOfTrailingZeros(bits);
                if (5L * intervals < 4L * slots[i]) continue;
                if (winner != -1) { winner = -1; break; }
                winner = i;
            }
            start(pts);
            if (winner >= 0) gapped = (float)RATES[winner];
        }
    }

    float resolve(boolean playing, int drops) {
        if (!playing || fresh == 0) { reset(); return 0; }
        fresh = 0;
        Float continuous = strict.resolve(-1);
        float inferred = continuous == null ? gapped : continuous;
        // A 50/60 fps source with alternate drops can masquerade as 25/30.
        // An older faster estimate is retained over gaps until an explicit reset.
        if (inferred < 31 && (drops != 0 || stable >= 1.5 * inferred)) inferred = 0;
        if (format > 0) {
            reason = "FORMAT";
            stable = format;
        } else if (inferred > 0) {
            stable = inferred;
            reason = "PTS";
        } else {
            reason = "WAIT";
            return 0;
        }
        return stable;
    }

    String origin() { return reason; }

    static String match(float fps, float hz) {
        if (!(fps >= 12 && fps <= 120.1f && hz >= 12 && hz <= 500)) return "UNKNOWN";
        int n = Math.round(hz / fps);
        if (n < 1 || n > 10) return "MISMATCH";
        double expected = n * (double)fps;
        if (Math.abs(hz - expected) < 0.005) return "EXACT";
        double ratio = hz / expected;
        if (Math.abs(ratio - 1.001) < 0.00005 || Math.abs(ratio - 1/1.001) < 0.00005)
            return "TWIN";
        return "MISMATCH";
    }
}
