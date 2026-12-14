package com.hfrc.ottnavigator.uhdextreme.playback;

import android.os.SystemClock;
import android.util.Log;
import android.view.Display;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.exoplayer.DecoderCounters;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import static com.hfrc.ottnavigator.uhdextreme.playback.PlaybackController.*;

/** F6 automatic. Media3 alone owns the video-surface vote. No window or mode writes. */
public final class RefreshHost {
    private static volatile RefreshHost current;
    private final PlaybackController owner;
    private final long generation;
    private final float hint;
    private final SignalWindow window=new SignalWindow();
    private Format format;
    private DecoderCounters decoder;
    private int drops,starts;
    private RefreshHost(PlaybackController c) {
        owner=c;
        generation=access$getPlaybackGeneration$p(c);
        hint=XtreamHints.lookup(access$getCurrentUrl$p(c));
    }
    public static void configure(ExoPlayer player) {
        player.setVideoChangeFrameRateStrategy(C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS);
    }
    // Called from the existing video metadata callback. Never touches the player or display.
    public static void frame(PlaybackController c,long ptsUs,long releaseNs,Format format) {
        RefreshHost h=current;
        if(h==null || h.owner!=c || format==null) return;
        if(!format.equals(h.format)) { h.format=format; h.window.reset(); }
        h.window.frame(ptsUs,SystemClock.elapsedRealtime());
    }
    public static void close(PlaybackController c) {
        RefreshHost h=current;
        if(h!=null && h.owner==c) current=null;
    }
    public static boolean replaces(PlaybackController c) { return access$getLiveStream$p(c); }
    private static String value(double x) { return x>=10 && x<=500 ? String.valueOf(x) : "N_D"; }
    public static void tick(PlaybackController c,boolean direct) {
        if(!replaces(c) || !access$getActive$p(c) || access$getReleased$p(c) ||
           !access$getRenderedFirstFrame$p(c) || access$getErrorMessage$p(c)!=null) { close(c); return; }
        ExoPlayer p=c.getExoPlayer();
        if(!p.isPlaying() || p.isPlayingAd() || p.getPlaybackParameters().speed!=1f) { close(c); return; }
        RefreshHost h=current;
        if(h==null || h.owner!=c || h.generation!=access$getPlaybackGeneration$p(c)) {
            current=h=new RefreshHost(c);
        }
        Format track=p.getVideoFormat();
        double nominal=track==null ? 0 : track.frameRate;
        DecoderCounters counters=p.getVideoDecoderCounters();
        if(counters!=null) counters.ensureUpdated();
        int delta=-1;
        if (counters!=null && counters==h.decoder && counters.decoderInitCount==h.starts &&
                counters.droppedBufferCount>=h.drops) delta=counters.droppedBufferCount-h.drops;
        if(delta!=0) h.window.reset();
        h.decoder=counters;
        if(counters!=null) { h.drops=counters.droppedBufferCount; h.starts=counters.decoderInitCount; }
        double observed=delta==0 ? h.window.observed(SystemClock.elapsedRealtime()) : 0;
        PlayerView view=LiveBridge.host(c);
        Display output=view==null ? null : view.getDisplay();
        double panel=output!=null && output.isValid() ? output.getMode().getRefreshRate() : 0;
        Log.i("UHDCADENCE","provider_fps="+value(h.hint)+" track_fps="+value(nominal)
            +" pts_observed_fps="+value(observed)+" panel_hz="+value(panel)
            +" panel_multiple_of_track="+(nominal>0 && panel>0 ? String.valueOf(SignalWindow.multiple(nominal,panel)) : "N_D")
            +" provider_matches_track="+(h.hint>0 && nominal>0 ? String.valueOf(Math.abs(h.hint-nominal)<.005) : "N_D")
            +" drops="+(delta<0 ? "N_D" : String.valueOf(delta))+" direct="+direct
            +" auto_seamless="+(p.getVideoChangeFrameRateStrategy()==C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_ONLY_IF_SEAMLESS));
    }
}
