package cristal.voraz;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import androidx.media3.common.Format;
import androidx.media3.datasource.DataSource;
import androidx.media3.datasource.DataSource$Factory;
import androidx.media3.exoplayer.ExoPlayer;
import com.hfrc.ottnavigator.uhdextreme.playback.*;
import com.hfrc.ottnavigator.uhdextreme.net.TomaNet;
import java.io.*;
import java.util.concurrent.atomic.AtomicLong;
import org.json.JSONObject;

/** Entry points linked into build 90511 by build.py. All Android callbacks are generation scoped. */
public final class Wire implements Runnable {
    static volatile Wire current;
    private static final java.util.Set<Raw> retired=java.util.Collections.newSetFromMap(
        new java.util.WeakHashMap<Raw,Boolean>());
    private static volatile File dir;
    private static int permits=1;
    private static final Handler main=new Handler(Looper.getMainLooper());
    final AtomicLong received=new AtomicLong(),sent=new AtomicLong();
    private final AtomicLong extracted=new AtomicLong();
    private volatile long lastExtractionNs=-1;
    private static volatile JSONObject closedBook;
    private static volatile long closedGen=-1;
    public static JSONObject takeClosed(long gen){
        if(gen<0 || gen!=closedGen)return null;
        JSONObject result=closedBook;closedBook=null;closedGen=-1;return result;
    }
    public static long[] receipt(long gen,androidx.media3.datasource.DataSpec request){
        Wire w=active(gen);
        if(w==null||request==null)return null;
        Media m=w.media;
        return m==null?null:m.receipt(request);
    }
    public static void extracted(DataSource source,int count){
        Wire w=current;
        if(count>0 && w!=null && w.raw==source && !w.policy.closed){
            w.extracted.addAndGet(count);
            w.lastExtractionNs=SystemClock.elapsedRealtimeNanos();
        }
    }
    final Control policy;
    final Segments tasks;
    volatile Serial ts;
    volatile Raw raw;
    volatile Media media;
    private ExoPlayer player;
    private volatile long generation=-1;
    private long next,startedAt;
    private final long timelineId=SystemClock.elapsedRealtimeNanos();
    private Control.Book sampled;
    private long validQueue;
    private boolean requestInProgress;
    private String demandBasis="IDLE";
    private volatile int httpStatus;
    private int errors;
    static long now(){return SystemClock.elapsedRealtime();}
    public static void init(Context context){
        try { com.hfrc.ottnavigator.uhdextreme.playback.Flujo.prepare(context); }
        catch(RuntimeException | LinkageError ignored) { /* retry from Lab.init */ }
        try{
            File d=new File(context.getCacheDir(),"voraz-v1");
            if(d.isDirectory()||d.mkdir()){
                File[] stale=d.listFiles();
                if(stale!=null)for(File f:stale)if(f.getName().endsWith(".buf"))f.delete();
                dir=d;
            }
        }catch(RuntimeException ignored){dir=null;}
    }
    private Wire(int id){
        policy=new Control(id,permits);tasks=new Segments(policy,dir,received);
        policy.ledger.clock=new Control.Clock(){public long ns(){return SystemClock.elapsedRealtimeNanos();}};
        if(dir==null)policy.diskLimit("CACHE_UNAVAILABLE");
    }
    static int profile(){
        UhdReceiptProfile r=TomaDna.INSTANCE.getActive();
        if(r==null||(!Catalog.SHA.equals(r.getSha())&&
            !"6a9d08dc7e090d8ce8ce2b18730df7e4760a5c18a3aec00500c7797451df4f1f".equals(r.getSha())))return -1;
        String name=LabStore.INSTANCE.getCurrent();
        for(int i=0;i<Catalog.ID.length;i++)if(Catalog.ID[i].equals(name))return i;
        return 8;
    }
    public static void start(int slots){
        end();permits=Math.max(1,Math.min(4,slots));
        int id=profile();
        if(id<0)return;
        Wire w=new Wire(id);
        STEP=INITIAL_STEP;current=w;
        TomaNet.INSTANCE.setLevel(5);
        // One until the actual transport is known.
        TomaNet.INSTANCE.setParallel(1);
        TomaNet.INSTANCE.setAhead(2);
    }
    public static void end(){
        Wire w=current;if(w==null)return;
        synchronized(w){
            if(w.raw!=null)synchronized(retired){retired.add(w.raw);}
            w.policy.closed=true;current=null;
        }
        main.removeCallbacks(w);w.player=null;
        w.tasks.close();
        Serial s=w.ts;if(s!=null)s.close();
        try{
            JSONObject out=new JSONObject();
            out.put("v6_gen",w.generation).put("v6_event","CLOSE");
            w.audit(out,w.policy.ledger.snapshot(),0);
            closedBook=out;closedGen=w.generation;
            Log.i("VORAZ6",out.toString());
        }catch(Exception ignored){}
    }
    public static void pause(boolean paused){
        Wire w=current;if(w==null)return;
        w.policy.pause(paused);
        if(paused)w.tasks.cancelPending(false);
        Serial s=w.ts;if(s!=null)s.signal();
    }
    public static Object zapOwner(){return current;}
    // end() uses this same monitor before retiring a live reader. The comparison and
    // attach must be inseparable, even when the HTTP open completes after a zap.
    public static boolean attachFrom(Object lease, DataSource data){
        if(lease==null)return current==null;
        if(lease!=current)return false;
        synchronized(lease){
            if(lease!=current || ((Wire)lease).policy.closed)return false;
            if(data instanceof Raw && current.raw!=null && current.raw!=data)return false;
            attach(data);
            return true;
        }
    }
    public static void attach(DataSource data){
        Wire w=current;
        if(w==null||!(data instanceof Raw))return;
        synchronized(w){
            if(w!=current||w.policy.closed||w.raw!=null)return;
            synchronized(retired){retired.remove(data);}
            w.raw=(Raw)data;
            w.ts=new Serial(w.raw,w.policy,dir,w.received,w.sent);
            TomaNet.INSTANCE.setParallel(1);
        }
    }
    /** A secondary read may only take bytes staged by this very TS pump.
     * Return -1 for an unwrapped source, whose own available() still applies. */
    public static int readyBytes(DataSource data){
        Wire w=current;
        Serial s=w!=null&&w.raw==data?w.ts:null;
        return s==null?-1:s.readyBytes();
    }
    public static int read(Raw r,byte[] b,int off,int n)throws IOException{
        Wire w=current;
        Serial s=w!=null&&r==w.raw?w.ts:null;
        if(s!=null)return s.read(b,off,n);
        synchronized(retired){if(retired.contains(r))throw new InterruptedIOException("stale live reader");}
        return r.upstreamRead(b,off,n);
    }
    public static void detach(Raw r){
        Wire w=current;
        if(w!=null&&w.raw==r)synchronized(w){
            if(w.raw==r){synchronized(retired){retired.add(r);} Serial s=w.ts;w.ts=null;w.raw=null;if(s!=null)s.close();}
        }
    }
    public static DataSource$Factory wrap(DataSource$Factory original){
        Wire w=current;
        if(w==null)return original;
        Media m=new Media(w,original);w.media=m;
        TomaNet.INSTANCE.setParallel(w.policy.permits);
        return m;
    }
    public static void status(int code){
        if(code!=401&&code!=403&&code!=407&&code!=429)return;
        Wire w=current;if(w==null)return;
        w.httpStatus=code;w.policy.block(now(),"HTTP_"+code,true);
        TomaNet.INSTANCE.setLevel(1);TomaNet.INSTANCE.setParallel(1);TomaNet.INSTANCE.setAhead(0);
        w.tasks.cancelPending(false);
        Serial s=w.ts;if(s!=null)s.signal();
    }
    public static void retryGuard() throws IOException{
        Segments.Job j=Segments.auxiliary.get();
        if(j!=null&&!j.claimed)throw new InterruptedIOException("No speculative retries");
    }
    public static boolean permit(){
        Segments.Job j=Segments.auxiliary.get();
        return j==null||j.claimed||(!j.cancelled&&burst());
    }
    private static final com.hfrc.ottnavigator.uhdextreme.net.Step INITIAL_STEP =
        new com.hfrc.ottnavigator.uhdextreme.net.Step(4,6.0,0.0);
    public static volatile com.hfrc.ottnavigator.uhdextreme.net.Step STEP=INITIAL_STEP;
    /** Called once at Flujo.begin on the application thread. Make the selected
     * profile available before the first request. Do not sample the outgoing player. */
    public static void bind(long gen){
        Wire w=current;
        if(w==null || gen<0)return;
        synchronized(w){
            if(w==current && !w.policy.closed && w.generation<0)w.generation=gen;
        }
    }
    private static Wire active(long gen){
        Wire w=current;
        return w!=null&&gen>=0&&w.generation==gen&&!w.policy.closed?w:null;
    }
    public static long timeline(long gen){
        Wire w=active(gen);return w==null?-1:w.timelineId;
    }
    public static long sentBytes(long gen){
        Wire w=active(gen);return w==null?-1:w.sent.get();
    }
    /** Returns a bounded refill lead for the current generation, in milliseconds. */
    public static int visual(long gen,int activeMode,long processedFrames,long submitNs,long textureBytes,
                             long playableMs,long declaredBps,float fps){
        Wire w=active(gen);if(w==null)return 0;
        synchronized(w.policy){
            if(active(gen)!=w)return 0;
            return w.policy.visual(now(),activeMode,processedFrames,submitNs,textureBytes,playableMs,declaredBps,fps);
        }
    }
    public static int delivery(long gen){
        Wire w=active(gen);
        if(w==null||w.policy.denied||w.policy.paused||now()-w.policy.observedAt()>1750)return 0;
        return w.policy.flow;
    }
    /** One hand-off request to the existing retry owner. Never open a connection here. */
    public static boolean takeRecovery(long gen){
        Wire w=active(gen);
        return w!=null&&w.ts!=null&&w==current&&w.policy.take(now());
    }
    public static void restore(long gen){
        Wire w=active(gen);if(w==null)return;
        int i=w.policy.profile;
        w.policy.configure(Catalog.GOAL[i],2*Catalog.GOAL[i],Catalog.BASE[i]);
        w.policy.tune(Catalog.REFILL,Catalog.MARGIN,Catalog.FACTOR,0);
        if(w==current)STEP=INITIAL_STEP;
    }
    public static void configure(long gen,int targetS,int maxS,int prefetch){
        Wire w=active(gen);if(w==null)return;
        w.policy.configure(targetS,maxS,prefetch);
    }
    public static void tune(long gen,int refillS,double margin,double factor,double abr){
        Wire w=active(gen);if(w==null)return;
        if(w.policy.tune(refillS,margin,factor,abr)&&w==current &&
           (STEP.getFactor()!=factor||STEP.getMargin()!=abr)){
            STEP=new com.hfrc.ottnavigator.uhdextreme.net.Step(4,factor,abr);
        }
    }
    public static int maxMs(int original){
        Wire w=current;
        if(w!=null&&!w.policy.closed)return (int)(w.policy.max()*1000);
        int i=profile();
        return i<0?original:Catalog.GOAL[i]*2000;
    }
    public static boolean liveAtTarget(long ramUs){
        Wire w=current;
        return w!=null && !w.policy.closed && ramUs>=1000000L*w.policy.target();
    }
    public static boolean engaged(){return current!=null;}
    public static boolean filled(){
        Wire w=current;
        return w!=null && w.policy.full && !w.policy.denied && !w.policy.limited && !w.policy.closed;
    }
    public static boolean burst(){
        Wire w=current;
        return w!=null&&w.policy.burst(now());
    }
    public static boolean lockVariant(){
        Wire w=current;
        return w!=null && !w.policy.denied && !w.policy.closed;
    }
    public static int horizon(int ordinary,int segmentMs){
        Wire w=current;
        if(w==null||!w.policy.burst(now())||segmentMs<=0)return ordinary;
        return (int)Math.ceil(w.policy.gap()*1000/segmentMs);
    }
    public static void observe(ExoPlayer ex,long gen){
        Wire w=current;if(w==null)return;
        if(w.player!=ex||w.generation!=gen){
            if(gen<w.generation)return;
            w.policy.clearFlow();w.sampled=null;
            if(w.generation!=gen)w.policy.taken=false;
            w.player=ex;w.generation=gen;
            main.removeCallbacks(w);w.startedAt=now();w.next=w.startedAt;w.run();
        }
    }
    public void run(){
        if(this!=current || policy.closed || player==null)return;
        try{tick(player);}
        catch(RuntimeException e){
            errors++;policy.clearFlow();policy.block(now(),"SAMPLE_ERROR",false);
            tasks.cancelPending(false);
            if(errors<=3)Log.w("VORAZ6","sample="+e.getClass().getSimpleName());
        }finally{
            if(this==current&&!policy.closed){
                long instant=now();
                long interval=policy.pollMs(instant,startedAt);
                next+=interval;
                // Suppress catch-up ticks after UI stalls. Do not spend a poll on
                // a window that the rate estimator would reject as too short.
                next=Math.max(next,instant+Math.max(1L,Catalog.PERIOD/2));
                main.postDelayed(this,next-instant);
            }
        }
    }
    private void tick(ExoPlayer ex){
        long at=now();Serial s=ts;Media m=media;
        boolean isSerial=s!=null;
        boolean paused=!ex.getPlayWhenReady();
        if(paused!=policy.paused)pause(paused);
        int idx=profile();
        if(idx<0){end();return;}
        if(idx!=policy.profile){
            tasks.cancelPending(false);
            policy.retarget(idx);STEP=INITIAL_STEP;
        }
        long pos=Math.max(0L,ex.getCurrentPosition());
        long bound=ex.getBufferedPosition();
        double memory=.001*Math.max(0,Math.min(ex.getTotalBufferedDuration(),bound<=pos?0:bound-pos));
        if(m!=null&&!paused&&!isSerial){
            m.publish(ex,ex.getVideoFormat(),at);
            if(policy.permits==1){policy.edge=true;if(!policy.denied)policy.cause="HOST_SERIAL";}
        }
        Segments.Queue queue=isSerial?null:tasks.inventory();
        Control.Book book=policy.ledger.snapshot();
        validQueue=isSerial?book.pending:Math.min(book.pending,queue.bytes);
        double stored=isSerial?validQueue/(125000.0*policy.rate):queue.seconds;
        int playback=ex.getPlaybackState();
        requestInProgress=isSerial&&s.wanted();
        // A background pump alone is not loader demand. Buffering is a demand for media.
        boolean active=!paused&&!ex.isPlayingAd()&&ex.getPlaybackSuppressionReason()==0;
        demandBasis=!active?"SUPPRESSED":playback==2?"BUFFERING":playback!=3?"IDLE":
            requestInProgress?"READ":ex.isLoading()?"LOADING":
            sampled!=null&&book.served>sampled.served?"SERVED":
            ex.isPlaying()&&policy.progressed&&memory<=.75?"LOW_PLAYABLE":"IDLE";
        boolean wanted=active&&!"IDLE".equals(demandBasis);
        Format f=ex.getVideoFormat();
        double track=f==null?0:Math.max(0,f.averageBitrate>0?f.averageBitrate:f.bitrate)*1e-6;
        double peak=f==null?0:Math.max(0,f.peakBitrate)*1e-6;
        boolean busy=isSerial?s.loading():tasks.live()>0;
        int count=isSerial?1:tasks.live();
        policy.sample(at,book.received,book.served,pos,memory,stored,busy,count,track,peak,wanted);
        sampled=book;
        if(isSerial)s.signal();
        tasks.poll(at);
        if(policy.burst(at)){
            TomaNet.INSTANCE.setLevel(5);
            TomaNet.INSTANCE.setParallel(policy.parallel(at,isSerial));
            TomaNet.INSTANCE.setAhead(policy.ahead());
        }
        if(filled()){
            TomaNet.INSTANCE.setParallel(isSerial?1:policy.permits);
            TomaNet.INSTANCE.setAhead(0);
        }
        if(policy.denied){TomaNet.INSTANCE.setLevel(1);TomaNet.INSTANCE.setParallel(1);}
        JSONObject out=new JSONObject();report(out);Log.i("VORAZ6",out.toString());
    }
    private static void mark(JSONObject out,String key,Control.Mark mark)throws Exception{
        out.put("v6_t_"+key+"_ns",mark.ns<0?JSONObject.NULL:Long.valueOf(mark.ns));
        if(mark.ns>=0)out.put("v6_"+key+"_id",mark.id)
            .put("v6_"+key+"_seq",mark.seq<0?JSONObject.NULL:Long.valueOf(mark.seq))
            .put("v6_"+key+"_from",mark.start).put("v6_"+key+"_until",mark.end);
    }
    private void audit(JSONObject out,Control.Book book,long queue)throws Exception{
        if(lastExtractionNs>=0)out.put("v6_extractor_bytes",extracted.get())
            .put("v6_t_extractor_ns",lastExtractionNs);
        out.put("v6_timeline_id",timelineId)
           .put("v6_received_bytes",book.received).put("v6_delivered_bytes",book.served)
           .put("v6_stored_bytes",book.stored).put("v6_pending_bytes",book.pending)
           .put("v6_queue_bytes",queue).put("v6_disk_bytes",book.disk)
           .put("v6_inflight_bytes",book.inflight).put("v6_discarded_bytes",book.discarded)
           .put("v6_discard_events",book.discardEvents).put("v6_balance_bytes",book.balance())
           .put("v6_rejection",httpStatus==0?JSONObject.NULL:Integer.valueOf(httpStatus));
        mark(out,"recv",book.recv);mark(out,"store",book.store);mark(out,"serve",book.serve);
    }
    private static void visualReport(JSONObject out,Control c,long now)throws Exception{
        synchronized(c){
            c.expireVisual(now);
            out.put("v6_visual_at_ms",c.visualAt<0?JSONObject.NULL:Long.valueOf(c.visualAt))
               .put("v6_visual_window_ms",c.visualWindow).put("v6_visual_mode",c.visualMode)
               .put("v6_visual_frames",c.visualFrames).put("v6_visual_submit_ns",c.visualSubmit)
               .put("v6_visual_texture_est_bytes",c.visualTextures).put("v6_visual_playable_ms",c.visualPlayable)
               .put("v6_visual_declared_bps",c.visualDeclared).put("v6_visual_fps",(double)c.visualFps)
               .put("v6_visual_cost_ratio",c.visualCost).put("v6_visual_drain_ms",c.visualDrain)
               .put("v6_visual_lead_ms",c.visualLead).put("v6_visual_extra_mbps",c.visualExtra)
               .put("v6_visual_state",c.visualState).put("v6_base_required_mbps",c.baseRequired())
               .put("v6_required_mbps",c.desired()).put("v6_gap_mbps",c.missing);
        }
    }
    public static void report(JSONObject out){
        Wire w=current;if(w==null)return;Control c=w.policy;long n=now();
        if(c.burst(n)){
            TomaNet.INSTANCE.setAhead(c.ahead());
            TomaNet.INSTANCE.setParallel(c.parallel(n,w.ts!=null));
        }
        try{
            visualReport(out,c,n);
            out.put("v6_ahead",c.ahead()).put("voraz_build",90524).put("v6_gen",w.generation).put("v6_monotonic_ms",n)
               .put("v6_utc_ms",System.currentTimeMillis()).put("v6_profile",Catalog.ID[c.profile])
               .put("v6_target_s",c.target()).put("v6_max_s",c.max()).put("v6_burst",c.burst(n))
               .put("v6_factor",c.factor(n)).put("v6_margin",c.abr(n)).put("v6_cause",c.cause)
               .put("v6_ram_s",c.ram).put("v6_cache_s",c.disk).put("v6_reserve_s",c.reserve)
               .put("v6_rate_mbps",c.rate).put("v6_rate_origin",c.source)
               .put("v6_smoothed_mbps",c.smooth<0?JSONObject.NULL:Double.valueOf(c.smooth))
               .put("v6_peak_mbps",c.peak).put("v6_sustained_mbps",c.sustained())
               .put("v6_input_mbps",c.delivered<0?JSONObject.NULL:Double.valueOf(c.delivered))
               .put("v6_refill_mbps",c.refill())
               .put("v6_target_mb",c.target()*c.rate/8).put("v6_missing_mb",c.gap()*c.rate/8)
               .put("v6_gb_h",c.rate*.45).put("v6_low_disk",c.limited).put("v6_edge",c.edge)
               .put("v6_connections",w.ts!=null?1:w.tasks.live()).put("v6_ts_serial",w.ts!=null)
               .put("v6_limit",c.parallel(n,w.ts!=null)).put("v6_empty_ms",c.drainedMs<0?JSONObject.NULL:Long.valueOf(c.drainedMs))
               .put("v6_sample_ms",c.observedAt()).put("v6_position_ms",c.positionMs).put("v6_end_ms",c.endMs)
               .put("v6_end_delta_ms",c.endDeltaMs).put("v6_inventory_est_s",c.inventory)
               .put("v6_output_mbps",c.output<0?JSONObject.NULL:Double.valueOf(c.output))
               .put("v6_demand",c.demand).put("v6_demand_basis",w.demandBasis).put("v6_waiting_read",w.requestInProgress)
               .put("v6_flow",c.flow).put("v6_flow_state",c.state)
               .put("v6_no_growth_ms",c.noGrowthMs).put("v6_no_delivery_ms",c.noDeliveryMs)
               .put("v6_recovery_ready",w.ts!=null&&c.ready(n)).put("v6_recovery_taken",c.taken);
            out.put("v6_refill_gap_ms",c.refillGapMs());
            Serial lane=w.ts;
            if(lane!=null){
                out.put("v6_ts_ram_cap",lane.hotCapacity())
                   .put("v6_ts_ram_peak",lane.hotHigh())
                   .put("v6_ts_ram_staged",lane.hotReceived())
                   .put("v6_ts_ram_sent",lane.hotServed())
                   .put("v6_ts_disk_staged",lane.diskReceived());
            }
            if(w.sampled!=null)w.audit(out,w.sampled,w.validQueue);
        }catch(Exception ignored){}
    }
}
