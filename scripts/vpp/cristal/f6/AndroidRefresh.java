package com.hfrc.ottnavigator.uhdextreme.uhd.vpp;

import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import android.view.Surface;
import android.view.Window;
import android.view.WindowManager;
import androidx.media3.common.C;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.DecoderCounters;
import androidx.media3.exoplayer.ExoPlayer;

/**
 * F6 laboratory host for one channel and one physical video output. Construct, tick
 * and close on the main thread. Close before replacing the player or video surface.
 * The caller must have removed the previous window selector and own this Surface.
 */
public final class AndroidRefresh implements AutoCloseable, DisplayManager.DisplayListener,
        Player.Listener {
    private static final String TAG = "UHDF6";
    private static final int BASELINE = C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS;
    private static final int OFF = C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF;
    private final Window window;
    private final Surface output;
    private final ExoPlayer player;
    private final RefreshPlan plan;
    private final DisplayManager manager;
    private final int previousMode;
    private int displayId = Display.INVALID_DISPLAY;
    private int requestedMode;
    private boolean listening, ownsStrategy, voted;
    private volatile boolean closed;
    private volatile long frameSequence;
    private long lastSequence, sampleMs;
    private DecoderCounters decoder;
    private int dropped, decoderStarts;

    public AndroidRefresh(Window window, Surface output, ExoPlayer player,
                          RefreshPlan.Options options, boolean replacesLegacySelector) {
        this.window = window;
        this.output = output;
        this.player = player;
        plan = new RefreshPlan(options);
        boolean enabled = replacesLegacySelector && options.policy != RefreshPlan.Policy.OFF
                && Build.VERSION.SDK_INT >= 34 && window != null && output != null && player != null
                && Looper.myLooper() == Looper.getMainLooper()
                && player.getApplicationLooper() == Looper.getMainLooper();
        manager = enabled ? window.getContext().getSystemService(DisplayManager.class) : null;
        closed = manager == null;
        previousMode = closed ? 0 : window.getAttributes().preferredDisplayModeId;
    }

    /** Forward from the original metadata listener. No Window or player calls here. */
    public void frame(long ptsUs, float declared) {
        if (closed) return;
        plan.frame(ptsUs, declared);
        frameSequence++;
    }

    private static RefreshPlan.Mode mode(Display.Mode m, Display.Mode current) {
        boolean seamless = m.getModeId() == current.getModeId();
        if (!seamless && m.getPhysicalWidth() == current.getPhysicalWidth()
                && m.getPhysicalHeight() == current.getPhysicalHeight()) {
            for (float hz : current.getAlternativeRefreshRates()) {
                if (Math.abs(hz - m.getRefreshRate()) < .005f) {
                    seamless = true;
                    break;
                }
            }
        }
        return new RefreshPlan.Mode(m.getModeId(), m.getPhysicalWidth(), m.getPhysicalHeight(),
                m.getRefreshRate(), seamless);
    }

    /** Read-only snapshot for this window. Never substitute the default display. */
    public static RefreshPlan.Mode[] supported(Window window) {
        if (Build.VERSION.SDK_INT >= 34 && window != null) {
            try {
                Display display = window.getDecorView().getDisplay();
                if (display != null && display.isValid()) return supported(display, display.getMode());
            } catch (RuntimeException unavailable) {
                Log.w(TAG, "Cannot list display modes", unavailable);
            }
        }
        return new RefreshPlan.Mode[0];
    }

    private static RefreshPlan.Mode[] supported(Display display, Display.Mode current) {
        Display.Mode[] modes = display.getSupportedModes();
        RefreshPlan.Mode[] advertised = new RefreshPlan.Mode[modes.length];
        for (int i = 0; i < modes.length; i++) advertised[i] = mode(modes[i], current);
        return advertised;
    }

    private Display boundDisplay() {
        Display display = window.getDecorView().getDisplay();
        if (display == null || !display.isValid() || !output.isValid()) return null;
        if (displayId == Display.INVALID_DISPLAY) displayId = display.getDisplayId();
        if (displayId != display.getDisplayId()) return null;
        int expected = requestedMode == 0 ? previousMode : requestedMode;
        if (window.getAttributes().preferredDisplayModeId != expected) return null;
        if (player.getVideoChangeFrameRateStrategy() != (ownsStrategy ? OFF : BASELINE)) return null;
        return display;
    }

    private int dropDelta(long now) {
        DecoderCounters current = player.getVideoDecoderCounters();
        if (current == null) {
            decoder = null;
            return -1;
        }
        current.ensureUpdated();
        int total = current.droppedBufferCount;
        int starts = current.decoderInitCount;
        long sequence = frameSequence;
        boolean continuous = current == decoder && starts == decoderStarts && total >= dropped
                && now > sampleMs && now - sampleMs < 2500 && sequence != lastSequence;
        int delta = continuous ? total - dropped : -1;
        decoder = current;
        decoderStarts = starts;
        dropped = total;
        sampleMs = now;
        lastSequence = sequence;
        return delta;
    }

    /** Sample once per second. SDR must be positively identified by the host. */
    public void tick(int width, int height, boolean sdrConfirmed) {
        if (closed) return;
        try {
            Display display = boundDisplay();
            if (!sdrConfirmed || display == null || !player.getPlayWhenReady()
                    || player.getPlaybackParameters().speed != 1f) {
                close();
                return;
            }
            int preference = manager.getMatchContentFrameRateUserPreference();
            boolean blackout = preference == DisplayManager.MATCH_CONTENT_FRAMERATE_ALWAYS;
            boolean allowed = blackout || preference == DisplayManager.MATCH_CONTENT_FRAMERATE_SEAMLESSS_ONLY;
            Display.Mode current = display.getMode();
            long now = SystemClock.elapsedRealtime();
            if (player.getPlaybackState() == Player.STATE_BUFFERING) {
                decoder = null;
                if (requestedMode != 0) {
                    if (!allowed) close();
                    else handle(plan.confirm(now, mode(current, current)), current);
                }
                return;
            }
            if (!player.isPlaying() || width <= 0 || height <= 0) {
                close();
                return;
            }
            RefreshPlan.Action action = plan.tick(now, true, dropDelta(now), width, height,
                    mode(current, current), supported(display, current), allowed, blackout);
            handle(action, current);
        } catch (RuntimeException failure) {
            Log.w(TAG, "Refresh session stopped", failure);
            close();
        }
    }

    private void handle(RefreshPlan.Action action, Display.Mode current) {
        Log.i(TAG, "state=" + action.state + " reason=" + action.reason + " fps=" + action.fps
                + " display=" + displayId + " current=" + current.getModeId()
                + " hz=" + current.getRefreshRate() + " target="
                + (action.target == null ? 0 : action.target.id));
        if ("RESTORE".equals(action.state)) {
            close();
        } else if ("REQUEST".equals(action.state)) {
            if (requestedMode != 0 || boundDisplay() == null) {
                close();
                return;
            }
            manager.registerDisplayListener(this, new Handler(Looper.getMainLooper()));
            listening = true;
            player.addListener(this);
            player.setVideoChangeFrameRateStrategy(OFF);
            ownsStrategy = true;
            if (action.fps > 0) {
                output.setFrameRate(action.fps, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                        action.target.seamless ? Surface.CHANGE_FRAME_RATE_ONLY_IF_SEAMLESS
                                : Surface.CHANGE_FRAME_RATE_ALWAYS);
                voted = true;
            } else {
                // OFF stops future Media3 votes. Remove any previous one for fixed mode.
                output.clearFrameRate();
            }
            WindowManager.LayoutParams attributes = window.getAttributes();
            requestedMode = action.target.id;
            attributes.preferredDisplayModeId = requestedMode;
            window.setAttributes(attributes);
        }
    }

    @Override public void onDisplayChanged(int id) {
        if (closed || id != displayId || requestedMode == 0) return;
        try {
            Display display = boundDisplay();
            if (display == null) {
                close();
                return;
            }
            Display.Mode current = display.getMode();
            handle(plan.confirm(SystemClock.elapsedRealtime(), mode(current, current)), current);
        } catch (RuntimeException failure) {
            Log.w(TAG, "Cannot confirm display mode", failure);
            close();
        }
    }

    @Override public void onDisplayRemoved(int id) { if (id == displayId) close(); }
    @Override public void onDisplayAdded(int id) {}

    @Override public void onPositionDiscontinuity(Player.PositionInfo from, Player.PositionInfo to,
                                                  int reason) {
        close();
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        plan.stop();
        if (listening) {
            try { manager.unregisterDisplayListener(this); }
            catch (RuntimeException e) { Log.w(TAG, "Display listener cleanup", e); }
            try { player.removeListener(this); }
            catch (RuntimeException e) { Log.w(TAG, "Player listener cleanup", e); }
        }
        if (requestedMode != 0) {
            try {
                WindowManager.LayoutParams attributes = window.getAttributes();
                if (attributes.preferredDisplayModeId == requestedMode) {
                    attributes.preferredDisplayModeId = previousMode;
                    window.setAttributes(attributes);
                }
            } catch (RuntimeException e) { Log.w(TAG, "Window mode cleanup", e); }
        }
        if (ownsStrategy) {
            try {
                if (voted && output.isValid() && player.getVideoChangeFrameRateStrategy() == OFF)
                    output.clearFrameRate();
            } catch (RuntimeException e) { Log.w(TAG, "Surface vote cleanup", e); }
            try {
                if (player.getVideoChangeFrameRateStrategy() == OFF)
                    player.setVideoChangeFrameRateStrategy(BASELINE);
            } catch (RuntimeException e) { Log.w(TAG, "Media3 strategy cleanup", e); }
        }
    }
}
