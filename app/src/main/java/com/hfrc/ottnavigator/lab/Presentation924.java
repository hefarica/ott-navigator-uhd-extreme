package com.hfrc.ottnavigator.lab;

/** Called under OutputClocks' monitor. No I/O, allocations or frame scheduling.
 * Current channel totals survive output resets, but no interval spans a reset. */
public final class Presentation924 {
    private long after,previous;
    long intervals,over30,over60,durationNs,rejected;
    int route;
    void begin(long now){
        intervals=over30=over60=durationNs=rejected=0;route=0;
        reset(now);
    }
    void reset(long now){previous=0;after=now;}
    void unmapped(){rejected++;previous=0;}
    void stamp(long ns,long now,int source){
        // Exclude EGL composition latch, scheduled release and callback arrival.
        if(source!=1 && source!=2 && source!=4){previous=0;return;}
        if(ns<=0 || ns<after || ns>now || now-ns>250000000L || ns<=previous){
            unmapped();return;
        }
        if(previous!=0 && route==source){
            long delta=ns-previous;
            intervals++;durationNs+=delta;
            if(delta>30000000L)over30++;
            if(delta>60000000L)over60++;
        }
        route=source;previous=ns;
    }
}
