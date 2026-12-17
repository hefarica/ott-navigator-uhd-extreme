package com.hfrc.ottnavigator.lab;

import java.io.StringWriter;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONObject;

/** Uses production HeadPairs, OutputClocks, AudioSync, guard, PCM and trace.
 * Only the timestamps, PCM content, controller, Android bootstrap and EGL
 * callbacks are synthetic. No playback or device results are inferred. */
public final class AvSync924Test {
    static int checks;
    static void ok(boolean cond,String why){
        ++checks;if(!cond)throw new AssertionError(why);
    }
    static JSONObject lab;
    static JSONObject fixture() throws Exception{
        JSONObject av=new JSONObject().put("alpha",.10).put("cooldown_ms",5000)
            .put("deadband_ms",15).put("hard_hold_ms",2000).put("hard_ms",400)
            .put("max_audio_speed",1.03).put("min_change_gap_ms",500)
            .put("soft_limit_ms",120).put("stable_frames_before_change",30)
            .put("starve_guard_ms",1000).put("step",.01);
        return new JSONObject().put("_meta",new JSONObject().put("apk_policy",
                new JSONObject().put("playback",new JSONObject().put("av_sync",av))));
    }
    static String status(JSONObject o){return o.optString("status","missing");}
    static long us(JSONObject o){return o.optLong("drift_us",Long.MIN_VALUE);}
    static final long G=90524, T=1_000_000_000L, STEP=125_000_000L;
    static AudioSync.Output out(long gen,long time,long media){
        return new AudioSync.Output(gen,time,media);
    }
    static void policyChecks()throws Exception{
        AudioSync sync=new AudioSync();
        AvSyncGuard.Policy p=sync.livePolicy(lab);
        ok(p!=null,"LAB policy");
        ok(p.deadbandUs==15000&&p.softLimitUs==120000&&p.hardUs==400000,"thresholds");
        ok(p.cooldownMs==5000&&p.hardHoldMs==2000&&p.starveMs==1000,"timing");
        ok(p.maxSpeed==1.03&&p.step==.01&&p.alpha==.10&&p.stableFrames==30&&p.minChangeGapMs==500,"gradient");
        long v=2_000_000;
        var good=out(G,T,v);
        ok(status(sync.sample(lab,G,T,true,null,good,1000,true,null)).equals("no_paired_output_clocks"),"missing");
        ok(status(sync.sample(lab,G,T,true,out(G-1,T,v),good,1000,true,null)).equals("incomparable_clocks"),"generation");
        ok(status(sync.sample(lab,G,T,true,out(G,T-1,v),good,1000,true,null)).equals("incomparable_clocks"),"same instant only");
        ok(status(sync.sample(lab,G,T+250_000_001L,true,good,good,1000,true,null)).equals("incomparable_clocks"),"stale");
        ok(status(sync.sample(lab,G,T-1,true,good,good,1000,true,null)).equals("incomparable_clocks"),"future");
        ok(status(sync.sample(lab,G,T,false,good,good,1000,true,null)).equals("excluded"),"paused");
        ok(status(sync.sample(lab,G,T,true,good,good,-1,true,null)).equals("unknown_buffer"),"negative buffer");
        ok(status(sync.sample(lab,G,T,true,out(G,T,v+12_000_001L),good,1000,true,null)).equals("outside_pcm_range"),"12s limit");
        ok(us(sync.sample(lab,G,T,true,out(G,T,v+15000),good,1000,true,null))==15000,"deadband exact");
        ok(status(sync.sample(lab,G,T,true,good,good,1000,true,null)).equals("discontinuous_clocks"),"duplicate");
        ok(status(sync.sample(null,G,T,true,good,good,1000,true,null)).equals("policy_unavailable"),"closed when invalid");
        ok(status(sync.sample(lab,G,T,true,good,good,1000,true,null)).equals("observed"),"reactivation");
        for(int sign:new int[]{1,-1}){
            AvSyncGuard guard=new AvSyncGuard(p);
            for(int n=0;n<100;n++){
                var x=guard.onSample(v,v+sign*15000L,1000,125L*n,false);
                ok(x.audioSpeed==1.0&&!x.hardResync,"exact deadband");
            }
            guard=new AvSyncGuard(p);
            for(int n=0;n<40;n++){
                var x=guard.onSample(v,v+sign*65000L,1000,125L*n,false);
                if(n<30)ok(x.audioSpeed==1.0,"stability gate");
                else ok(Math.abs(x.audioSpeed-(1-sign*.03))<1.e-6,"speed clamp");
            }
            guard=new AvSyncGuard(p);
            for(int n=0;n<=16;n++){
                var x=guard.onSample(v,v+sign*121000L,1000,125L*n,false);
                ok(x.hardResync==(n==16),"2s sustained");
            }
            guard=new AvSyncGuard(p);
            ok(!guard.onSample(v,v+sign*401000L,999,0,false).hardResync,"starve");
            for(int n=0;n<=40;n++){
                var x=guard.onSample(v,v+sign*401000L,1000,125L*n,false);
                ok(x.hardResync==(n==0||n==40),"5s cooldown");
                if(x.hardResync)ok(x.audioOffsetUs==sign*401000L,"offset direction");
            }
            guard=new AvSyncGuard(p);
            for(int n=0;n<80;n++)
                ok(guard.onSample(v,v+sign*80000L,1000,125L*n,true).audioSpeed==1.0,"passthrough speed");
        }
    }
    static final class Rig {
        long now=T, pts=20_000_000L, decoder;
        final OutputClocks clocks=new OutputClocks(()->now);
        final ByteBuffer input=ByteBuffer.allocate(4800);
        final ByteBuffer output=ByteBuffer.allocate(6000);
        final boolean direct;
        int requests, requested;
        long buffer=1000;
        boolean accept=true;
        final AudioSync.Pcm adapter=(gen,ms)->{
            ok(gen==G&&Math.abs(ms)<=12000,"controller args");
            requests++;requested=ms;
            return accept && clocks.acceptAutomatic(ms);
        };
        Rig(boolean direct,boolean encoded)throws Exception{
            this.direct=direct;
            clocks.begin(G,direct);decoder=clocks.videoOpen();
            clocks.outputFormat(encoded);
            clocks.pcm.format(encoded?0:48000);
            clocks.playing(true);
            JSONObject first=sample();
            ok(status(first).equals("no_paired_output_clocks")&&first.isNull("drift_us"),"before output");
        }
        JSONObject sample()throws Exception{
            return clocks.sample(G,true,buffer,1.0f,false,adapter,lab,false);
        }
        void frame(long delta){
            pts+=25000L;
            now+=25_000_000L;
            long head=pts+delta;
            if(clocks.pcm.manualMs()==0){
                input.clear();output.clear();
                clocks.pcm.input(head);
                int n=clocks.pcm.plan(input,2,now);
                SlewPcm.write(input,output,2,n);
            }
            // 40 fps fixture: bracket each video presentation with real input samples.
            long shown=now-4_000_000L;
            clocks.audio(head-3000,shown-3_000_000L);
            if(direct)clocks.rendered(decoder,pts,shown);
            else{
                long stamp=(pts-2_000_000L)*1000;
                clocks.release(decoder,pts,stamp);
                clocks.display(clocks.token(),stamp/1000,shown,2);
            }
            clocks.audio(head+3000,shown+3_000_000L);
        }
        JSONObject tick(long delta)throws Exception{
            for(int i=0;i<5;i++)frame(delta);
            JSONObject row=sample();
            ok(row.optBoolean("sample_in_range",false)&&row.optDouble("interval_ms",-1)==125.0,"125 ms fixture");
            ok(row.optString("policy","").equals("lab4")&&!row.optString("decision","").equals("policy_unavailable"),"policy active");
            return row;
        }
    }
    static void wiring()throws Exception{
        for(boolean direct:new boolean[]{true,false}){
            Rig r=new Rig(direct,false);
            var x=r.tick(5000);
            ok(us(x)==5000,"bracket interpolation");
            ok(x.optString("video_clock","").equals(direct?"codec_surface":"egl_present"),"actual route");
            ok(status(r.sample()).equals("no_paired_output_clocks"),"don't reuse pair");
            long serial=x.optLong("output_generation",0);
            for(int i=0;i<4;i++)r.frame(5000);
            r.now+=251_000_000L;
            var stale=r.sample();
            ok(stale.isNull("drift_us")&&stale.optLong("output_generation",0)>serial,"stale invalidated");
            r.clocks.reset("stream_change");
            ok(r.sample().isNull("drift_us"),"explicit reset");
            ok(status(r.clocks.sample(G+1,true,1000,1.0f,false,r.adapter,lab,false)).equals("stale_generation"),"channel owner");
            r.clocks.end();
            ok(status(r.sample()).equals("stale_generation"),"ended");
        }
        Rig b=new Rig(true,true);
        var encoded=b.tick(520000);
        ok(status(encoded).equals("bitstream_observed")&&b.requests==0&&encoded.isNull("offset_applied_ms"),"no passthrough PCM");
        ok(encoded.optString("decision","").equals("offset_unavailable"),"offset absence explicit");
        Rig m=new Rig(true,false);
        m.clocks.manual(45);
        ok(status(m.tick(550000)).equals("manual_priority")&&m.requests==0,"manual priority");
        Rig starve=new Rig(true,false);
        starve.buffer=999;
        ok(status(starve.tick(550000)).equals("reserve_guard")&&starve.requests==0,"starve gate");
        starve.buffer=1000;
        ok(status(starve.tick(550000)).equals("resync_slew")&&starve.requests==1,"starve recovery");
        Rig rejected=new Rig(true,false);rejected.accept=false;
        ok(status(rejected.tick(550000)).equals("offset_rejected"),"controller unavailable");
        for(int sign:new int[]{1,-1}){
            Rig r=new Rig(true,false);
            JSONObject queued=r.tick(sign*620000L);
            ok(queued.optString("decision","").equals("pcm_offset_queued"),"queued");
            ok(!queued.optBoolean("applied",true)&&queued.optDouble("offset_applied_ms",-1)==0.0,"queue is not audible");
            ok(r.requested==sign*620&&r.clocks.pcm.manualMs()==0,"transient absolute");
            ok(!r.clocks.acceptAutomatic(620),"no stale transaction");
            for(int i=1;i<=40;i++){
                var x=r.tick(sign*620000L);
                ok(r.requests==(i==40?2:1),"controller cooldown");
                if(i>2)ok(x.optBoolean("applied",false),"heard");
            }
            ok(Math.abs(r.requested-sign*620)<=1,"no double count got "+r.requested);
            r.clocks.manual(18);
            long before=r.clocks.pcm.generatedUs();
            ok(status(r.tick(sign*620000L)).equals("manual_priority")&&before==r.clocks.pcm.generatedUs(),"manual preempts");
        }
    }
    static void convergence()throws Exception{
        for(int sign:new int[]{1,-1}){
            Rig r=new Rig(sign==1,false);
            long[] steady=new long[240];
            int absent=0;
            long first=0;
            for(int i=0;i<360;i++){
                // Synthetic deterministic jitter ±0.3 ms, initial error ±92 ms.
                JSONObject row=r.tick(sign*92000L+(i*97%601)-300);
                if(i==0)first=us(row);
                if(us(row)==Long.MIN_VALUE)absent++;
                if(i>=120)steady[i-120]=Math.abs(us(row));
                ok(row.optString("speed_status","").equals("independent_speed_unavailable"),"do not claim Sonic");
                ok(row.optDouble("max_rate_delta",0)<=.0300001,"max rate");
            }
            Arrays.sort(steady);
            long p95=steady[(int)Math.ceil(.95*steady.length)-1];
            long p99=steady[(int)Math.ceil(.99*steady.length)-1];
            System.out.println("JVM SYNTHETIC n=360 warmup=120 steady=240 interval_ms=125 first_us="+first+
                " p95_abs_us="+p95+" p99_abs_us="+p99+" missing_pairs="+absent);
            ok(absent==0&&p95<15000,"steady-state synthetic P95");
        }
    }
    static void trace()throws Exception{
        Path tmp=Files.createTempDirectory(Path.of(System.getProperty("java.io.tmpdir")),"av924-");
        try{
            ArrayDeque<Runnable> tasks=new ArrayDeque<>();List<String> logs=new ArrayList<>();
            AvTrace trace=new AvTrace(tasks::addLast,tmp::toFile,logs::add,600);
            for(int i=0;i<200;i++)trace.offer(new JSONObject().put("tipo","av_sync").put("index",i));
            ok(logs.isEmpty()&&tasks.size()==1,"worker only");
            ok(trace.dropped()==72,"bounded queue");
            while(!tasks.isEmpty())tasks.removeFirst().run();
            ok(logs.size()==128&&trace.errors()==0&&trace.rotations()>0,"drain");
            ok(Files.exists(tmp.resolve("Cristal-923-Flujo.jsonl")),"private file");
            StringWriter export=new StringWriter();trace.export(export);
            ok(export.toString().contains("\"index\":199"),"latest exported");
            ok(export.toString().lines().allMatch(s->s.startsWith("{")&&s.endsWith("}")),"complete lines");
            Rig r=new Rig(true,false);
            String line=r.tick(5000).toString();
            ok(line.length()<3900&&!line.contains("://")&&!line.contains("token")&&!line.contains("password"),"numeric closed trace");
        }finally{
            Files.deleteIfExists(tmp.resolve("Cristal-923-Flujo.jsonl"));
            Files.deleteIfExists(tmp.resolve("Cristal-923-Flujo.jsonl.1"));
            Files.deleteIfExists(tmp);
        }
    }
    public static void main(String[] args)throws Exception{
        if(args.length>0){
            lab=JSONObject.class.getConstructor(String.class).newInstance(Files.readString(Path.of(args[0])));
            System.out.println("policy_source=lab-4.json");
        }else{
            lab=fixture();
            System.out.println("policy_source=fixture");
        }
        policyChecks();wiring();convergence();trace();
        System.out.println("PASS AvSync924Test checks="+checks);
    }
}
