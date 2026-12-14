package com.hfrc.ottnavigator.uhdextreme.playback;

/** Read-only PTS measurement. The elapsed clock only invalidates stale samples. */
public final class SignalWindow {
    private long previous=-1, started=-1, last=-1;
    private int count;
    private double rate;
    public synchronized void reset() {
        previous=started=last=-1; count=0; rate=0;
    }
    public synchronized void frame(long pts,long now) {
        if(pts<0 || now<0) { reset(); return; }
        if(previous<0 || now<last || now-last>1500 || pts<=previous) {
            reset(); previous=started=pts; last=now; return;
        }
        long duration=pts-previous;
        if(duration<4000 || duration>100000 ||
           (count>0 && Math.abs(duration-(previous-started)/(double)count)>1100)) {
            count=0; rate=0; started=pts;
        } else {
            count++;
            long span=pts-started;
            if(count>=16 && span>=1000000) {
                rate=count*1000000d/span;
                // Bound history without throwing away the cadence at a window boundary.
                if(span>=6000000) {
                    count/=2; started=pts-Math.round(count*1000000d/rate);
                }
            }
        }
        previous=pts; last=now;
    }
    public synchronized double observed(long now) {
        return last<0 || now<last || now-last>1500 ? 0 : rate;
    }
    public static boolean multiple(double fps,double hz) {
        if (!(fps>=10 && fps<=240 && hz>=10 && hz<=500)) return false;
        int n=(int)Math.round(hz/fps);
        return n>=1 && Math.abs(n*fps-hz)<0.005;
    }
}
