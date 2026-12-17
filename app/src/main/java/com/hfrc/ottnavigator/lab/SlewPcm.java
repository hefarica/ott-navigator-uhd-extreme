package com.hfrc.ottnavigator.lab;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Time correction on decoded 16-bit PCM. Add/remove short waveform segments
 * at a correlated overlap, with one shared splice across channels. Never write
 * silence or change the player speed for automatic adjustments.
 * Only the playback thread edits PCM. Commands, history and format changes
 * share a short monitor. No callbacks into the player while holding it.
 */
public final class SlewPcm {
    private static final int N=512;
    private final long[] when=new long[N], correction=new long[N];
    private int latest,rate;
    private long frames, start=-1, inputPts=-1, issued, credit, base;
    private volatile long targetUs, expires;
    private volatile int ppm;
    private volatile long producedUs;
    private volatile int manual;
    private volatile int ready;
    public synchronized void format(int sampleRate){
        ready=0; freeze(); rate=sampleRate;
        frames=issued=credit=producedUs=base=0; latest=0;
        start=inputPts=-1; ready=sampleRate;
    }
    public void input(long pts) { inputPts=pts; }
    public synchronized boolean available(){return ready>0 && manual==0 && start>=0;}
    public int manualMs(){return manual;}
    public synchronized void manual(int value){ if(manual!=value){manual=value;freeze();} }
    public synchronized long generatedFrames(){return issued;}
    public long generatedUs(){return producedUs;}
    public synchronized void freeze(){expires=0;ppm=0;targetUs=producedUs;}
    public synchronized void aim(long microseconds,double speedDelta,long now){
        if(!available()) return;
        targetUs=Math.max(-12000000L,Math.min(12000000L,microseconds));
        ppm=(int)Math.min(30000L,Math.max(0L,Math.round(speedDelta*1.e6)));
        expires=now+250000000L;
    }
    // Delay which has *reached* the sink clock, not just a request in a queue.
    public synchronized long heardUs(long head){
        int k=Math.min(latest,N);
        for(int i=0;i<k;i++){
            int n=(latest-1-i)&(N-1);
            if(when[n]<=head) return correction[n];
        }
        return base;
    }
    private void record(long us,long delta){
        int i=latest&(N-1);
        if(latest>=N)base=correction[i];
        when[i]=us;correction[i]=delta;latest++;
    }
    // All changes are bounded by the LAB speed budget accumulated in frames.
    public synchronized int plan(ByteBuffer in,int channels,long now){
        if(rate<=0 || channels<1 || channels>8 || inputPts<0)return 0;
        if(start<0)start=inputPts;
        int n=in.remaining()/(2*channels);
        long old=frames; frames+=n;
        if(manual!=0 || now>=expires || ppm==0 || n<32){credit=0;return 0;}
        long want=targetUs*rate/1000000L-issued;
        if(want==0){credit=0;return 0;}
        credit=Math.min((long)rate*8000L,credit+(long)n*ppm);
        int sign=want>0?1:-1;
        int cap=(int)Math.min(Math.min(Math.abs(want),credit/1000000L),Math.min(rate/125,n/3));
        if(cap<Math.min(Math.abs(want), Math.min(n/4,Math.max(4,rate/300))))return 0;
        int shift=sign*best(in,channels,n,cap,sign);
        credit-=(long)Math.abs(shift)*1000000L;
        long outAt=start+(old+issued+n/2)*1000000L/rate;
        issued+=shift; producedUs=issued*1000000L/rate;
        record(outAt,producedUs);
        return shift;
    }
    private static int best(ByteBuffer b,int ch,int n,int cap,int sign){
        b.order(ByteOrder.LITTLE_ENDIAN);
        int stride=2*ch, c=b.position()+stride*(n/2);
        int answer=cap;
        long best=Long.MAX_VALUE;
        for(int d=cap;d>=Math.max(1,cap/2);d-=Math.max(1,cap/42)){
            long score=0;
            for(int j=-5;j<=5;j++){
                int i=c+stride*(j*Math.max(1,n/48));
                for(int a=0;a<Math.min(ch,2);a++){
                    int diff=b.getShort(i+2*a)-b.getShort(i-stride*sign*d+2*a);
                    score+=(long)diff*diff;
                }
            }
            if(score<best){best=score;answer=d;}
        }
        return answer;
    }
    public static void write(ByteBuffer input,ByteBuffer out,int ch,int change){
        if(change==0){out.put(input);return;}
        input.order(ByteOrder.LITTLE_ENDIAN); out.order(ByteOrder.LITTLE_ENDIAN);
        int p=input.position(),end=input.limit(),stride=ch*2,n=(end-p)/stride;
        int width=Math.max(2,n/4),begin=(n-width)/2;
        input.limit(p+begin*stride);
        out.put(input);input.limit(end);
        for(int f=0;f<width;f++){
            int i=p+(begin+f)*stride;
            for(int c=0;c<ch;c++,i+=2){
                int left=input.getShort(i),right=input.getShort(i-stride*change);
                out.putShort((short)(left+((long)(right-left)*(f+1))/(width+1)));
            }
        }
        input.position(p+(begin+width-change)*stride);
        out.put(input);
    }
}
