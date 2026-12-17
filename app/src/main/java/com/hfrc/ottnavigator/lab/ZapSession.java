package com.hfrc.ottnavigator.lab;

import android.os.SystemClock;
import androidx.media3.common.C;
import com.hfrc.ottnavigator.uhdextreme.player.PlayerState;
import android.util.Log;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.Timeline;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import java.lang.ref.WeakReference;
import org.json.JSONException;
import org.json.JSONObject;

/** Single-controller playback on its application looper. Only ticket() is read by loaders.
 * No session keeps a channel, URL, credentials or strong reference to an Activity. */
public final class ZapSession {
    private static final ZapLedger ledger = new ZapLedger();
    private static WeakReference<Object> owner = new WeakReference<>(null);
    private static WeakReference<Player> player = new WeakReference<>(null);
    private static volatile long ticket;

    private ZapSession() {}
    public static long ticket() { return ticket; }

    public static void request(Object controller, long generation, String reason) {
        if (owner.get() != controller) {
            ledger.close();
            owner = new WeakReference<>(controller);
        }
        player.clear();
        ledger.request(generation, SystemClock.elapsedRealtime(),
            reason.startsWith("live_") || reason.startsWith("retry_"));
        ticket = ledger.serial();
    }

    public static void close(Object controller) {
        if (controller != owner.get()) return;
        ledger.close();
        ticket = ledger.serial();
        owner.clear();
        player.clear();
    }

    public static void bind(Object controller, long gen, Player ex) {
        if (controller == owner.get() && ledger.bind(gen, SystemClock.elapsedRealtime())) {
            player = new WeakReference<>(ex);
        }
    }

    /** The media ID never goes into the request URI, HTTP headers or cache key. */
    public static MediaItem tag(MediaItem item) {
        if (ledger.boundMs < 0 || player.get() == null) return item;
        return item.buildUpon().setMediaId(ledger.id).build();
    }

    private static String activeId(Player p) {
        if (p == null) return null;
        MediaItem current = p.getCurrentMediaItem();
        return current == null ? null : current.mediaId;
    }
    private static String eventId(AnalyticsListener.EventTime event) {
        int wi = event.windowIndex;
        Timeline t = event.timeline;
        if (wi < 0 || wi >= t.getWindowCount()) return null;
        return t.getWindow(wi, new Timeline.Window()).mediaItem.mediaId;
    }
    public static boolean opened(Object controller) {
        return owner.get() == controller && ledger.boundMs >= 0 && player.get() != null;
    }
    /** Never show a previous item's READY state as playback of the new channel.
     * Audio-only items have no video commit and keep their normal PLAYING state. */
    public static PlayerState playing() {
        Player p = player.get();
        if (p == null || !ledger.owns(activeId(p))) return PlayerState.BUFFERING;
        if (ledger.renderedMs < 0 && p.getCurrentTracks().isTypeSelected(C.TRACK_TYPE_VIDEO))
            return PlayerState.BUFFERING;
        return PlayerState.PLAYING;
    }
    public static boolean ended(Object controller) {
        Player p = player.get();
        return owner.get() == controller && p != null &&
            p.getPlaybackState() == Player.STATE_ENDED && ledger.owns(activeId(p));
    }
    public static boolean error(Object controller, PlaybackException error) {
        Player p = player.get();
        return owner.get() == controller && p != null &&
            ledger.fault(activeId(p), error.timestampMs, p.getPlayerError() == error);
    }
    public static boolean belongs(long gen, AnalyticsListener.EventTime event) {
        return ledger.generation == gen && ledger.owns(eventId(event));
    }

    /** An older callback can still arrive after setMediaSource, including on an A-B-A zap.
     * Only commit the actual renderer event for this item, never a READY transition. */
    public static boolean first(Object controller, AnalyticsListener.EventTime event, long renderTimeMs) {
        Player p = player.get();
        if (owner.get() != controller || p == null || p.getPlayerError() != null ||
                !ledger.frame(eventId(event), activeId(p), renderTimeMs, SystemClock.elapsedRealtime())) return false;
        Log.i("CRISTALZAP", "generation=" + ledger.generation + " firstMs=" + ledger.firstMs() +
            " queueMs=" + (ledger.boundMs-ledger.requestMs) + " superseded=" + ledger.superseded +
            " rejected=" + ledger.rejected + " retries=" + ledger.reopenings);
        return true;
    }
    public static void report(long generation, JSONObject row) throws JSONException {
        if (generation != ledger.generation || ledger.id == null) return;
        row.put("zap_state", ledger.phase())
            .put("zap_serial", ledger.serial())
            .put("zap_queue_ms", ledger.boundMs < 0 ? JSONObject.NULL : ledger.boundMs - ledger.requestMs)
            .put("zap_first_frame_ms", ledger.firstMs() < 0 ? JSONObject.NULL : ledger.firstMs())
            .put("zap_reopenings", ledger.reopenings)
            .put("zap_superseded_total", ledger.superseded)
            .put("zap_rejected_frames_total", ledger.rejected)
            .put("zap_first_frames_total", ledger.commits);
    }
}
