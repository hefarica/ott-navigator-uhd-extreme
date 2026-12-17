package cristal.voraz;

/** All counters use decimal Mbps and monotonic milliseconds. Missing throughput is not a zero sample. */
public final class Control {
    // Inventory is transport-only. The playable window is never enlarged by payload in a file.
    interface Clock { long ns(); }
    static final class Mark {
        long id=-1,seq=-1,start,end,ns=-1;
        void set(Cursor cur,long from,long to,long stamp){
            id=cur.id;seq=cur.seq;start=from;end=to;ns=stamp;
        }
        void copy(Mark m){id=m.id;seq=m.seq;start=m.start;end=m.end;ns=m.ns;}
    }
    /** Last completed operation per stage, ranges [start,end) local to a transfer. */
    static final class Cursor {
        final long id,seq;
        long rx,tx,pending,disk,inflight,recvNs=-1,storeNs=-1,serveNs=-1;
        private Cursor(long id,long number){this.id=id;this.seq=number;}
    }
    static class Book {
        long received,stored,served,pending,inflight,disk,discarded,discardEvents;
        final Mark recv=new Mark(),store=new Mark(),serve=new Mark();
        long balance(){return received-served-pending-inflight-discarded;}
    }
    /** No source identifier, payload, address, headers or filename. Lock never covers IO. */
    static final class Ledger extends Book {
        private long streams;
        Clock clock=new Clock(){public long ns(){return System.nanoTime();}};
        synchronized Cursor open(long seq){return new Cursor(++streams,seq);}
        synchronized void receive(Cursor x,int n){
            if(n<=0)return;
            received+=n;inflight+=n;x.inflight+=n;
            recv.set(x,x.rx,x.rx+n,x.recvNs=clock.ns());x.rx+=n;
        }
        synchronized void stage(Cursor x,int n,boolean file){
            stored+=n;pending+=n;x.pending+=n;inflight-=n;x.inflight-=n;
            if(file){disk+=n;x.disk+=n;}
            store.set(x,x.rx-n,x.rx,x.storeNs=clock.ns());
        }
        synchronized void serve(Cursor x,int n,boolean fromQueue){
            serve(x,n,fromQueue,fromQueue);
        }
        // Serial may have a RAM prefix and a younger disk suffix simultaneously.
        synchronized void serve(Cursor x,int n,boolean fromQueue,boolean file){
            if(n<=0)return;
            if(fromQueue){
                long fromDisk=file?Math.min(n,x.disk):0;
                disk-=fromDisk;x.disk-=fromDisk;
                pending-=n;x.pending-=n;
            }else{inflight-=n;x.inflight-=n;}
            served+=n;serve.set(x,x.tx,x.tx+n,x.serveNs=clock.ns());x.tx+=n;
        }
        synchronized void discard(Cursor x){
            long drop=x.inflight+x.pending;
            if(drop>0){discarded+=drop;discardEvents++;}
            pending-=x.pending;inflight-=x.inflight;disk-=x.disk;
            x.inflight=x.pending=x.disk=0;
        }
        synchronized long[] receipt(Cursor x){
            return new long[]{x.id,x.seq,x.rx,x.tx,x.recvNs,x.storeNs,x.serveNs};
        }
        synchronized Book snapshot(){
            Book q=new Book();
            q.received=received;q.stored=stored;q.served=served;q.pending=pending;
            q.inflight=inflight;q.disk=disk;q.discarded=discarded;q.discardEvents=discardEvents;
            q.recv.copy(recv);q.serve.copy(serve);q.store.copy(store);
            return q;
        }
    }
    final Ledger ledger=new Ledger();
    public volatile int profile;
    private volatile int goal,ceiling,base,refillSeconds=Catalog.REFILL;
    private volatile double margin=Catalog.MARGIN,factor=Catalog.FACTOR,abrMargin=0;
    volatile long positionMs,endMs,endDeltaMs,noGrowthMs,noDeliveryMs;
    volatile int flow;
    volatile boolean demand,taken,progressed;
    volatile String state="INIT";
    volatile double output=-1,inventory;
    private boolean wasPaused;
    private long prevEnd,quietEnd=-1,quietStart=-1,delayedSince=-1;
    synchronized void configure(int target,int max,int count){
        if(target<3||target>180||max<target||max>360||count<1||count>64)return;
        if(target==goal&&max==ceiling&&count==base)return;
        resetVisual();goal=target;ceiling=max;base=count;updateReserve(ram,disk);
    }
    synchronized boolean tune(int seconds,double steady,double prefetch,double abr){
        if(seconds<1||seconds>3600||!(steady>=0&&steady<=5)||
           !(prefetch>=1&&prefetch<=10)||!(abr>=0&&abr<=1))return false;
        refillSeconds=seconds;margin=steady;factor=prefetch;abrMargin=abr;return true;
    }
    private void defaults(int index){
        goal=Catalog.GOAL[index];ceiling=goal*2;base=Catalog.BASE[index];
        tune(Catalog.REFILL,Catalog.MARGIN,Catalog.FACTOR,0);
    }
    synchronized void clearFlow(){
        resetVisual();last=-1;accBytes=0;accTime=0;delivered=output=smooth=-1;
        demand=progressed=false;state="INIT";flow=0;noGrowthMs=noDeliveryMs=0;
        quietStart=delayedSince=quietEnd=-1;endDeltaMs=0;
    }
    synchronized void pause(boolean value){
        if(paused!=value){paused=value;clearFlow();if(value)state="PAUSED";}
    }
    long observedAt(){return last;}
    synchronized boolean ready(long now){
        return !taken&&!closed&&!paused&&!denied&&now>=cooldown&&last>=0&&now>=last&&now-last<=1750
            &&demand&&progressed&&flow>=2&&ram<=3.5
            &&(noGrowthMs>=5000 || (ram<=.75&&noDeliveryMs>=1800));
    }
    synchronized boolean take(long now){
        if(!ready(now))return false;
        taken=true;return true;
    }
    /** Compare the moving position plus the playable duration, not either in isolation. */
    private void progress(long now,long dt,long media,long incoming,boolean wanted,boolean valid){
        flow=0;demand=wanted&&!paused&&!closed&&!denied;
        endDeltaMs=valid?endMs-prevEnd:0;
        if(!valid||!demand){
            if(!valid)progressed=false;
            quietStart=delayedSince=quietEnd=-1;noDeliveryMs=noGrowthMs=0;
            state=closed?"CLOSED":paused?"PAUSED":denied?"DENIED":!wanted?"IDLE":"BASELINE";
            return;
        }
        if(positionMs>previousPosition+30)progressed=true;
        if(media>0||ram>=target()||(incoming==0&&disk<=0))delayedSince=-1;
        else if(delayedSince<0)delayedSince=last;
        noDeliveryMs=delayedSince<0?0:now-delayedSince;
        if(quietStart<0){quietStart=last;quietEnd=prevEnd;}
        // At most 20% of real time is being added to the playable endpoint. Tolerate small jitter.
        if(endMs-quietEnd>120+(now-quietStart)/5){
            quietStart=now;quietEnd=endMs;
        }
        noGrowthMs=now-quietStart;
        if(noGrowthMs>=1800&&noDeliveryMs>=1800){
            flow=3;state="QUEUE_NOT_SERVED";
        }else if(noGrowthMs>=3800&&media>0){
            flow=2;state="SERVED_NO_GROWTH";
        }else if(noGrowthMs>=1800){
            flow=1;state=media==0&&incoming==0&&disk<=0?"NO_INPUT":"DRAIN";
        }else state="MOVING";
    }
    public final int permits;
    public volatile boolean paused, closed, limited, denied, edge, full;
    public volatile long cooldown;
    public volatile int extra;
    public volatile double rate, delivered=-1, smooth=-1, reserve, ram, disk, peak, missing;
    public volatile long drainedMs=-1;
    public volatile String source="nominal", cause="OPEN";
    private volatile long last=-1;
    private long previousWire, previousSent, previousPosition, lastBusy;
    private double previousBuffer, accTime;
    private long accBytes;
    private int shortage, sufficient;
    public int ahead(){
        if(denied||paused||limited||full||closed||edge)return 0;
        if(delivered<0 || delivered<rate || reserve<target()*.3)return 10;
        return delivered<desired()?6:2;
    }
    private final double[] byN={-1,-1,-1,-1};
    public Control(int index,int permit) {
        profile=index;defaults(index);
        permits=Math.max(1,Math.min(Catalog.MAX,permit));
        rate=Catalog.RATE[index];
        extra=permits-1;
    }
    public synchronized void retarget(int i){
        profile=i;defaults(i);clearFlow();rate=Catalog.RATE[i];source="nominal";last=-1;
        full=false;extra=permits-1;accTime=0;accBytes=0;
        delivered=smooth=-1;shortage=sufficient=0;
        java.util.Arrays.fill(byN,-1);
    }
    public double target(){return goal;}
    public double max(){return ceiling;}
    public double gap(){return Math.max(0,target()-inventory);}
    public double refill(){return rate*(1+gap()/refillSeconds);}
    public double sustained(){return rate*(1+margin);}
    public double baseRequired(){return Math.max(peak,Math.max(sustained(),refill()));}
    public double desired(){return baseRequired()+visualExtra;}

    // Visual work is local. The only extra network budget is compressed media to
    // restore earlier, within the existing target. Texture bytes never enter it.
    long visualAt=-1,visualWindow,visualFrames,visualSubmit,visualTextures,visualPlayable,
         visualDeclared,visualDrain;
    int visualMode=-1,visualLead;
    float visualFps;
    double visualCost;
    volatile double visualExtra;
    String visualState="BASELINE";
    private void resetVisual(){
        visualAt=-1;visualMode=-1;visualWindow=visualFrames=visualSubmit=visualTextures=0;
        visualPlayable=visualDeclared=visualDrain=0;visualFps=0;visualCost=0;
        baseline("BASELINE");
    }
    private int baseline(String reason){
        visualState=reason;visualLead=0;visualExtra=0;
        missing=delivered<0?0:Math.max(0,baseRequired()-delivered);
        return 0;
    }
    synchronized void expireVisual(long now){
        if(visualLead==0)return;
        if(closed||paused||denied||limited||edge||now<cooldown)baseline("BLOCKED");
        else if(now<visualAt||now-visualAt>1750||last<0||now-last>1750)baseline("STALE");
        else if(!demand||flow>=2||gap()<=0)baseline("HOLD");
    }
    /** Deltas for one visual window, and an instantaneous estimate of resident textures.
     * Returns a lead in ms for the existing loader. No retry or connection is issued here. */
    synchronized int visual(long now,int mode,long frames,long submitNs,long textures,long playableMs,
                            long declaredBps,float fps){
        long dt=visualAt<0?0:now-visualAt;
        long loss=visualAt<0?0:visualPlayable-playableMs;
        boolean sameMode=visualMode==mode;
        visualAt=now;visualMode=mode;visualWindow=Math.max(0,dt);
        visualFrames=Math.max(0,frames);visualSubmit=Math.max(0,submitNs);
        visualTextures=Math.max(0,textures);visualPlayable=Math.max(0,playableMs);
        visualDeclared=declaredBps>0&&declaredBps<=1000000000L?declaredBps:0;
        visualFps=fps>0&&fps<=1000?fps:0;
        visualDrain=dt>0&&dt<3500?Math.max(0,loss):0;
        visualCost=dt>0?Math.min(1,visualSubmit/(dt*1e6)):0;
        if(mode<0||mode>6||frames<0||submitNs<0||playableMs<0)return baseline("INVALID");
        if(paused||closed||denied||limited||edge||now<cooldown)return baseline("BLOCKED");
        if(frames==0||submitNs==0)return baseline("NO_WORK");
        if(dt<100||dt>=3500||!sameMode||last<0||now<last||now-last>1750)return baseline("BASELINE");
        if(!demand||!progressed||delivered<0)return baseline("IDLE");
        // If the delivery queue is blocked, adding traffic would not restore playback.
        if(flow>=2||noDeliveryMs>=1800||gap()<=0||playableMs>=1000*target())return baseline("HOLD");
        if(visualDrain<=Math.max(20,dt/10)||visualDrain>2*dt+500)return baseline("STABLE");
        double compressed="nominal".equals(source)?visualDeclared*1e-6:rate;
        if(!(compressed>0&&compressed<=1000))return baseline("UNKNOWN_RATE");
        // Scale the measured loss by the fraction of the interval spent submitting
        // filtered output. Keep at least 250 ms of the one-second refill hysteresis.
        int lead=(int)Math.min(750,Math.min(1000*gap(),Math.ceil(visualCost*visualDrain)));
        if(lead<=0)return baseline("HOLD");
        visualLead=lead;visualExtra=compressed*lead/(1000.0*refillSeconds);
        visualState="ADVANCE";
        updateReserve(ram,disk);
        missing=Math.max(0,desired()-delivered);
        return lead;
    }
    public long bytes(double secs){return Math.max(0L,(long)Math.ceil(rate*125000.0*secs));}
    public boolean burst(long now){return !closed&&!paused&&!denied&&!limited&&!edge&&!full&&now>=cooldown;}
    public double factor(long now){return burst(now)?factor:3.5;}
    public double abr(long now){return burst(now)?abrMargin:.35;}
    public int parallel(long now,boolean ts){return ts||!burst(now)?1:1+Math.min(permits-1,extra);}
    public int batch(){return (int)Math.ceil(base*factor);}
    public synchronized void block(long now,String why,boolean terminal){
        baseline("BLOCKED");denied|=terminal;
        cooldown=Math.max(cooldown,now+12000);
        cause=why;
        extra=0;
        shortage=sufficient=0;
    }
    public synchronized void diskLimit(String why){
        baseline("BLOCKED");limited=true;
        cause=why;
        extra=0;
    }
    // Plan the next refill after 1/24th of the target (250..500 ms).
    // Visual work may bring that forward further, never below 250 ms.
    public long pollMs(long now,long start){
        if(now<start || now-start>=6000 || paused || closed || denied || limited || now<cooldown ||
           full || !demand || flow>=2)return Catalog.PERIOD;
        // Revisit the first manifest and the initial playable deficit sooner.
        // The sampler itself rejects windows shorter than half a period.
        return Math.max(250L,(Catalog.PERIOD+1L)/2);
    }
    public int refillGapMs(){
        int gap=Math.max(250,Math.min(500,goal*1000/24));
        return Math.max(250,gap-visualLead);
    }
    public synchronized void updateReserve(double seconds,double queued){
        ram=Math.max(0,seconds);
        disk=Math.max(0,queued);
        reserve=ram;inventory=ram+disk;
        if(inventory>=target()) {if(visualLead>0)baseline("FULL");full=true;if(!limited&&!denied)cause="FULL";extra=0;}
        else if(full && inventory<=target()-.001*refillGapMs()) {full=false;if(!limited&&!denied){extra=permits-1;cause="REFILL";}}
    }
    public synchronized void sample(long now,long wire,long sent,long position,double inMemory,
                             double queued,boolean loading,int connections,double track,double declaredPeak) {
        sample(now,wire,sent,position,inMemory,queued,loading,connections,track,declaredPeak,loading);
    }
    synchronized void sample(long now,long wire,long sent,long position,double inMemory,
                      double queued,boolean loading,int connections,double track,double declaredPeak,boolean wanted){
        long dt=now-last;
        if(wasPaused!=paused){clearFlow();wasPaused=paused;}
        peak=Math.max(0,declaredPeak);
        if(last>=0 && dt<Catalog.PERIOD/2 && dt>=0)return;
        if(track>0 && track<=1000 && "nominal".equals(source)){
            rate=track;source="format";
        }
        boolean valid=last>=0 && dt>0 && dt<3500 && wire>=previousWire && sent>=previousSent &&
            position>=previousPosition && position-previousPosition<=2*dt+500 && !paused;
        if(visualLead>0&&(!valid||!wanted||inMemory>=previousBuffer||now-visualAt>1750))
            baseline(valid?"HOLD":"STALE");
        positionMs=position;endMs=position+Math.round(1000*inMemory);
        updateReserve(inMemory,queued);
        progress(now,dt,sent-previousSent,wire-previousWire,wanted,valid);
        output=valid?(sent-previousSent)*.008/dt:-1;
        if(valid) {
            double span=(position-previousPosition)/1000.0+inMemory-previousBuffer;
            long media=sent-previousSent;
            if(demand && span>.02 && span<60){
                accTime+=span;accBytes+=media;
                if(accTime>=2 && accBytes>0){
                    double measured=accBytes*8e-6/accTime;
                    if(measured>.03 && measured<1000){
                        rate="media".equals(source)?rate*.7+measured*.3:measured;
                        source="media";
                    }
                    accTime=0;accBytes=0;
                }
            }else{accTime=0;accBytes=0;}
            // Network delivery is independent of the decoder's media rate.
            delivered=(wire-previousWire)*.008/dt;
            if(loading || wire>previousWire){
                smooth=smooth<0?delivered:.6*delivered+.4*smooth;
                if(connections>0&&connections<=4)byN[connections-1]=smooth;
                lastBusy=now;
            }
        }else {accTime=0;accBytes=0;delivered=-1;smooth=-1;}
        last=now;previousPosition=position;previousBuffer=inMemory;previousSent=sent;previousWire=wire;
        prevEnd=endMs;
        if(!demand&&delivered==0){delivered=-1;smooth=-1;}
        expireVisual(now);
        missing=delivered<0?0:Math.max(0,desired()-delivered);
        drainedMs=delivered>=0&&delivered<rate?(long)(1000*reserve/(1-delivered/rate)):-1;
        if(flow>0)drainedMs=(long)(1000*ram);
        if(!burst(now)||!demand)return;
        if(extra==0 && permits>1)extra=permits-1;
        if(!loading && (now-lastBusy>1500 || wire==0))return;
        if(delivered>=0 && (delivered<rate || smooth<desired())){
            sufficient=0;
            shortage++;
            // Escalate immediately if the reserve is draining. Never multiply G by the number of workers.
            if(delivered<rate || reserve<target()*.3 || shortage>=2)extra=permits-1;
            else extra=Math.min(permits-1,extra+1);
            cause=delivered<rate?"DEFICIT":"REFILL";
        }else if(delivered>=0){
            shortage=0;
            sufficient++;
            cause="FILL";
            if(sufficient>=3 && reserve>=.85*target() && extra>1){
                // Test one fewer helper only with surplus. Roll back on the next short window.
                if(byN[extra-1]>=desired() || smooth>=1.25*desired()){
                    extra--;sufficient=0;
                }
            }
        }
    }
}
