package com.hfrc.ottnavigator.lab;

import org.json.JSONObject;

/**
 * LAB4 decisions only. Positive drift means audio leads the displayed frame.
 * A positive correction delays audio. No Media3 setters are assumed available.
 * AudioSync checks clock provenance, eligibility and supported output routes.
 */
public final class AvSyncGuard {

    public static final class Policy {
        public final long deadbandUs, softLimitUs, hardUs, hardHoldMs, cooldownMs, starveMs, minChangeGapMs;
        public final double maxSpeed, step, alpha;
        public final int stableFrames;

        public Policy(long deadbandUs, long softLimitUs, long hardUs, long hardHoldMs, long cooldownMs, long starveMs,
                      double maxSpeed, double step, double alpha, int stableFrames, long minChangeGapMs) {
            this.deadbandUs = deadbandUs; this.softLimitUs = softLimitUs; this.hardUs = hardUs; this.hardHoldMs = hardHoldMs;
            this.cooldownMs = cooldownMs; this.starveMs = starveMs; this.maxSpeed = maxSpeed; this.step = step; this.alpha = alpha;
            this.stableFrames = stableFrames; this.minChangeGapMs = minChangeGapMs;
        }

        public static final Policy DEFAULT = new Policy(15000, 120000, 400000, 2000, 5000, 1000, 1.03, 0.01, 0.10, 30, 500);

        /** Lee `_meta.apk_policy.playback.av_sync` (ms en el JSON -> us). Campos ausentes = DEFAULT. */
        public static Policy fromJson(JSONObject av) {
            if (av == null) return DEFAULT;
            return new Policy(ms(av, "deadband_ms", 15) * 1000L, ms(av, "soft_limit_ms", 120) * 1000L, ms(av, "hard_ms", 400) * 1000L,
                    ms(av, "hard_hold_ms", 2000), ms(av, "cooldown_ms", 5000), ms(av, "starve_guard_ms", 1000),
                    Math.min(1.05, Math.max(1.0, av.optDouble("max_audio_speed", 1.03))), Math.min(0.02, Math.max(0.001, av.optDouble("step", 0.01))),
                    Math.min(0.5, Math.max(0.01, av.optDouble("alpha", 0.10))), Math.max(1, av.optInt("stable_frames_before_change", 30)),
                    ms(av, "min_change_gap_ms", 500));
        }
        private static long ms(JSONObject o, String k, long d) { long value = o.optLong(k, d); return value > Long.MAX_VALUE / 1000L || value < 0 ? -1L : value; }
    }

    public static final class Decision {
        public final double audioSpeed; public final long audioOffsetUs; public final boolean hardResync; public final long driftEmaUs; public final String reason;
        Decision(double s, long o, boolean h, long e, String r) { audioSpeed = s; audioOffsetUs = o; hardResync = h; driftEmaUs = e; reason = r; }
        @Override public String toString() { return String.format("speed=%.3f offsetUs=%d hard=%b ema=%d %s", audioSpeed, audioOffsetUs, hardResync, driftEmaUs, reason); }
    }

    private final Policy p;
    private double emaUs = 0; private int samples = 0, stable = 0; private int sign = 0;
    private long lastHardMs = Long.MIN_VALUE / 4, softSinceMs = -1, lastChangeMs = Long.MIN_VALUE / 2;
    private double speed = 1.0; private long deferred = 0, hardCount = 0;

    public AvSyncGuard(Policy policy) { p = policy == null ? Policy.DEFAULT : policy; }

    /** Audio en bitstream passthrough (AC3/EAC3/DTS/TrueHD/bitstream) no admite speed: sólo offset. */
    public Decision onSample(long videoUs, long audioUs, long bufferedMs, long nowMs, boolean passthrough) {
        if (bufferedMs < p.starveMs) {
            deferred++;
            reset();
            return new Decision(1.0, 0, false, 0, "resync aplazado por reserva");
        }
        long d = audioUs - videoUs;
        emaUs = samples == 0 ? d : emaUs + p.alpha * (d - emaUs); samples++;
        long abs = Math.round(Math.abs(emaUs));
        int s = (int) Math.signum(Math.round(emaUs / 1000.0));
        if (s != 0 && s != sign) { sign = s; stable = 0; softSinceMs = -1; } else if (s != 0) stable++;

        boolean tooBig = abs > p.hardUs;
        if (abs > p.softLimitUs) { if (softSinceMs < 0) softSinceMs = nowMs; } else softSinceMs = -1;
        boolean held = softSinceMs >= 0 && nowMs - softSinceMs >= p.hardHoldMs;
        if ((tooBig || held) && nowMs - lastHardMs >= p.cooldownMs) {
            long off = Math.round(emaUs); lastHardMs = nowMs; hardCount++; reset();
            return new Decision(1.0, off, true, 0, tooBig ? "deriva súbita > hard: resync por offset" : "deriva sostenida > soft: resync por offset");
        }
        if (tooBig || held) { speed = 1.0; return new Decision(1.0, 0, false, Math.round(emaUs), "resync pendiente: cooldown"); }

        if (abs <= p.deadbandUs) { stable = 0; if (speed != 1.0 && nowMs - lastChangeMs >= p.minChangeGapMs) { speed = 1.0; lastChangeMs = nowMs; } return new Decision(speed, 0, false, Math.round(emaUs), "en deadband"); }
        if (passthrough) { speed = 1.0; return new Decision(1.0, 0, false, Math.round(emaUs), "passthrough: sin speed"); }

        double want = -emaUs * 1e-6; // audio adelantado (ema>0) -> ralentizar audio (<1)
        want = Math.max(-(p.maxSpeed - 1.0), Math.min(p.maxSpeed - 1.0, want));
        double q = Math.round(want / p.step) * p.step; if (q == 0) q = (emaUs > 0 ? -p.step : p.step);
        double target = Math.max(2.0 - p.maxSpeed, Math.min(p.maxSpeed, 1.0 + q));
        if (stable < p.stableFrames) return new Decision(speed, 0, false, Math.round(emaUs), "esperando estabilidad (" + stable + "/" + p.stableFrames + ")");
        if (Math.abs(target - speed) < 1e-9) return new Decision(speed, 0, false, Math.round(emaUs), "corrección activa");
        if (nowMs - lastChangeMs < p.minChangeGapMs) return new Decision(speed, 0, false, Math.round(emaUs), "gap mínimo entre cambios");
        speed = target; lastChangeMs = nowMs;
        return new Decision(speed, 0, false, Math.round(emaUs), "corrección gradual");
    }

    public double speed() { return speed; }
    public long hardResyncs() { return hardCount; }
    public long deferredWhileStarved() { return deferred; }
    public void reset() { emaUs = 0; samples = 0; stable = 0; sign = 0; softSinceMs = -1; speed = 1.0; }
}
