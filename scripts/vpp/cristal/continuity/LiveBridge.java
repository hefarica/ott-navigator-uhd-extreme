package com.hfrc.ottnavigator.uhdextreme.playback;

import android.content.Context;
import android.net.ConnectivityManager;
import android.os.SystemClock;
import android.util.Log;
import android.widget.Toast;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.media3.ui.PlayerView;
import java.lang.ref.WeakReference;
import com.hfrc.ottnavigator.uhdextreme.player.StreamFormat;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.DecoderCounters;
import androidx.media3.exoplayer.ExoPlayer;
import com.hfrc.ottnavigator.uhdextreme.playback.net.LiveHandoff;
import java.util.WeakHashMap;
import static com.hfrc.ottnavigator.uhdextreme.playback.PlaybackController.*;

/** Main thread, except for close() and the stateless classification of failures. */
public final class LiveBridge {
    private static final String TAG="CristalLive";
    private static final WeakHashMap<PlaybackController,LiveBridge> sessions=new WeakHashMap<>();
    private final Continuity.Progress progress=new Continuity.Progress();
    private static final WeakHashMap<PlayerView,Boolean> views=new WeakHashMap<>();
    public static void bind(PlayerView view) { views.put(view,true); }
    static PlayerView host(PlaybackController c) {
        for (PlayerView v:views.keySet()) {
            if (v!=null && v.isShown() && v.getPlayer()==c.getExoPlayer()) return v;
        }
        return null;
    }
    private WeakReference<TextView> notice;
    private DecoderCounters decoder;
    private Toast warning;
    private long lastGeneration=-1, lastRequest=-1;
    private static LiveBridge session(PlaybackController c) {
        LiveBridge s=sessions.get(c);
        if (s==null) { s=new LiveBridge(); sessions.put(c,s); }
        return s;
    }
    private void dismiss() {
        TextView label=notice==null ? null : notice.get();
        if (label!=null && label.getParent() instanceof FrameLayout)
            ((FrameLayout)label.getParent()).removeView(label);
        notice=null;
        if (warning!=null) warning.cancel();
        warning=null;
    }
    private void warn(PlaybackController c, String text) {
        dismiss();
        PlayerView v=host(c);
        FrameLayout overlay=v==null ? null : v.getOverlayFrameLayout();
        if (overlay!=null && access$getErrorMessage$p(c)==null) {
            TextView label=new TextView(v.getContext());
            label.setText(text); label.setFocusable(false); label.setClickable(false);
            label.setTextSize(16); label.setTextColor(0xffffffff); label.setBackgroundColor(0xdc151a22);
            int pad=Math.max(8,(int)(v.getResources().getDisplayMetrics().density*12));
            label.setPadding(2*pad,pad,2*pad,pad);
            FrameLayout.LayoutParams box=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
            box.bottomMargin=pad*4;
            overlay.addView(label,box);
            notice=new WeakReference<>(label);
            return;
        }
        warning=Toast.makeText(access$getContext$p(c).getApplicationContext(),text,Toast.LENGTH_LONG);
        warning.show();
    }
    public static boolean proxy(Throwable error, Integer status) {
        boolean denied=Continuity.proxy(error,status);
        if (denied) Log.w(TAG,"http=407 retry=manual");
        return denied;
    }
    private static boolean active(PlaybackController c) {
        return !access$getReleased$p(c) && access$getActive$p(c) && access$getLiveStream$p(c);
    }
    private static boolean requested(ExoPlayer player) {
        return player.getPlayWhenReady() && !player.isPlayingAd() &&
            player.getPlaybackSuppressionReason()==Player.PLAYBACK_SUPPRESSION_REASON_NONE;
    }
    private static Long pts(PlaybackController c) {
        LiveEdgeClock clock=access$getEdgeClock$p(c);
        return clock==null ? null : clock.getSubmittedUs();
    }
    private static boolean online(Context context) {
        try {
            ConnectivityManager cm=(ConnectivityManager)context.getSystemService(Context.CONNECTIVITY_SERVICE);
            return cm!=null && cm.getActiveNetwork()!=null;
        } catch (SecurityException unavailable) { return false; }
    }
    public static boolean prepare(PlaybackController c, boolean confirmed, long due) {
        if (!confirmed || !active(c) || !access$getReturnPending$p(c) || access$getErrorMessage$p(c)!=null ||
            !requested(c.getExoPlayer()) || access$getCurrentFormat$p(c)!=StreamFormat.MPEG_TS) return false;
        String url=access$getCurrentUrl$p(c);
        long reserve=access$bufferMs(c);
        if (url==null || !Continuity.canPrepare(confirmed,SystemClock.elapsedRealtime(),due,
            access$getServiceWaitUntil$p(c),reserve,access$getConnectionLimiter$p(c).getActive(),
            pts(c)!=null,online(access$getContext$p(c)))) return false;
        // Consume this ticket. The original worker still owns timeouts, validation, and the single HTTP slot.
        Log.i(TAG,"prepare reserveMs="+reserve+" activeHttp=0");
        access$setPendingRetry$p(c,null);
        access$warmReturn(c,url,access$getPlaybackGeneration$p(c),access$getReturnEpoch$p(c));
        return true;
    }
    private static void release(final LiveHandoff h, final Runnable after) {
        new Thread(() -> { try { h.close(); } finally { if (after!=null) after.run(); } },
            "CristalClose").start();
    }
    /** A successful HTTP request alone is insufficient. Verify the edge again at handoff. */
    public static void hold(PlaybackController c, LiveHandoff h, LiveCandidate candidate) {
        new Drain(c,h,candidate).run();
    }
    // The stock refusal has already cancelled its retry and set the error latch at this point.
    public static boolean refused(PlaybackController c) {
        if (!active(c)) return false;
        session(c).warn(c,"Acceso rechazado. Vuelve a elegir el canal o pulsa Atrás.");
        if (access$bufferMs(c)<=0 || !c.getExoPlayer().isPlaying()) return false;
        new Drain(c,null,null).run();
        return true;
    }
    private static final class Drain implements Runnable {
        final PlaybackController c;
        final LiveHandoff h;
        final LiveCandidate candidate;
        final long generation, epoch, deadline;
        final String url;
        long lastMoved, position;
        Drain(PlaybackController c, LiveHandoff h, LiveCandidate candidate) {
            this.c=c; this.h=h; this.candidate=candidate;
            generation=access$getPlaybackGeneration$p(c); epoch=access$getReturnEpoch$p(c);
            url=access$getCurrentUrl$p(c);
            position=c.getExoPlayer().getCurrentPosition(); lastMoved=SystemClock.elapsedRealtime();
            deadline=lastMoved+Math.max(0,access$bufferMs(c))+5000;
        }
        boolean valid() {
            return active(c) && generation==access$getPlaybackGeneration$p(c) && epoch==access$getReturnEpoch$p(c)
                && url!=null && url.equals(access$getCurrentUrl$p(c)) &&
                (h==null ? access$getErrorMessage$p(c)!=null :
                 access$getErrorMessage$p(c)==null && access$getReturnPending$p(c));
        }
        public void run() {
            if (!valid()) { if (h!=null) release(h,null); return; }
            ExoPlayer p=c.getExoPlayer();
            if (!requested(p)) {
                if (h!=null) { access$invalidateReturn(c); release(h,null); }
                return;
            }
            long now=SystemClock.elapsedRealtime(), reserve=access$bufferMs(c), pos=p.getCurrentPosition();
            if (pos>position) { lastMoved=now; position=pos; }
            if (now<deadline && !Continuity.switchNow(reserve,lastMoved,now) &&
                access$getMainHandler$p(c).postDelayed(this,Math.min(200,reserve-Continuity.SWITCH_MS))) return;
            if (h==null) { p.stop(); access$publish(c); return; }
            Long current=pts(c);
            if (candidate!=null && current!=null && candidate.ready(current)) {
                Log.i(TAG,"handoff verified reserveMs="+reserve);
                access$installReturn(c,url,generation,h);
            } else {
                // Do not open a second connection or replay a stale prefix.
                Log.i(TAG,"handoff expired");
                release(h,()->access$getMainHandler$p(c).post(()-> {
                    if (!valid()) return;
                    if (requested(c.getExoPlayer()) && access$getConnectionLimiter$p(c).getActive()==0)
                        access$installReturn(c,url,generation,null);
                    else access$invalidateReturn(c);
                }));
            }
        }
    }
    public static void clear(PlaybackController c) {
        LiveBridge s=sessions.remove(c);
        if (s!=null) s.dismiss();
    }
    public static boolean watch(PlaybackController c) {
        LiveBridge s=session(c);
        if (!active(c) || !access$getHasPlayed$p(c) || !access$getRenderedFirstFrame$p(c) ||
            access$getErrorMessage$p(c)!=null) {
            s.progress.clear(); s.decoder=null;
            if (!active(c) || s.lastGeneration!=access$getPlaybackGeneration$p(c)) clear(c);
            return false;
        }
        ExoPlayer p=c.getExoPlayer();
        int state=p.getPlaybackState();
        DecoderCounters video=p.getVideoDecoderCounters(), audio=p.getAudioDecoderCounters();
        long generation=access$getPlaybackGeneration$p(c);
        if (video!=s.decoder || generation!=s.lastGeneration) {
            s.lastGeneration=generation; s.decoder=video; s.progress.clear(); s.dismiss(); s.lastRequest=-1;
        }
        if (!requested(p) || video==null || p.getPlayerError()!=null ||
            (state!=Player.STATE_READY && state!=Player.STATE_BUFFERING)) {
            s.progress.clear(); s.dismiss(); return false;
        }
        video.ensureUpdated();
        if (audio!=null) audio.ensureUpdated();
        long now=SystemClock.elapsedRealtime(), reserve=access$bufferMs(c);
        int event=s.progress.sample(generation,now,true,p.getCurrentPosition(),video.renderedOutputBufferCount,
            audio==null ? -1 : audio.renderedOutputBufferCount,reserve);
        if (event==Continuity.RECOVERED) {
            s.dismiss(); Log.i(TAG,"video advanced"); return false;
        }
        if (event==Continuity.NONE) return false;
        Log.w(TAG,"stalled kind="+event+" reserveMs="+reserve);
        s.warn(c,event==Continuity.STARVED ? "Señal interrumpida. Esperando vídeo." :
            "Vídeo detenido. Puedes cambiar de canal o pulsar Atrás.");
        if (event!=Continuity.STARVED || access$getReturnPending$p(c) ||
            access$getConnectionLimiter$p(c).getActive()!=0 || now<access$getServiceWaitUntil$p(c) ||
            s.lastRequest==generation || access$getCurrentFormat$p(c)!=StreamFormat.MPEG_TS) return false;
        s.lastRequest=generation;
        return true;
    }
}
