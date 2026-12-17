package com.hfrc.ottnavigator.lab;
import java.nio.*;
import java.util.*;

public final class PruebaAv {
 static long checks;
 static void ok(boolean x,String m){checks++;if(!x)throw new AssertionError(m);}
 static final class Capture implements HeadPairs.Consumer {
     long calls,a,v,at,width;
     public void pair(long ns,long au,long vi,long widthNs,int kind){
         calls++;a=au;v=vi;at=ns;width=widthNs;
     }
 }
 static void pairs(){
     Capture c=new Capture();HeadPairs p=new HeadPairs(c);
     final long t=2700000000000L,base=1000000000000L;
     p.reset(t);
     p.head(t,base);p.head(t+10000000L,base+10000);
     p.frame(t+5000000,base+5000,1,t+9900000L);
     ok(c.calls==1&&c.a==c.v&&c.width==10000000L,"midpoint");
     p.frame(t+5000000,base+5000,1,t+10000000L);
     p.frame(t+15000000,base+15000,1,t+15000000L);
     ok(c.calls==1,"cannot extrapolate or reuse");
     p.head(t+20000000L,base+20000);ok(c.calls==2&&c.v==c.a,"bracketed");
     p.frame(t+18000000,base+18000,1,t+270000000L);ok(c.calls==2,"stale");
     p.reset(t+500000000);
     p.frame(t+90000000,base+30000,1,t+510000000);ok(c.calls==2,"past generation");
     for(int direction: new int[]{-1,1}){
         p.reset(t);
         for(int k=0;k<1002;k++)p.head(t+k*1000000L,base+k*1000L);
         p.frame(t+944500000L,base+944500-direction*70000,2,t+1001000000L);
         ok(c.a-c.v==direction*70000,"delayed batch after wrap");
     }
     long count=c.calls;
     p.reset(t);p.head(t,base);p.head(t+100000000,base+100000);
     p.frame(t+50000000,base+50000,1,t+100000000);ok(c.calls==count,"no bridging gap");
 }
 static void slew(){
     for(int rate:new int[]{8000,44100,48000,96000,192000})for(int ch:new int[]{1,2,6,8}){
         SlewPcm a=new SlewPcm();a.format(rate);
         ByteBuffer b=ByteBuffer.allocateDirect(4096*ch).order(ByteOrder.LITTLE_ENDIAN);
         ByteBuffer out=ByteBuffer.allocateDirect(8192*ch).order(ByteOrder.LITTLE_ENDIAN);
         for(int i=0;i<2048;i++)for(int k=0;k<ch;k++)b.putShort((short)(10000*Math.sin(i*.07)));
         long input=0,origin=1000000;
         int[] goals={0,70000,-70000,0};
         for(int goal:goals){
            long fresh=a.generatedUs();
            int n=Math.max(32,Math.min(rate/50,1024)), bytes=n*ch*2;
            for(int r=0;r<7*rate/n;r++) {
                long t=input*1000000000L/rate;
                long us=origin+input*1000000L/rate;
                a.input(us); b.position(0);b.limit(bytes);out.clear();a.aim(goal,.03,t);
                int nudge=a.plan(b,ch,t+1L);SlewPcm.write(b,out,ch,nudge);
                ok(!b.hasRemaining() && out.position()==bytes+nudge*ch*2,"complete PCM");
                if(nudge==0)ok(out.getShort(8)==b.getShort(8),"bit exact");
                if(ch>1)ok(out.getShort(n*ch)==out.getShort(n*ch+2),"channel coherence");
                if(r==0)ok(a.heardUs(us+fresh)==fresh,"queued != heard");
                input+=n;
            }
            ok(Math.abs(goal-a.generatedUs())<150,"settled "+rate+" "+ch+" got "+a.generatedUs());
            ok(a.heardUs(Long.MAX_VALUE)==a.generatedUs(),"head accounting");
         }
         b.position(0);a.aim(100000,.03,0);ok(a.plan(b,ch,260000000L)==0,"expired");
         a.manual(75);a.aim(100000,.03,0);ok(a.plan(b,ch,20)==0,"manual mode");
         a.format(0);ok(a.generatedUs()==0&&!a.available(),"format flush");
     }
 }
 public static void main(String[] args){pairs();slew();System.out.println("PASS "+checks);}
}
