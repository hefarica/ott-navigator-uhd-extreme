package com.hfrc.ottnavigator.uhdextreme.uhd.vpp;

/**
 * A single decoded stream. Feed one media PTS per drawn frame on the GL thread.
 * Resolve once per telemetry window. Reset when replacing the source or decoder.
 * No display, callback, or elapsed-time measurement enters the rate estimate.
 */
final class SourceCadence {
    private static final double[] HZ = {
        24000.0 / 1001, 24, 25, 30000.0 / 1001, 30, 48000.0 / 1001, 48, 50, 60000.0 / 1001, 60
    };
    private static final int ALL = (1 << HZ.length) - 1;
    private final double[] low = new double[HZ.length];
    private final double[] high = new double[HZ.length];
    private long anchor, previous = -1;
    private int possible, intervals;
    private double fastest;
    private boolean millisecondGrid, fresh;
    private Float inferred;

    private void start(long ptsUs) {
        previous = anchor = ptsUs;
        intervals = 0;
        possible = ALL;
        millisecondGrid = true;
        inferred = null;
        fresh = ptsUs >= 0;
    }

    synchronized void reset() {
        start(-1);
        fastest = 0;
    }

    synchronized void add(long ptsUs) {
        if (ptsUs < 0 || previous < 0 || ptsUs <= previous || ptsUs - previous > 43000) {
            start(ptsUs < 0 ? -1 : ptsUs);
            return;
        }
        previous = ptsUs;
        long span = ptsUs - anchor;
        ++intervals;
        // A 1 ms timebase can quantize adjacent intervals differently. Otherwise
        // allow 250 us peak-to-peak phase error, including 90 kHz clock rounding.
        millisecondGrid &= span % 1000 == 0;
        for (int bits = possible; bits != 0; bits &= bits - 1) {
            int i = Integer.numberOfTrailingZeros(bits);
            double error = span - intervals * 1_000_000.0 / HZ[i];
            if (intervals == 1) low[i] = high[i] = 0;
            low[i] = Math.min(low[i], error);
            high[i] = Math.max(high[i], error);
            if (high[i] - low[i] > (millisecondGrid ? 1001 : 250)) possible &= ~(1 << i);
        }
        if (possible == 0) {
            start(ptsUs); // A dropped slot, discontinuity or rate change breaks the entire run.
            return;
        }
        double rate = HZ[Integer.numberOfTrailingZeros(possible)];
        // Retain evidence of a faster stream across gaps, until an explicit reset.
        // Uniform decimation from the very first PTS is indistinguishable from
        // native half-rate, so the caller must also gate on decoder drop counters.
        if (intervals == 3) fastest = Math.max(fastest, rate);
        // Over three seconds integer and NTSC candidates diverge by ~3000 us.
        // Re-anchor only the surviving candidate to bound cumulative rounding.
        if (intervals >= Math.round(3 * rate) && (possible & (possible - 1)) == 0) {
            if (inferred == null) inferred = (float) rate;
            anchor = ptsUs;
            intervals = 0;
            millisecondGrid = true;
        }
        fresh = true;
    }

    synchronized Float resolve(float declared) {
        if (!fresh) start(-1);
        fresh = false;
        if (declared > 0 && declared < Float.POSITIVE_INFINITY) {
            fastest = Math.max(fastest, declared);
            return declared;
        }
        return inferred != null && fastest < 1.5 * inferred ? inferred : null;
    }
}
