package cristal.krystal;
import java.util.Arrays;

/** Android-independent, single render-thread state. Time samples only from valid GPU queries. */
final class Governor {
    static final int NORMAL=0,CLEAN=1,SPORT=2,DETAIL=3,MAX=4,AUTO=5,LIVE=6;
    static final int LENGTH=6*128*2*2*3*128;
    static final long RAM=134217728L;
    static final boolean AUTO_RELEASED=Pins.AUTO;
    private final long[] costs=new long[48], scratch=new long[48];
    private int samples, next, pending=-1, stable;
    int mask, pressure;
    long p95=-1, limit=-1;
    String reason="NORMAL";
    static long bytes(int w,int h,int ow,int oh){
        if(w<=0||h<=0||ow<w||oh<h||ow>3840||oh>2160)return Long.MAX_VALUE;
        // 2 Media3 output frames + input + overhead + 16 MiB + metering allowance
        return ((w*(long)h+2L*ow*oh)*9L+1)/2+16777216L+262144L;
    }
    static boolean can(int w,int h,int ow,int oh){
        return w<=3840 && h>=350 && h<=2160 && bytes(w,h,ow,oh)<=RAM;
    }
    static int lookup(byte[] table,int mode,int flags,int up,int warm,int tier,int prev){
        if(table==null||table.length!=LENGTH||mode<0||mode>5||flags<0||flags>127||
            up<0||up>1||warm<0||warm>1||tier<0||tier>2||prev<0||prev>127)return 0;
        int index=(((((mode*128+flags)*2+up)*2+warm)*3+tier)*128+prev);
        return table[index]&255;
    }
    static long bound(float fps,long inherited){
        if(!(fps>=1&&fps<=240))return 0;
        long x=(long)(800000000.0/fps);
        if(fps>=59) x=Math.min(13300000L,x);
        else if(fps>=29) x=Math.min(26000000L,x);
        return Math.min(x,inherited);
    }
    void reset(){
        samples=next=stable=pressure=mask=0;pending=-1;p95=limit=-1;reason="RESET";
    }
    int stop(String why){pending=-1;stable=mask=0;reason=why;return 0;}
    void measure(Long ns){
        if(ns==null||ns<=0||ns>2000000000L){samples=next=0;p95=-1;return;}
        costs[next]=ns;next=(next+1)%costs.length;
        if(samples<costs.length)samples++;
        if(samples>=12){
            System.arraycopy(costs,0,scratch,0,samples);
            Arrays.sort(scratch,0,samples);
            p95=scratch[(samples*95+99)/100-1];
        }
    }
    // The scene determines which corrections are useful. Runtime sensor readings
    // are reported unchanged and cannot turn the visual operator off.
    static int liveMask(int mask,int flags,int thermal,int tier,float fps) {
        int allow=1|2|4|8|16;
        if((flags&8)!=0)allow&=~4;
        if((flags&16)!=0||!AUTO_RELEASED)allow&=~1;
        if((flags&2)==0)allow&=~2;
        return mask&allow;
    }
    int decide(byte[] table,int mode,int scene,boolean cut,boolean up,
               int thermal,boolean healthy,boolean fit,float fps,long inherited){
        limit=bound(fps,inherited);
        if(mode==NORMAL)return stop("NORMAL");
        if(!healthy)return stop("CONTOUR_WAIT_SCENE");
        if(mode==AUTO&&(!AUTO_RELEASED||(scene&64)==0))return stop("AUTO_CONTOUR");
        if(mode==CLEAN&&(scene&16)!=0)return stop("TURF_CONTOUR");
        // The quality row is selected independently of capacity, read-ahead, FPS and timer.
        int target=lookup(table,mode==LIVE?MAX:mode,scene,up?1:0,0,0,mask);
        if(mode==LIVE){
            mask=liveMask(mask,scene,thermal,0,fps);
            target=liveMask(target,scene,thermal,0,fps);
        }
        if(target>127||((target&48)==48)||((target&32)!=0&&mode!=DETAIL)||
           ((target&64)!=0&&mode!=SPORT))return stop("MASK_INVALID");
        if(target!=pending){pending=target;stable=1;}else if(stable<12)stable++;
        // No empty warmup. Dampen transitions between two already-active masks.
        if(mask==0||cut||stable>=12)mask=target;
        reason=mask!=0?"LUT":"CONTOUR_BASE";
        return mask;
    }
}
