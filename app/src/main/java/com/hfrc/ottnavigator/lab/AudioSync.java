package com.hfrc.ottnavigator.lab;

import org.json.JSONException;
import org.json.JSONObject;

/** One session on the player's application thread. Never substitutes player position,
 * decoder counters, scheduled release times or pre-render PTS for output samples. */
public final class AudioSync {
    /** Measured presentation on one output, mapped to the common media timeline.
     * elapsedNs is the measurement instant, not the time a callback arrived. */
    public static final class Output {
        public final long generation, elapsedNs, ptsUs;
        public Output(long generation, long elapsedNs, long ptsUs) {
            this.generation = generation;
            this.elapsedNs = elapsedNs;
            this.ptsUs = ptsUs;
        }
    }

    /** Add a transient delay to the active PCM stream only. The adapter must check
     * the generation and manual trim and reject any stale or unsupported adjustment.
     * An accepted command is distinct from audio heard at the sink. */
    public interface Pcm {
        boolean addDelayMs(long generation, int deltaMs);
    }

    private JSONObject manifest;
    private AvSyncGuard guard;
    private AvSyncGuard.Policy limits;
    // Policy and guard are scoped to the validated manifest.
    AvSyncGuard.Policy livePolicy(JSONObject lab) {
        configure(lab);
        return guard==null?null:limits;
    }
    void interrupt() { clearMeasurements(); }
    private String policy = "absent";
    private long generation = -1, previousNs = -1, previousAudio = -1, previousVideo = -1;
    private boolean previousPcm;

    public void reset() {
        manifest = null;
        guard = null;
        policy = "absent";
        clearMeasurements();
    }

    private void clearMeasurements() {
        generation = previousNs = previousAudio = previousVideo = -1;
        if (guard != null) guard.reset();
    }

    private void configure(JSONObject lab) {
        if (manifest == lab) return;
        reset();
        manifest = lab;
        JSONObject av = lab;
        for (String key : new String[]{"_meta", "apk_policy", "playback", "av_sync"}) {
            if (av == null) return;
            av = av.optJSONObject(key);
        }
        if (av == null) return;
        policy = "invalid";
        AvSyncGuard.Policy p = AvSyncGuard.Policy.fromJson(av);
        if (p.deadbandUs < 0 || p.softLimitUs <= p.deadbandUs || p.hardUs <= p.softLimitUs ||
                p.hardUs > 12000000L || p.hardHoldMs <= 0 || p.cooldownMs <= 0 ||
                p.starveMs < 0 || p.minChangeGapMs < 0 || !(p.alpha > 0) ||
                !(p.step > 0) || !(p.maxSpeed >= 1.0)) return;
        limits=p;
        guard = new AvSyncGuard(p);
        policy = "lab4";
    }

    /** 921 only reports frames before release. Neither output clock is paired. */
    public JSONObject unavailable(JSONObject lab) throws JSONException {
        configure(lab);
        return excluded("no_paired_output_clocks");
    }

    private JSONObject excluded(String reason) throws JSONException {
        clearMeasurements();
        return new JSONObject().put("policy", policy).put("status", reason)
                .put("drift_us", JSONObject.NULL).put("offset_applied_ms", JSONObject.NULL)
                .put("applied", false);
    }

    /** Supply only actual presented PTS mapped to the same instant and generation.
     * A seek, pause, route change or stream discontinuity invalidates the pair. */
    public JSONObject sample(JSONObject lab, long gen, long nowNs, boolean eligible,
                             Output audio, Output video, long bufferedMs, boolean pcm,
                             Pcm adapter) throws JSONException {
        configure(lab);
        if (!eligible) return excluded("excluded");
        if (audio == null || video == null) return excluded("no_paired_output_clocks");
        if (gen < 0 || audio.generation != gen || video.generation != gen ||
                audio.ptsUs < 0 || video.ptsUs < 0 || audio.elapsedNs < 0 ||
                audio.elapsedNs != video.elapsedNs || nowNs < audio.elapsedNs ||
                nowNs - audio.elapsedNs > 250000000L) return excluded("incomparable_clocks");
        if (gen != generation || pcm != previousPcm) clearMeasurements();
        if (previousNs >= 0 && (audio.elapsedNs <= previousNs ||
                audio.elapsedNs - previousNs > 250000000L ||
                audio.ptsUs <= previousAudio || video.ptsUs <= previousVideo))
            return excluded("discontinuous_clocks");
        if (bufferedMs < 0) return excluded("unknown_buffer");
        long drift = audio.ptsUs - video.ptsUs;
        if (Math.abs(drift) > 12000000L) return excluded("outside_pcm_range");
        generation = gen;
        previousPcm = pcm;
        previousNs = audio.elapsedNs;
        previousAudio = audio.ptsUs;
        previousVideo = video.ptsUs;
        JSONObject result = new JSONObject().put("policy", policy).put("drift_us", drift)
                .put("measured_elapsed_ns", audio.elapsedNs).put("applied", false)
                .put("offset_applied_ms", JSONObject.NULL);
        if (guard == null) return result.put("status", "policy_unavailable");
        AvSyncGuard.Decision d = guard.onSample(video.ptsUs, audio.ptsUs, bufferedMs,
                audio.elapsedNs / 1000000L, !pcm);
        result.put("reason", d.reason).put("suggested_audio_speed", d.audioSpeed)
                .put("hard_resync", d.hardResync)
                .put("ema_us", d.hardResync ? d.audioOffsetUs : d.driftEmaUs);
        if (!d.hardResync) return result.put("status", d.audioSpeed == 1.0 ?
                "observed" : "independent_speed_unavailable");
        result.put("suggested_offset_us", d.audioOffsetUs);
        if (!pcm || adapter == null) return result.put("status", "offset_unavailable");
        int delta = (int) Math.round(d.audioOffsetUs / 1000.0);
        if (delta == 0 || Math.abs(delta) > 12000) return result.put("status", "offset_rejected");
        boolean applied;
        try {
            applied = adapter.addDelayMs(gen, delta);
        } catch (RuntimeException ignored) {
            return result.put("status", "adapter_error");
        }
        if (!applied) return result.put("status", "offset_rejected");
        return result.put("status", "pcm_offset_applied").put("applied", true)
                .put("offset_applied_ms", delta);
    }
}
