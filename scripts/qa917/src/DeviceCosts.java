package cristal.krystal;
import java.util.Arrays;

/** Measured steady state P95 by mask for this GL context and size.
 * Only count a completed draw once. Ignore the three old timer slots on a transition. */
final class DeviceCosts {
    final long[][] rings=new long[128][24];
    final int[] counts=new int[128];
    private final long[] work=new long[24];
    private int last=-1,stable;
    void clear(){Arrays.fill(counts,0);last=-1;stable=0;}
    void accept(int mask,Long ns){
        if(mask!=last){last=mask;stable=0;}
        if(ns==null||ns<=0){stable=0;return;}
        if(++stable<=3)return;
        rings[mask][counts[mask]++%24]=ns;
    }
    long p95(int mask){
        int count=Math.min(24,counts[mask]);if(count<12)return -1;
        System.arraycopy(rings[mask],0,work,0,count);Arrays.sort(work,0,count);
        return work[(count*95+99)/100-1];
    }
}
