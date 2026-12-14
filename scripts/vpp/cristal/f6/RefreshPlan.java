package com.hfrc.ottnavigator.uhdextreme.uhd.vpp;

/**
 * One channel and one external output per instance. A session may request a mode once.
 * A screen is never a source clock. Times passed by the host use elapsedRealtime().
 */
public final class RefreshPlan {
    public enum Policy { OFF, EXACT, MULTIPLE, SCALE, FIXED }

    public static final class Mode {
        public final int id, width, height;
        public final float hz;
        public final boolean seamless;

        public Mode(int id, int width, int height, float hz, boolean seamless) {
            this.id = id;
            this.width = width;
            this.height = height;
            this.hz = hz;
            this.seamless = seamless;
        }

        boolean valid() {
            return id > 0 && width > 0 && height > 0 && hz >= 12 && hz <= 500;
        }

        // Display IDs can change after reconnect. Saved choices use geometry and rate.
        boolean matches(Mode other) {
            return other != null && width == other.width && height == other.height
                    && Math.abs(hz - other.hz) < .005f;
        }
    }

    public static final class Options {
        public final Policy policy;
        public final boolean allowTwins;
        public final int width, height;
        public final Mode fixed;
        private final Mode[] excluded;

        /** Zero dimensions keep the current resolution unless SCALE is explicitly selected. */
        public Options(Policy policy, boolean allowTwins, int width, int height,
                       Mode fixed, Mode... excluded) {
            if (policy == null || width < 0 || height < 0 || (width == 0) != (height == 0)
                    || (policy == Policy.FIXED) != (fixed != null)
                    || (fixed != null && (width != 0 || !fixed.valid()))
                    || (policy == Policy.OFF && width != 0))
                throw new IllegalArgumentException("invalid refresh options");
            this.policy = policy;
            this.allowTwins = allowTwins;
            this.width = width;
            this.height = height;
            this.fixed = fixed;
            this.excluded = excluded.clone();
            for (Mode m : this.excluded)
                if (m == null || !m.valid()) throw new IllegalArgumentException("invalid exclusion");
        }

        public static Options defaults() { return new Options(Policy.OFF, true, 0, 0, null); }
        public static boolean legacyEnabled(Object value) {
            // SettingsStore persists a STRING. The declared 9.5.6 default is enabled.
            if (value instanceof String) {
                String text = ((String) value).trim();
                if ("false".equalsIgnoreCase(text)) return false;
                if ("true".equalsIgnoreCase(text)) return true;
            }
            return Boolean.parseBoolean(RefreshCatalog.DEFAULTS[0]);
        }

        public static Options exact() { return new Options(Policy.EXACT, false, 0, 0, null); }

        public Mode[] exclusions() { return excluded.clone(); }

        boolean permits(Mode m, Mode active, int w, int h) {
            if (m == null || !m.valid()) return false;
            for (Mode e : excluded) if (e.matches(m)) return false;
            if (policy == Policy.FIXED) return m.matches(fixed);
            if (m.width < w || m.height < h) return false;
            if (width != 0) return m.width == width && m.height == height;
            return policy == Policy.SCALE || (m.width == active.width && m.height == active.height);
        }
    }

    public static final class Action {
        public final String state, reason;
        public final Mode target;
        public final float fps;
        Action(String state, String reason, Mode target, float fps) {
            this.state = state;
            this.reason = reason;
            this.target = target;
            this.fps = fps;
        }
    }

    private final Options options;
    private final AfrPolicy clock = new AfrPolicy();
    private float format, lastRate, requestFps;
    private long lastPts = -1, lastRead = -1, requestMs;
    private Mode target;
    private boolean verified, ended, contradicts, fresh;
    private static final long CONFIRM_MS = 5000;

    public RefreshPlan(Options options) {
        if (options == null) throw new IllegalArgumentException("options");
        this.options = options;
    }

    public synchronized void frame(long ptsUs, float declared) {
        float next = declared >= 12 && declared <= 120.1f ? declared : 0;
        if (ptsUs < 0 || ptsUs <= lastPts || ptsUs - lastPts > 150000 || next != format) {
            lastRate = 0;
            lastRead = -1;
            clock.reset();
            contradicts = false;
            lastPts = -1;
        }
        fresh = ptsUs >= 0;
        format = next;
        // A feed marked 25 may actually provide 50 temporal samples. Do not halve it.
        if (format > 0 && lastPts >= 0 && (ptsUs - lastPts) * format < 750000) contradicts = true;
        lastPts = ptsUs;
        clock.frame(ptsUs, -1); // estimate independently of the declaration
    }

    private static boolean same(float a, float b) {
        return a > 0 && b > 0 && Math.abs(a-b) < .005f;
    }

    static String relation(float fps, float hz) {
        String r = AfrPolicy.match(fps, hz);
        if (!"EXACT".equals(r)) return r;
        return same(fps, hz) ? "ONE_TO_ONE" : "MULTIPLE";
    }

    private boolean compatible(String r) {
        return "ONE_TO_ONE".equals(r)
                || (options.policy != Policy.EXACT && "MULTIPLE".equals(r));
    }

    private Mode choose(float fps, Mode active, Mode[] advertised, int w, int h, boolean blackout) {
        Mode best = null;
        long score = Long.MAX_VALUE;
        for (Mode m : advertised) {
            if (!options.permits(m, active, w, h) || (!blackout && !m.seamless)) continue;
            if (options.policy == Policy.FIXED) return m;
            String r = relation(fps, m.hz);
            if (!compatible(r)) continue; // 2.5x is pulldown, never an integer match
            long cost = (m.width != active.width || m.height != active.height ? 1L << 56 : 0)
                    + (m.seamless ? 0 : 1L << 55)
                    + ("ONE_TO_ONE".equals(r) ? 0 : 1L << 54)
                    + Math.abs((long) active.width * active.height - (long) m.width * m.height) * 100
                    + Math.round(m.hz / fps);
            if (cost < score || (cost == score && m.id < best.id)) { score = cost; best = m; }
        }
        return best;
    }

    private Action waitFor(String reason) { return new Action("WAIT", reason, null, 0); }

    /** Call after each fresh player observation, at approximately one-second intervals. */
    public synchronized Action tick(long now, boolean valid, int drops, int w, int h, Mode active,
                                    Mode[] modes, boolean allowSwitch, boolean allowBlackout) {
        if (ended) return waitFor("SESSION_ENDED");
        if (options.policy == Policy.OFF) return waitFor("DISABLED");
        if (!valid || active == null || !active.valid() || modes == null || w <= 0 || h <= 0)
            return stop();
        if (!allowSwitch) return target != null ? abandon("SYSTEM_POLICY") : waitFor("SYSTEM_POLICY");
        if (target != null) {
            if (!verified && !target.seamless && !allowBlackout) return abandon("SYSTEM_POLICY");
            return confirm(now, active);
        }
        if (options.policy == Policy.FIXED) {
            if (options.permits(active, active, w, h)) return new Action("KEEP", "FIXED", active, 0);
            return request(now, 0, active, modes, w, h, allowBlackout);
        }
        boolean recent = fresh;
        fresh = false;
        float measured = clock.resolve(true, drops);
        float source = format > 0 ? format : measured;
        if (contradicts || (format > 0 && measured > 0 && !same(format, measured))) {
            lastRate = 0;
            return waitFor("CONFLICTING_TIMESTAMPS");
        }
        if (!recent || lastPts < 0 || drops < 0 || (source < 31 && drops > 0)) source = 0;
        return observe(now, source, active, modes, w, h, allowBlackout);
    }

    // Test playback of previously recorded source observations uses this same decision path.
    synchronized Action observe(long now, float fps, Mode active, Mode[] modes, int w, int h,
                                boolean allowBlackout) {
        if (ended || options.policy == Policy.OFF) return waitFor("INACTIVE");
        if (target != null) return confirm(now, active);
        if (!(fps >= 12 && fps <= 120.1f)) {
            lastRate = 0;
            return waitFor("NO_CONFIDENT_RATE");
        }
        long elapsed = now - lastRead;
        if (!same(fps, lastRate) || lastRead < 0 || elapsed < 500 || elapsed >= 2500) {
            lastRate = fps;
            lastRead = now;
            return waitFor("NEED_SECOND_SAMPLE");
        }
        lastRead = now;
        String relation = relation(fps, active.hz);
        if (options.permits(active, active, w, h)) {
            if (compatible(relation)) return new Action("KEEP", relation, active, fps);
            if (options.allowTwins && "TWIN".equals(relation)
                    && (options.policy != Policy.EXACT || Math.round(active.hz / fps) == 1))
                return new Action("KEEP", "APPROXIMATE", active, fps);
        }
        return request(now, fps, active, modes, w, h, allowBlackout);
    }

    private Action request(long now, float fps, Mode active, Mode[] modes, int w, int h, boolean blackout) {
        Mode candidate = choose(fps, active, modes, w, h, blackout);
        if (candidate == null || candidate.id == active.id) return waitFor("NO_ELIGIBLE_MODE");
        target = candidate;
        requestMs = now;
        requestFps = fps;
        return new Action("REQUEST", fps == 0 ? "FIXED" : relation(fps, target.hz), target, fps);
    }

    /** Only an observation of the actual mode can acknowledge a request. */
    public synchronized Action confirm(long now, Mode active) {
        if (target == null) return waitFor("NO_REQUEST");
        if (active == null || !active.valid()) return abandon("OUTPUT_LOST");
        if (active.id == target.id && active.matches(target)) {
            verified = true;
            return new Action("CONFIRMED", requestFps == 0 ? "FIXED" : relation(requestFps, active.hz),
                              active, requestFps);
        }
        if (verified || now < requestMs || now - requestMs >= CONFIRM_MS)
            return abandon(verified ? "MODE_CHANGED" : "TIMEOUT");
        return new Action("PENDING", "AWAIT_DISPLAY", target, requestFps);
    }

    private Action abandon(String reason) {
        Mode prior = target;
        target = null;
        ended = true;
        return new Action("RESTORE", reason, prior, 0);
    }

    public synchronized Action stop() {
        ended = true;
        if (target != null) return abandon("STOP");
        return waitFor("STOP");
    }
}
