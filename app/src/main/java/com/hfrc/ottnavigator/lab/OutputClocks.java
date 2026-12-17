package com.hfrc.ottnavigator.lab;

import org.json.JSONObject;
import org.json.JSONException;

/** One clock pair per real renderer factory. No players, threads, storage or network here. */
public final class OutputClocks implements HeadPairs.Consumer {
    private static final String[] CLOCK={"waiting","codec_surface","egl_present","egl_latch","swap_approx"};
    private final Presentation924 presentation=new Presentation924();
    private final HeadPairs pairs=new HeadPairs(this);
    private final AudioSync policy=new AudioSync();
    public final SlewPcm pcm=new SlewPcm();
    private final long[] graphUs=new long[96], rawUs=new long[96], tag=new long[96], rawNs=new long[96];
    private final long[] swapGap=new long[32];
    private int swapGapN, swapGapNext;
    private long swapP50, swapP95;
    private int cursor;
    private long generation=-1, serial=1, reportNs, lastPair, sampledPair;
    // All timestamps (including codec/EGL and audio) share CLOCK_MONOTONIC.
    interface NanoClock { long now(); }
    private final NanoClock timebase;
    public OutputClocks(){this(System::nanoTime);}
    OutputClocks(NanoClock clock){timebase=clock;}
    private long audioCount,videoCount,eglCount,missing, totalPairs, rejected;
    private long lastAudio=-1,lastVideo=-1,gap,drift,delivered;
    private long hardUntil,hardTarget;
    private Thread issuing;
    private int requested;
    private boolean acknowledged;
    private boolean active, playing, direct, encoded, timed, platformCallback;
    private String status="waiting_for_outputs";
    private int source;
    private double speedCap;
    // At 50 fps and a 60 Hz output, a single rendered frame moves by almost
    // a refresh period. Average the original phase over five frames, then
    // subtract what is already audible. Never average across a discontinuity.
    private final long[] phase=new long[5];
    private long phaseSum;
    private int phaseN,phaseNext;
    private long smoothUs;
    private AvSyncGuard.Policy limits;
    private long currentVideo, nextVideo;
    private int surfaceResult;
    public synchronized void begin(long gen,boolean directOutput) {
        end();
        generation=gen;direct=directOutput;
        presentation.begin(timebase.now());
        audioCount=videoCount=eglCount=missing=totalPairs=rejected=0;
        surfaceResult=0;
        DisplayStamps.attach(this);
        reset("waiting_for_outputs");
    }
    public synchronized void end(){
        DisplayStamps.detach(this);
        generation=-1;active=false;reportNs=0;policy.reset();limits=null;
        reset("ended");
    }
    public synchronized void reset(String reason){
        serial++;pairs.reset(timebase.now());
        presentation.reset(timebase.now());
        phaseN=phaseNext=0;phaseSum=smoothUs=0;delivered=0;
        policy.interrupt();
        sampledPair=lastPair=0;lastAudio=lastVideo=-1;source=0;
        hardUntil=hardTarget=0;speedCap=0;
        pcm.freeze();status=reason;
    }
    public synchronized void outputFormat(boolean bitstream){
        encoded=bitstream;reset("audio_format");
    }
    public synchronized void playing(boolean start){
        if(playing!=start) {playing=start;reset(start?"starting":"paused");}
    }
    public synchronized void manual(int ms) {
        if(pcm.manualMs()!=ms){pcm.manual(ms);reset("manual_change");}
    }
    public synchronized long videoOpen(){
        currentVideo=++nextVideo;platformCallback=false;reset("video_decoder");return currentVideo;
    }
    public synchronized void videoReset(long id,boolean closed){
        if(currentVideo==id){if(closed)currentVideo=0;reset(closed?"decoder_closed":"surface_change");}
    }
    public synchronized void callback(long id,boolean ok){if(currentVideo==id)platformCallback=ok;}
    public synchronized void audio(long media,long midpoint){
        if(generation<0 || !playing || !active || media<0)return;
        audioCount++;
        pairs.head(midpoint,media);
    }
    public synchronized void rendered(long id,long pts,long ns){
        if(generation<0 || !active || !direct || id!=currentVideo || !playing)return;
        long now=timebase.now();
        presentation.stamp(ns,now,1);
        videoCount++;pairs.frame(ns,pts,1,now);
    }
    // Graph timestamps are local to the processor. Match the exact released
    // buffer timestamp to the unshifted renderer PTS, even after an HLS period.
    public synchronized void release(long id,long pts,long graphNs){
        if(id!=currentVideo||direct||generation<0||pts<0||graphNs<0)return;
        int i=cursor;cursor=(cursor+1)%tag.length;
        graphUs[i]=graphNs/1000L;rawUs[i]=pts;rawNs[i]=graphNs;tag[i]=serial;
    }
    public synchronized long token(){return generation>=0 && !direct ? serial:-1;}
    public synchronized void capability(int statusCode){surfaceResult=statusCode;}
    /** Fallback output clock (EGL frame timestamps unavailable). Matches the frame that the
     * final swap handed to the compositor against the codec's scheduled release time. The
     * uncertainty is one frame; it is labelled swap_approx and is never a display stamp. */
    public synchronized void swapClock(long token,long pts,long swapNs){
        if(token!=serial || generation<0 || direct || !playing)return;
        long now=timebase.now();
        if(swapNs<=0 || swapNs>now)return;
        for(int x=0;x<tag.length;x++){
            int i=(cursor+tag.length-1-x)%tag.length;
            // FinalShaderProgramWrapper hands eglPresentationTimeANDROID here: the scheduled
            // release in ns. Accept ns (x1000) or us (x1) encodings of the same stamp.
            if(tag[i]==serial && (Math.abs(rawNs[i]-pts)<=1000L || Math.abs(rawUs[i]-pts)<=1L ||
                    Math.abs(graphUs[i]-pts)<=1L)){
                tag[i]=0;
                long scheduled=rawNs[i], gap=swapNs-scheduled;
                if(scheduled<=0 || gap>200000000L || gap< -200000000L){missing++;return;}
                videoCount++;
                swapGap[swapGapNext]=gap;swapGapNext=(swapGapNext+1)%swapGap.length;
                if(swapGapN<swapGap.length)swapGapN++;
                if(swapGapN>=8)percentiles();
                presentation.stamp(swapNs,now,4);
                pairs.frame(swapNs,rawUs[i],4,now);
                return;
            }
        }
        missing++;
    }
    private void percentiles(){
        long[] c=java.util.Arrays.copyOf(swapGap,swapGapN);
        java.util.Arrays.sort(c);
        swapP50=c[(c.length-1)/2];
        swapP95=c[Math.min(c.length-1,(int)Math.ceil(c.length*0.95)-1)];
    }
    /** Presented frames per second measured by the final swap hook; 0 until enough intervals. */
    public synchronized float presentedFps(){
        return presentation.durationNs<=0 || presentation.intervals<8 ? 0f :
            (float)(presentation.intervals*1.0e9/presentation.durationNs);
    }
    public synchronized void display(long token,long pts,long timeNs,int kind){
        if(token!=serial || generation<0 || !active || direct || !playing)return;
        eglCount++;
        for(int x=0;x<tag.length;x++){
            int i=(cursor+tag.length-1-x)%tag.length;
            if(tag[i]==serial && Math.abs(graphUs[i]-pts)<=1L){
                tag[i]=0;videoCount++;
                long now=timebase.now();
                presentation.stamp(timeNs,now,kind);
                pairs.frame(timeNs,rawUs[i],kind,now);return;
            }
        }
        missing++;
        if(kind==2)presentation.unmapped();
    }
    public synchronized void pair(long time,long audio,long video,long bracket,int route){
        long raw=audio-video;
        delivered=encoded?0:pcm.heardUs(audio);
        audio-=delivered;
        long now=timebase.now(),delta=audio-video;
        if(!active||generation<0||now<time||now-time>HeadPairs.MAX_AGE ||
          now-reportNs>500000000L || Math.abs(delta)>12000000L || route<1 || route>=CLOCK.length){
            rejected++;reset("incomparable_clocks");return;
        }
        if(lastPair>0 && (time<=lastPair || time-lastPair>HeadPairs.MAX_AGE || route!=source ||
            video<=lastVideo || audio<=lastAudio || Math.abs((video-lastVideo)-(time-lastPair)/1000L)>160000L)) {
            rejected++;reset("discontinuous_clocks");return;
        }
        source=route;gap=bracket;lastAudio=audio;lastVideo=video;lastPair=time;totalPairs++;
        drift=delta;
        if(phaseN==phase.length)phaseSum-=phase[phaseNext];else phaseN++;
        phase[phaseNext]=raw;phaseSum+=raw;phaseNext=(phaseNext+1)%phase.length;
        smoothUs=phaseSum/phaseN-delivered;
        // The renderer only publishes a measured pair. The player thread
        // consumes at most one new pair on each 125 ms pulse.
    }

    /** A one-call transaction on the application thread. The normal manual
     * setter always runs outside this scope, even for an identical value. */
    public synchronized boolean acceptAutomatic(int ms){
        if(issuing!=Thread.currentThread())return false;
        acknowledged=requested==ms && !encoded && pcm.available();
        return true;
    }
    private boolean dispatch(AudioSync.Pcm adapter,long outputGeneration,int delta,long now){
        if(outputGeneration!=serial || adapter==null || !pcm.available() || encoded ||
                phaseN<3 || Math.abs(smoothUs)<=Math.max(limits.deadbandUs,source==4?60000L:0L) ||
                Math.signum(delta)!=Math.signum(smoothUs))return false;
        // EMA can lag a slew already heard at the sink. Bound its delta to
        // the outstanding measured phase, never add it to queued audio.
        long remaining=Math.min(Math.abs(delta*1000L),Math.abs(smoothUs));
        long target=delivered+(delta>0?remaining:-remaining);
        if(target< -12000000L || target>12000000L)return false;
        requested=(int)Math.round(target/1000.0);
        issuing=Thread.currentThread();acknowledged=false;
        try {
            if(!adapter.addDelayMs(generation,requested) || !acknowledged ||
                    outputGeneration!=serial || !pcm.available())return false;
            hardUntil=now+limits.cooldownMs*1000000L;
            hardTarget=requested*1000L;
            return true;
        } finally {
            issuing=null;
        }
    }
    private void hold(String reason) {
        status=reason;speedCap=0;hardUntil=0;pcm.freeze();
    }
    private void actuate(JSONObject decision,long now){
        String reason=decision.optString("status","");
        if(!decision.has("suggested_audio_speed")){hold(reason);return;}
        if(encoded){hold("bitstream_observed");return;}
        if(!pcm.available()){hold(pcm.manualMs()!=0?"manual_priority":"pcm_unavailable");return;}
        if(reason.equals("adapter_error") || reason.equals("offset_rejected") ||
                reason.equals("offset_unavailable")){hold(reason);return;}
        // A compositor latch may precede actual scanout, and a scheduled release precedes
        // it by about one frame. Fine nudges stay off on these less precise clocks.
        if(Math.abs(smoothUs)<=limits.deadbandUs){hold("aligned");return;}
        if(source==3 && Math.abs(smoothUs)<=40000L){hold("latch_uncertain");return;}
        if(source==4 && Math.abs(smoothUs)<=60000L){hold("swap_clock_uncertain");return;}
        int sign=smoothUs>0 ? 1 : -1;
        boolean resync=now<hardUntil;
        double suggested=decision.optDouble("suggested_audio_speed",1.0);
        double change=resync ? limits.maxSpeed-1.0 : Math.abs(suggested-1.0);
        if(!resync && (change<=0.0001 || Math.signum(1.0-suggested)!=sign ||
                Math.abs(decision.optLong("ema_us",0L))<=limits.deadbandUs)){
            hold("confirming");return;
        }
        long dest=delivered+smoothUs-sign*limits.deadbandUs/5;
        if(resync)dest=sign>0 ? Math.min(hardTarget,dest) : Math.max(hardTarget,dest);
        long made=pcm.generatedUs();
        if(dest< -12000000L || dest>12000000L){hold("offset_limit");return;}
        if(sign*(dest-made)<500){hold("awaiting_playout");return;}
        // Real decoded PCM only. This bounded overlap/offset actuator is
        // distinct from a Sonic speed change and never changes video speed.
        speedCap=Math.min(change,limits.maxSpeed-1);
        pcm.aim(dest,speedCap,now);
        status=resync?"resync_slew":"tracking_pcm";
    }

    public synchronized JSONObject state(long gen,boolean eligible,long ms,float speed,boolean discontinuity)
            throws JSONException {
        return state(gen,eligible,ms,speed,discontinuity,null);
    }
    public synchronized JSONObject state(long gen,boolean eligible,long ms,float speed,boolean discontinuity,
                                          AudioSync.Pcm adapter) throws JSONException {
        LabBoot.Resolved boot=Arranque.current();
        return sample(gen,eligible,ms,speed,discontinuity,adapter,
                boot!=null && boot.labActive?boot.loaded.manifest:null,boot==null);
    }
    synchronized JSONObject sample(long gen,boolean eligible,long ms,float speed,boolean discontinuity,
                                   AudioSync.Pcm adapter,JSONObject manifest,boolean bootPending)
            throws JSONException {
        if(gen<0 || gen!=generation)return new JSONObject().put("status","stale_generation").put("applied",false);
        long now=timebase.now();
        boolean normal=Math.abs(speed-1f)<.001f;
        AvSyncGuard.Policy next=policy.livePolicy(manifest);
        if(discontinuity || eligible!=active || normal!=timed || limits!=next ||
                (reportNs>0 && now-reportNs>500000000L))
            reset(!eligible?"excluded":"waiting_for_outputs");
        long dt=reportNs==0?-1:now-reportNs;
        limits=next;reportNs=now;active=eligible;timed=normal;
        if(lastPair>0 && (now<lastPair || now-lastPair>HeadPairs.MAX_AGE))reset("stale_pair");
        boolean valid=lastPair>0 && lastPair!=sampledPair && active && playing;
        if(valid)sampledPair=lastPair;
        boolean pcmReady=!encoded && pcm.available();
        // Never turn a scheduled release, a duplicate or an extrapolation
        // into a measurement. Serial changes independently of channel id.
        JSONObject decision=policy.sample(manifest,serial,now,active && playing && normal,
                valid?new AudioSync.Output(serial,lastPair,lastAudio):null,
                valid?new AudioSync.Output(serial,lastPair,lastVideo):null,ms,pcmReady,
                adapter==null?null:(id,delta)->dispatch(adapter,id,delta,now));
        String policyStatus=decision.optString("status","");
        boolean queued="pcm_offset_applied".equals(policyStatus);
        if(queued)policyStatus="pcm_offset_queued";
        String boundary=status;
        if(!active || !playing)hold("excluded");
        else if(!normal)hold("playback_rate");
        else if(!valid)hold("no_paired_output_clocks");
        else if(limits==null)hold(bootPending?"boot_pending":"policy_unavailable");
        else if(ms<limits.starveMs)hold(ms<0?"unknown_buffer":"reserve_guard");
        else actuate(decision,now);
        boolean heard=valid && !encoded && pcm.manualMs()==0 && delivered!=0;
        return decision.put("generation",generation).put("output_generation",serial)
            .put("policy",limits==null?"unavailable":"lab4")
            .put("sample_ns",now).put("interval_ms",dt<0?JSONObject.NULL:dt/1.e6)
            .put("sample_in_range",dt<0?JSONObject.NULL:dt>=100000000L&&dt<=200000000L)
            .put("buffer_ms",ms).put("decision",policyStatus)
            .put("status",status).put("boundary",valid?JSONObject.NULL:boundary)
            .put("speed_status",encoded?"passthrough":"independent_speed_unavailable")
            .put("offset_method",pcmReady?"pcm_overlap":"unavailable")
            .put("offset_requested_ms",queued?requested:JSONObject.NULL)
            .put("present_clock",presentation.route==0?JSONObject.NULL:CLOCK[presentation.route])
            .put("present_intervals",presentation.intervals)
            .put("present_gt30",presentation.over30).put("present_gt60",presentation.over60)
            .put("present_duration_ns",presentation.durationNs).put("present_rejected",presentation.rejected)
            .put("audio_clock","media3_output_head").put("video_clock",CLOCK[source])
            .put("clock_base","CLOCK_MONOTONIC").put("direct",direct).put("callback",platformCallback)
            .put("egl_support",surfaceResult).put("egl_samples",eglCount).put("unmapped",missing)
            .put("audio_samples",audioCount).put("video_samples",videoCount).put("pairs",totalPairs)
            .put("swap_gap_p50_ms",swapGapN>=8?swapP50/1e6:JSONObject.NULL)
            .put("swap_gap_p95_ms",swapGapN>=8?swapP95/1e6:JSONObject.NULL)
            .put("presented_fps",presentedFps())
            .put("clock_uncertainty_ms",source==4?34:source==3?40:source==2?0:JSONObject.NULL)
            .put("rejected",rejected+pairs.rejected).put("pcm",pcmReady)
            .put("manual_ms",pcm.manualMs()).put("measured_ns",valid?lastPair:JSONObject.NULL)
            .put("audio_us",valid?lastAudio:JSONObject.NULL).put("video_us",valid?lastVideo:JSONObject.NULL)
            .put("bracket_us",valid?gap/1000L:JSONObject.NULL).put("drift_us",valid?drift:JSONObject.NULL)
            .put("phase_us",valid?smoothUs:JSONObject.NULL).put("max_rate_delta",speedCap)
            .put("offset_generated_ms",pcm.generatedUs()/1000.0)
            .put("offset_applied_ms",valid&&!encoded?delivered/1000.0:JSONObject.NULL)
            .put("applied",heard);
    }
}
