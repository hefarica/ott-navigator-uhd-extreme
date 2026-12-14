package com.hfrc.ottnavigator.uhdextreme.uhd.vpp;

import android.content.Context;
import android.os.Build;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.Log;
import androidx.media3.common.C;
import androidx.media3.common.ColorInfo;
import androidx.media3.common.Format;
import androidx.media3.common.Player;
import androidx.media3.common.util.GlProgram;
import androidx.media3.exoplayer.DecoderCounters;
import androidx.media3.exoplayer.ExoPlayer;
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONObject;

/**
 * Adapter for the single-player 9.5.6 build. Observe its existing live path and adjust only
 * the in-pass spatial correction. Never change player, content, profile, UI, route or Surface.
 */
public final class ChannelBridge {
    private ChannelBridge() {}
    private static final String TAG = "UHDVPP";
    private static final AtomicLong draws = new AtomicLong();
    private static final AtomicLong weighted = new AtomicLong();
    private static final AtomicLong bindFailures = new AtomicLong();
    private static final SourceCadence pts = new SourceCadence();
    private static final ChannelReference reference = new ChannelReference();
    private static volatile long validUntil;
    private static volatile float gain;
    private static boolean bound; // One GL render thread in the 9.5.6 Easu pass.
    private static PlaybackCadence clock;
    private static DecoderCounters decoder;
    private static TrialGuard guard;
    private static boolean probed;
    private static String hold;
    private static int good;
    private static String stream;
    private static int run;
    private static long sequence;

    public static void presentationTime(long ptsUs) {
        pts.add(ptsUs);
    }

    public static void bind(GlProgram program, float level) {
        // The FIT copy branch exits before either uModel correction.
        boolean processes = level < -1.5f || level >= 0.5f;
        float amount = processes && SystemClock.elapsedRealtime() < validUntil ? gain : 0f;
        bound = false;
        try {
            program.setFloatUniform("uModel", amount);
            bound = amount > 0;
        } catch (RuntimeException | LinkageError problem) {
            validUntil = 0;
            bindFailures.incrementAndGet();
        }
    }

    public static void drawn() {
        draws.incrementAndGet();
        if (bound) weighted.incrementAndGet();
    }

    private static void suspend() {
        validUntil = 0;
        gain = 0f;
        good = 0;
        guard = null;
        decoder = null;
        stream = null;
        pts.reset();
        reference.reset(false);
        if (clock != null) clock.stop();
    }

    public static void reset() {
        validUntil = 0;
        try {
            suspend();
            draws.set(0);
            weighted.set(0);
            bindFailures.set(0);
            hold = null;
            ++run;
        } catch (RuntimeException | LinkageError ignored) {
            hold = "RESET_UNAVAILABLE";
        }
    }

    private static void probe(Context app) {
        if (probed) return;
        probed = true;
        new Thread(() -> {
            try {
                MqfFacts facts = MqfProbe.INSTANCE.read(app);
                JSONObject data = new JSONObject();
                data.put("mqf", facts.getStatus()).put("keys", new JSONObject(facts.getKeys()));
                data.put("profiles", facts.getProfiles().size());
                data.put("amvecm", new JSONObject(AmvecmProbe.INSTANCE.read()));
                Log.i(TAG, data.toString());
            } catch (Exception | LinkageError ignored) {
                Log.i(TAG, "capabilities=N_D");
            }
        }, "vpp-capabilities").start();
    }

    public static void sample(Context context, ExoPlayer player, boolean live, boolean direct,
                              int width, int height) {
        try {
            if (!live || player == null || Looper.myLooper() != Looper.getMainLooper()) {
                suspend();
                return;
            }
            Context app = context.getApplicationContext();
            probe(app);
            if (clock == null) clock = new PlaybackCadence(app);
            Format f = player.getVideoFormat();
            DecoderCounters counters = player.getVideoDecoderCounters();
            if (!player.isPlaying() || counters == null || f == null || player.getPlaybackParameters().speed != 1f) {
                if (gain > 0 && player.getPlaybackState() == Player.STATE_BUFFERING) hold = "REBUFFER";
                suspend();
                return;
            }
            ColorInfo ci = f.colorInfo;
            int transfer = ci == null ? -1 : ci.colorTransfer;
            Signal signal = VppQualityEngine.INSTANCE.signal(f.sampleMimeType, f.codecs,
                transfer == C.COLOR_TRANSFER_SDR ? Signal.SDR :
                transfer == C.COLOR_TRANSFER_HLG || transfer == C.COLOR_TRANSFER_ST2084 ? Signal.HDR :
                Signal.UNKNOWN, ci != null && ci.hdrStaticInfo != null);
            String size = f.width + "x" + f.height;
            String key = size + "/" + f.frameRate + "/" + signal + "/" + direct + "/" + width + "/" + height;
            if (counters != decoder || !key.equals(stream)) {
                suspend();
                decoder = counters;
                stream = key;
                draws.set(0);
                weighted.set(0);
                bindFailures.set(0);
                ++run;
                clock.start();
            }
            long now = SystemClock.elapsedRealtime();
            counters.ensureUpdated();
            CadenceSample s = clock.sample(counters.renderedOutputBufferCount, counters.droppedBufferCount);
            long painted = draws.getAndSet(0);
            long requested = weighted.getAndSet(0);
            boolean surfaceUhd = width == 3840 && height == 2160;
            long failed = bindFailures.getAndSet(0);
            Float rate = pts.resolve(f.frameRate);
            reference.add(size, rate, s, direct && surfaceUhd && transfer == C.COLOR_TRANSFER_HLG);
            ChannelReference.Window window = reference.getLatest();
            Integer heat = null;
            if (Build.VERSION.SDK_INT >= 29) {
                PowerManager power = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
                if (power != null) heat = power.getCurrentThermalStatus();
            }

            String cause = CrystalPolicy.INSTANCE.bypass(signal, f.width, f.height, f.drmInitData != null,
                direct || painted == 0 ? null : UhdPresentationPath.GL_CHAIN, heat, surfaceUhd);
            if (direct) cause = "NATIVE_DIRECT";
            if (failed != 0) hold = "UNIFORM_FAILED";
            // A dropped frame can invalidate the PTS estimate in this same sample.
            // Latch the failure before handling missing timing or bypass conditions.
            if (hold == null && guard != null && s.getVideoDropped() != null && s.getVideoDropped() > 0) {
                hold = "DECODER_DROPS";
            }
            if (cause == null && rate == null) cause = "SOURCE_FPS_N_D";
            if (cause == null && hold == null) {
                // Drops before any intervention block warm-up, but are not a failed treatment.
                if (guard != null) hold = guard.stopReason(now, true, null, s, rate);
                else if (s.getVideoDropped() != null && s.getVideoDropped() > 0) cause = "BASELINE_DROPS";
                if (window != null && window.getFrameDeficit() > 2.0) {
                    if (guard != null) hold = "CHANNEL_CADENCE";
                    else cause = "BASELINE_CADENCE";
                }
                if (player.getTotalBufferedDuration() < 2500L) cause = "BUFFER_LOW";
            }
            if (hold != null) cause = hold;
            boolean steady = cause == null && s.getDurationMs() >= 750 && s.getDurationMs() <= 1500 &&
                s.getVideoFps() != null && s.getVideoFps() >= 0.96 * rate &&
                s.getVideoDropped() != null && s.getVideoDropped() == 0;
            good = steady ? Math.min(3, good + 1) : 0;
            // Expire on a stalled player loop. Do not carry a command into a channel change.
            gain = good >= 3 ? (f.height <= 576 ? 1f : f.height <= 720 ? 0.8f : 0.6f) : 0f;
            if (gain > 0 && guard == null) guard = new TrialGuard(VppMode.CRYSTAL, now);
            validUntil = gain > 0 ? now + 1500 : 0;
            JSONObject j = new JSONObject();
            j.put("modelId", ChannelReference.MODEL_ID).put("run", run).put("lab", false);
            j.put("sequence", ++sequence);
            j.put("source_size", size).put("presented_size", width + "x" + height);
            j.put("sourceFps", rate).put("color", signal.name()).put("transfer", transfer).put("mime", f.sampleMimeType);
            j.put("rateOrigin", rate == null ? "N_D" :
                Float.isFinite(f.frameRate) && f.frameRate == rate ? "FORMAT" : "PTS");
            j.put("bindFailures", failed);
            j.put("thermal", heat).put("bufferMs", player.getTotalBufferedDuration());
            j.put("durationMs", s.getDurationMs()).put("videoFps", s.getVideoFps());
            j.put("videoDropped", s.getVideoDropped()).put("uiP95Ms", s.getUiP95Ms()).put("uiMissed", s.getUiMissed());
            j.put("easuDraws", painted).put("drawsWithGain", requested).put("nextGain", gain);
            j.put("reason", cause != null ? cause : gain > 0 ? "EDGE_GUARD" : "MEASURING");
            if (window != null) j.put("windowSourceRateRatio", window.getRate()).put("windowDrops", window.getDrops());
            j.put("hwc", JSONObject.NULL).put("visualVerified", JSONObject.NULL);
            Log.i(TAG, j.toString());
        } catch (Exception | LinkageError ignored) {
            validUntil = 0;
            gain = 0f;
            hold = "SAMPLE_UNAVAILABLE";
            Log.w(TAG, "sample=N_D");
        }
    }
}
