package com.hfrc.ottnavigator.lab;
public final class Presentation924Test {
    static int checks;
    static void ok(boolean value,String label){checks++;if(!value)throw new AssertionError(label);}
    public static void main(String[] args) {
        Presentation924 p=new Presentation924();
        long t=1000000000L;
        p.begin(t);
        p.stamp(t,t,3);t+=50000000L;p.stamp(t,t,3);
        ok(p.intervals==0&&p.route==0,"latch excluded");
        for(int source:new int[]{1,2}){
            p.begin(t);
            p.stamp(t,t,source);
            long elapsed=0;
            for(int i=0;i<1500;i++){
                long delta=i%5==0?33333333L:16666667L;
                elapsed+=delta;t+=delta;
                p.stamp(t,t+5000000L,source);
                ok(p.intervals==i+1&&p.durationNs==elapsed,"actual timestamp only");
            }
            ok(p.over30==300&&p.over60==0,"50/60 fixture");
            p.reset(t);
            t+=150000000L;p.stamp(t,t,source);
            ok(p.intervals==1500,"no reset crossing");
            t+=30000000L;p.stamp(t,t,source);
            ok(p.intervals==1501&&p.over30==300,"strict >30");
            t+=60000000L;p.stamp(t,t,source);
            ok(p.intervals==1502&&p.over30==301&&p.over60==0,"strict >60");
            t+=60000001L;p.stamp(t,t,source);
            ok(p.intervals==1503&&p.over30==302&&p.over60==1,"slow");
            p.stamp(t,t,source);
            p.stamp(t+1,t,source);
            p.stamp(t,t+250000001L,source);
            ok(p.rejected==3&&p.intervals==1503,"duplicate future stale");
            t+=500000000L;p.stamp(t,t,source);
            p.unmapped();t+=40000000L;p.stamp(t,t,source);
            ok(p.intervals==1503&&p.rejected==4,"unmapped");
            p.begin(t);
            ok(p.intervals==0&&p.over30==0&&p.over60==0&&p.durationNs==0&&p.rejected==0,"generation");
        }
        System.out.println("PASS Presentation924Test checks="+checks);
    }
}
