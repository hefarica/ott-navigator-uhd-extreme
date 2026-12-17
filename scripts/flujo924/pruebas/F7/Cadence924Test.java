package com.hfrc.ottnavigator.lab;

import static com.hfrc.ottnavigator.lab.Cadence924.*;
public final class Cadence924Test {
    private static int checks;
    private static void ok(boolean v,String text){++checks;if(!v)throw new AssertionError(text);}
    private static Mode m(int id,float hz,boolean seamless){return new Mode(id,3840,2160,hz,seamless);}
    public static void main(String[] args){
        Mode base=m(1,60f,true), hz50=m(2,50f,false), hz100=m(3,100f,false), seamless100=m(4,100f,true);
        Mode hd50=new Mode(5,1920,1080,50f,true),hz5994=m(6,60000f/1001,true);
        Mode[] modes={base,hz100,hz50,hd50,hz5994};
        ok(select(50,base,modes,ANY)==hz50,"50/60 to 50");
        ok(select(25,base,modes,ANY)==hz50,"25/60 to 50");
        ok(select(25,hz100,modes,ANY)==hz100,"25/100 preserve");
        ok(select(50,hz100,modes,ANY)==hz100,"50/100 preserve");
        ok(select(50,base,modes,NEVER)==null,"preference off");
        ok(select(50,base,modes,SEAMLESS)==null,"no permitted mode");
        ok(select(50,base,new Mode[]{hz50,seamless100},SEAMLESS)==seamless100,"permitted 100");
        ok(select(50,base,new Mode[]{hz50,seamless100},ANY)==seamless100,"avoid interruption");
        ok(select(50,base,new Mode[]{hd50},ANY)==null,"raster");
        ok(select(29.97f,base,modes,ANY)==hz5994,"fractional NTSC");
        ok(select(30f,hz5994,modes,ANY)==base,"30 != 29.97");
        ok(!fits(23.976f,24f)&&!fits(24f,23.976f),"24 != 23.976");
        ok(fits(23.976f,119.88f)&&fits(23.976f,47.952f),"23.976 multiples");
        ok(!fits(50f,60f)&&!fits(24f,60f),"non-integer");
        for(float invalid:new float[]{Float.NaN,Float.POSITIVE_INFINITY,0f,-1f,10f,144f}){
            ok(select(invalid,base,modes,ANY)==null,"invalid rate");
        }
        Stable state=new Stable();
        ok(!state.observe(50f)&&state.observe(50f),"stable");
        ok(!state.observe(59.94f)&&!state.observe(60f),"change");
        ok(!state.observe(0f)&&!state.observe(60f)&&state.observe(60f),"invalid breaks confirmation");
        state.reset();ok(!state.observe(60f),"new generation");
        for(float fps:new float[]{23.976f,24f,25f,29.97f,30f,50f,59.94f,60f,100f,120f}){
            for(int k=1;k<=10;k++)ok(fits(fps,fps*k),"multiple");
        }
        System.out.println("PASS Cadence924Test checks="+checks);
    }
}
