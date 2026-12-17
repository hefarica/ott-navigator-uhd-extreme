package com.hfrc.ottnavigator.lab;

/**
 * Times in this class are CLOCK_MONOTONIC / System.nanoTime only. Both tracks
 * keep renderer PTS (Media3's absolute offset included). A callback's delivery
 * time, total frame counters, Player.currentPosition and scheduled release times
 * are never substituted for presentation times. Called under the owner's lock.
 */
public final class HeadPairs {
    public interface Consumer { void pair(long ns, long audioUs, long videoUs, long bracketNs, int route); }
    static final long MAX_AGE = 400_000_000L, MAX_GAP = 250_000_000L;
    static final int N=128, M=32;
    private final long[] at=new long[N], ap=new long[N], vt=new long[M], vp=new long[M];
    private final int[] source=new int[M];
    private int pos, count, first, pending;
    private long lastV=-1, lastPts=-1, since;
    public long rejected, samples;
    private final Consumer sink;
    public HeadPairs(Consumer consumer) { sink=consumer; }
    public void reset(long cutoff) {
        pos=count=first=pending=0;
        lastV=lastPts=-1; since=cutoff;
    }
    public void head(long t,long pts) {
        if(t<since || pts<0 || pts>Long.MAX_VALUE/4) return;
        if(count>0) {
            int last=(pos+N-1)%N;
            long dt=t-at[last], dp=pts-ap[last];
            if(dt<=0 || dp==0) return;
            if(dp<0 || dt>MAX_GAP || Math.abs(dp-dt/1000)>20000+dt/5000) {
                rejected++; reset(t);
            }
        }
        at[pos]=t; ap[pos]=pts; pos=(pos+1)%N; count=Math.min(count+1,N); drain(t);
    }
    public void frame(long t,long pts,int kind,long now) {
        if(t<since || t<=lastV || pts<=lastPts || pts<0 || pts>Long.MAX_VALUE/4 ||
           t>now || now-t>MAX_AGE || kind<=0) {rejected++; return;}
        if(pending==M){ first=(first+1)%M; pending--; rejected++; }
        int index=(first+pending++)%M;
        vt[index]=t; vp[index]=pts; source[index]=kind;
        lastV=t;lastPts=pts;drain(now);
    }
    private void drain(long now) {
        while(pending>0 && count>=2) {
            int j=first;
            long t=vt[j];
            int end=(pos+N-1)%N;
            if(at[end]<t && now-t<=MAX_AGE) break;
            first=(first+1)%M;pending--;
            if(now-t>MAX_AGE || t<at[(pos+N-count)%N]){rejected++;continue;}
            int i=end;
            for(int k=1;k<count;k++){
                int prev=(i+N-1)%N;
                if(at[prev]<=t && t<=at[i]){
                    long gap=at[i]-at[prev],step=ap[i]-ap[prev];
                    if(gap>0 && gap<=MAX_GAP && step>0 && Math.abs(step-gap/1000)<=8000+gap/5000) {
                        long head=ap[prev]+Math.round((t-at[prev])*(double)step/gap);
                        samples++;sink.pair(t,head,vp[j],gap,source[j]);
                    } else rejected++;
                    break;
                }
                i=prev;
            }
        }
    }
}
