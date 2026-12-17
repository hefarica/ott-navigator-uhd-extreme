package com.hfrc.ottnavigator.lab;

/** Pure mode selection. The caller supplies only actual display modes, not a
 * list of arbitrary refresh rates. Keep fractional broadcast rates distinct. */
public final class Cadence924 {
    private Cadence924(){}
    public static final int NEVER=0, SEAMLESS=1, ANY=2;
    public static final class Mode {
        public final int id,width,height;
        public final float hz;
        public final boolean seamless;
        public Mode(int id,int width,int height,float hz,boolean seamless) {
            this.id=id;this.width=width;this.height=height;this.hz=hz;this.seamless=seamless;
        }
    }
    public static boolean valid(float fps) {
        return fps>=12f && fps<=120.1f; // comparisons reject NaN and infinity
    }
    public static boolean same(float a,float b) {
        // Below the 23.976/24 gap, including at multiples of 23.976.
        return a>0f && b>0f && Math.abs(a-b)<=Math.max(.006f,Math.min(a,b)*.0003f);
    }
    public static boolean fits(float fps,float hz) {
        if(!valid(fps) || hz<=0f)return false;
        int multiple=Math.round(hz/fps);
        return multiple>=1 && multiple<=10 && same(multiple*fps,hz);
    }
    /** A null result means release any previous request. The current mode
     * takes priority if already compatible, even when a lower multiple exists. */
    public static Mode select(float fps,Mode current,Mode[] available,int policy){
        if(!valid(fps) || current==null || policy==NEVER || current.width<=0 || current.height<=0)return null;
        if(fits(fps,current.hz))return current;
        Mode best=null;
        for(Mode m:available){
            if(m==null || m.id<=0 || m.width!=current.width || m.height!=current.height ||
                    !fits(fps,m.hz) || (!m.seamless && policy!=ANY))continue;
            if(best==null || (m.seamless && !best.seamless) ||
                    (m.seamless==best.seamless && m.hz<best.hz))best=m;
        }
        return best;
    }
    /** Two consecutive observations suppress one-off rates while zapping. */
    public static final class Stable {
        private float previous;
        public void reset(){previous=0f;}
        public boolean observe(float fps){
            boolean ok=valid(fps)&&same(previous,fps);
            previous=valid(fps)?fps:0f;
            return ok;
        }
    }
}
