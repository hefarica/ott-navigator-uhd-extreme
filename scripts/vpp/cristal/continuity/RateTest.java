package com.hfrc.ottnavigator.uhdextreme.uhd.vpp;

import com.hfrc.ottnavigator.uhdextreme.playback.Rates;
import com.hfrc.ottnavigator.uhdextreme.playback.Pressure;
import com.hfrc.ottnavigator.uhdextreme.playback.SignalWindow;
import static com.hfrc.ottnavigator.uhdextreme.uhd.vpp.RefreshPlan.*;

/** Deterministic 4K mode fixtures. No device connection. */
public final class RateTest {
    private static int checks;
    static void check(boolean value,String why) {
        ++checks;
        if(!value) throw new AssertionError(why);
    }
    static Mode m(int id,double hz) {return new Mode(id,3840,2160,(float)hz,false);}
    static final Mode[] MODES={m(43,60000d/1001),m(44,60),m(45,50),m(46,30000d/1001),
        m(47,30),m(48,25),m(49,24000d/1001),m(50,24)};
    static final Options AUTO=new Options(Policy.MULTIPLE,false,0,0,null);
    static void exercise(double fps,float format,float hint,int start,int expected,boolean grid,int lost) {
        RefreshPlan p=new RefreshPlan(AUTO);
        SignalWindow observer=new SignalWindow();
        int index=0,request=-1,switches=0;
        Mode active=MODES[start];
        for(int second=1;second<=16;second++) {
            for(;index<fps*second;index++) {
                if(lost>0 && index%lost==0)continue;
                long pts=grid ? Math.round(1000d*index/fps)*1000 : Math.round(1e6*index/fps);
                observer.frame(pts,pts/1000);
            }
            float pts=lost==0 ? (float)observer.observed(second*1000L) : 0;
            if(second>=6 && lost==0) check(Math.abs(pts-fps)<.021,"observed PTS");
            Action a=p.observe(second*1000L,pts,active,MODES,1280,720,true);
            if(a.state.equals("REQUEST")) {
                switches++; request=second; active=a.target;
                check(p.confirm(second*1000L+1,active).state.equals("CONFIRMED"),"physical receipt");
            }
        }
        check(active.id==expected && switches<2,"fps="+fps+" format="+format+" hint="+hint+" mode="+active.id+" expected="+expected);
        System.out.println("source="+fps+" declared="+format+" hint="+hint+" id="+active.id+" at="+request+" switches="+switches);
    }
    public static void main(String[]args) {
        check(Math.abs(Rates.parse("60000/1001")-59.94006)<.0001,"fraction");
        check(Rates.parse(" 23,976 ")==23.976f && Rates.parse("0/0")==0,"decimal");
        for (String raw:new String[]{"1/0","-30","50fps","4K 60","0","NaN","Infinity","25/0","241","1e2","",null})
            check(Rates.parse(raw)==0,"invalid");
        check(Rates.merge(25,50)<0 && Rates.merge(0,50)==50,"ambiguous input");
        for(int i=0;i<MODES.length;i++) {
            exercise(MODES[i].hz,-1,0,i==2?0:i==5?1:2,MODES[i].id,false,0);
            exercise(MODES[i].hz,MODES[i].hz,MODES[i].hz,i==2?0:i==5?1:2,MODES[i].id,true,0);
        }
        exercise(50,25,25,0,45,false,0);
        exercise(25,50,60,0,48,false,0);
        exercise(25,25,25,2,45,false,0);
        exercise(50,50,50,0,43,false,2);
        exercise(60000d/1001,60,60,1,43,true,0);
        exercise(24000d/1001,24,24,7,49,true,0);
        SignalWindow stream=new SignalWindow();
        for(int t=0;t<32;t++) {
            int fps=t<14?50:60;
            for(int j=0;j<fps;j++)stream.frame(1000000L*t+Math.round(j*1e6/fps),t*1000L+j*1000L/fps);
            if(t!=0 && t!=14) check(Math.abs(stream.observed((t+1)*1000L)-fps)<.001,"in-channel change");
        }
        check(stream.observed(35000)==0,"stale");
        stream.frame(0,35500); check(stream.observed(35500)==0,"new stream");
        check(SignalWindow.multiple(25,50) && SignalWindow.multiple(30000d/1001,59.94) &&
            !SignalWindow.multiple(60,59.94) && !SignalWindow.multiple(24000d/1001,24),"fractions");
        for(int j=0;j<100;j++)stream.frame(j*20000L,36000+j*20);
        stream.frame(2060000,38060);
        check(stream.observed(38060)==0,"gap");
        Object owner=new Object();
        check(Pressure.drops(owner,1,10)==1 && Pressure.drops(owner,1,1000)==2,"bursts");
        for(int i=0;i<60;i++) {
            Pressure.sample(owner,12L,16,1000L*i);
            check(!Pressure.allow(owner,1000L*i),"too early");
        }
        Pressure.sample(owner,14L,16,60000);
        check(Pressure.allow(owner,60000) && !Pressure.allow(owner,60001),"one step only");
        Pressure.sample(owner,null,16,60010);
        check(!Pressure.allow(owner,120005),"no cost");
        Pressure.reset(owner);
        System.out.println("Adaptive and pressure checks="+checks);
    }
}
