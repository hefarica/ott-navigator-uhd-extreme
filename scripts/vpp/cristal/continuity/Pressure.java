package com.hfrc.ottnavigator.uhdextreme.playback;

import java.util.WeakHashMap;

/** F4 only. The existing renderer owns the 80% limit and the thermal ceiling.
 * A step back up needs real samples, with a new clean minute per restored step. */
public final class Pressure {
    private static final WeakHashMap<Object,Pressure> budgets=new WeakHashMap<>();
    private static Pressure of(Object owner) {
        Pressure p=budgets.get(owner);
        if(p==null) { p=new Pressure(); budgets.put(owner,p); }
        return p;
    }
    private long start=-1,last=-1,one=-1;
    public static synchronized void reset(Object owner) { budgets.remove(owner); }
    public static synchronized int drops(Object owner,int count,long now) {
        if (count<=0) return count;
        Pressure p=of(owner);
        p.start=-1;
        // Two isolated losses within the same pressure window count as a burst.
        if (count==1 && p.one>=0 && now>=p.one && now-p.one<=1500) {
            p.one=-1;
            return 2;
        }
        p.one=count==1 ? now : -1;
        return count;
    }
    public static synchronized void sample(Object owner, Long cost, long limit, long now) {
        Pressure p=of(owner);
        if (cost==null || cost<=0 || limit<=0 || cost>limit) p.start=-1;
        else if(p.start<0 || now<p.last || now-p.last>2000) p.start=now;
        p.last=now;
    }
    public static synchronized boolean allow(Object owner,long now) {
        Pressure p=of(owner);
        if (p.start<0 || now-p.start<60000 || now<p.last || now-p.last>2000) return false;
        p.start=now;
        return true;
    }
}
