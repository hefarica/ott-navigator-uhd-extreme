package com.hfrc.ottnavigator.uhdextreme.uhd.vpp;

import android.content.Context;
import android.hardware.display.DisplayManager;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import androidx.media3.common.Format;
import androidx.media3.exoplayer.DecoderCounters;
import androidx.media3.exoplayer.ExoPlayer;

/** One player. Sample the active physical mode outside the decoder callback.
 * Only the original MatchCadence is allowed to request or restore a window mode. */
public final class AfrBridge {
    private AfrBridge() {}
    private static final AfrPolicy policy = new AfrPolicy();
    private static int run, seq, last, dropped;
    private static DecoderCounters decoder;
    private static float hz;
    private static boolean playing;
    private static long observed, sourceUs, releaseNs, metadataNs;
    private static int mode;
    private static float declared;

    public static synchronized void reset() {
        policy.reset();
        run++;
        seq = 0;
        last = dropped = -1;
        decoder = null;
        observed = sourceUs = releaseNs = metadataNs = 0;
        declared = -1;
        mode = 0;
        hz = 0;
        playing = false;
    }

    public static synchronized void frame(long pts, long releaseTimeNs, Format format) {
        android.os.Trace.beginSection("Cristal.E1.VideoMetadata");
        try {
            declared = format != null && format.frameRate > 0 && format.frameRate <= 120.1f ? format.frameRate : -1;
            sourceUs = pts;
            releaseNs = releaseTimeNs;
            metadataNs = System.nanoTime();
            policy.frame(pts, declared);
        } finally { android.os.Trace.endSection(); }
    }

    public static void observe(Context context, ExoPlayer player) {
        try {
            DisplayManager dm = (DisplayManager)context.getSystemService(Context.DISPLAY_SERVICE);
            Display display = dm == null ? null : dm.getDisplay(Display.DEFAULT_DISPLAY);
            Display.Mode current = display == null ? null : display.getMode();
            float active = current == null ? 0 : current.getRefreshRate();
            boolean normal = player.isPlaying() && player.getPlaybackParameters().speed == 1f;
            DecoderCounters c = player.getVideoDecoderCounters();
            if (c != null) c.ensureUpdated();
            synchronized (AfrBridge.class) {
                if (c != decoder || (c != null && c.droppedBufferCount < last)) {
                    if (decoder != null) reset();
                    decoder = c;
                    last = c == null ? -1 : c.droppedBufferCount;
                    dropped = -1;
                } else if (c != null) {
                    dropped = Math.max(0, dropped) + c.droppedBufferCount - last;
                    last = c.droppedBufferCount;
                }
                observed = SystemClock.elapsedRealtime();
                playing = normal;
                mode = current == null ? 0 : current.getModeId();
                hz = active;
            }
        } catch (RuntimeException unavailable) {
            reset();
        }
    }

    public static float resolve(float original) {
        String sample;
        float issued;
        synchronized (AfrBridge.class) {
            long time = SystemClock.elapsedRealtime();
            boolean ready = observed > 0 && time - observed < 2500 && playing;
            float fps = policy.resolve(ready, dropped);
            String match = AfrPolicy.match(fps, hz);
            // Suppress an unnecessary fractional/integer transition even at 120 Hz.
            // Keep exact fps in the log. The original selector owns normal matching.
            issued = "TWIN".equals(match) || "UNKNOWN".equals(match) ? 0 : fps;
            sample = "run=" + run + " seq=" + (++seq) + " elapsed=" + time
                + " origin=" + policy.origin() + " fps=" + fps + " hz=" + hz
                + " match=" + match + " drops=" + dropped + " issued=" + issued
                + " previousEstimate=" + original + " mode=" + mode + " declared=" + declared
                + " ptsUs=" + sourceUs + " targetReleaseNs=" + releaseNs
                + " metadataNs=" + metadataNs + " sampledNs=" + System.nanoTime();
            dropped = -1;
        }
        Log.i("UHDAFR", sample);
        return issued;
    }
}
