package com.hfrc.cristal957.bench;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;
import android.os.SystemClock;
import android.content.Intent;
import java.io.*;
import java.lang.reflect.Method;

/** Local signed instrumentation, on the isolated emulator only. Never included in the app. */
public final class Smoke extends Instrumentation {
    static final String ROOT="com.hfrc.ottnavigator.uhdextreme.";
    private Object graph,controller;
    private Activity activity;
    private volatile Throwable failure;
    private final Bundle report=new Bundle();
    private interface Action {void run()throws Exception;}
    private void ui(Action action)throws Exception {
        runOnMainSync(()->{try{action.run();}catch(Throwable t){failure=t;}});
        if(failure!=null)throw new Exception(failure);
    }
    private Class<?> type(String name)throws Exception {
        return getTargetContext().getClassLoader().loadClass(name);
    }
    private void invoke(Object o,String name)throws Exception {
        Method m=o.getClass().getDeclaredMethod(name);
        m.setAccessible(true);m.invoke(o);
    }
    private android.view.View button(android.view.View view) {
        if(view instanceof android.widget.Button &&
            ((android.widget.Button)view).getText().toString().contains("TOMA 3.0"))return view;
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                android.view.View result=button(group.getChildAt(i));
                if(result!=null)return result;
            }
        }
        return null;
    }
    private Object store;
    private Method choose;
    private Object dna;
    private Method active;
    private void select(int slot,String id)throws Exception{
        choose.invoke(store,slot,id);
        Object doc=active.invoke(dna);
        java.util.List<?> rows=(java.util.List<?>)doc.getClass().getMethod("getRecords").invoke(doc);
        if(rows.size()!=12)throw new Exception("missing profiles");
        report.putString("catalog"+slot,doc.getClass().getMethod("getSha").invoke(doc).toString());
    }
    public void onCreate(Bundle extras){super.onCreate(extras);start();}
    public void onStart() {
        try {
            if(!"com.hfrc.ottnavigator.cristal957".equals(getTargetContext().getPackageName()) ||
                !android.os.Build.HARDWARE.startsWith("ranchu"))throw new Exception("bench only");
            Intent i=new Intent(Intent.ACTION_MAIN).setClassName(getTargetContext(),ROOT+"MainActivity");
            activity=startActivitySync(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            SystemClock.sleep(2200);
            Intent labIntent=new Intent().setClassName(getTargetContext(),ROOT+"ui.LabActivity");
            Activity lab=startActivitySync(labIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            ui(()->{
                android.view.View choice=button(lab.getWindow().getDecorView());
                if(choice==null||!choice.isFocusable()||!choice.performClick())throw new Exception("TOMA control");
            });
            SystemClock.sleep(1600);
            Class<?> data=type(ROOT+"playback.TomaDna");
            Object profile=data.getMethod("getActive").invoke(data.getField("INSTANCE").get(null));
            if(profile==null)throw new Exception("TOMA profile missing");
            String seal=(String)profile.getClass().getMethod("getSha").invoke(profile);
            report.putString("dna",seal);
            report.putString("state",String.valueOf(profile.getClass().getMethod("getStatus").invoke(profile)));
            if(!seal.equals("488fef17f3030a8898ac0fe4c0d6897afce46c5ed34e9a47c3ed122f4efe6493"))throw new Exception("seal mismatch");
            Class<?> ls=type(ROOT+"playback.LabStore");
            store=ls.getField("INSTANCE").get(null);
            choose=ls.getMethod("choose",int.class,String.class);
            dna=data.getField("INSTANCE").get(null);
            active=data.getMethod("getActive");
            for(int slot=0;slot<4;slot++){
                select(slot,"AUTO");
                Object policy=ls.getMethod("getPolicy").invoke(store);
                Method resolve=policy.getClass().getMethod("select",int.class,String.class);
                for(int k=0;k<12;k++){
                    String manual="P"+(k/2)+((k%2)==0?"":".5");
                    Object found=resolve.invoke(policy,1080,manual);
                    if(!manual.equals(found.getClass().getMethod("getId").invoke(found)))throw new Exception("manual selection");
                }
            }
            report.putString("rules","48/48");
            ui(lab::finish);
            SystemClock.sleep(1000);
            Class<?> app=type(ROOT+"AppGraph");
            graph=app.getField("INSTANCE").get(null);
            for(int s=0;s<30 && controller==null;s++){
                SystemClock.sleep(1000);
                final int clock=s;
                ui(()->{if(clock%6==4)invoke(activity,"ensureService");
                    controller=app.getMethod("getController").invoke(graph);});
            }
            if(controller==null)throw new Exception("no playback service");
            Class<?> format=type(ROOT+"player.StreamFormat");
            Class<?> exo=type("androidx.media3.exoplayer.ExoPlayer");
            Class<?> player=type("androidx.media3.common.Player");
            boolean ok=true;
            File folder=new File(getTargetContext().getCacheDir(),"live");
            folder.mkdirs();
            for(String name:new String[]{"25","30000","50"}){
                File sample=new File(folder,name+".ts");
                try(InputStream in=getContext().getAssets().open("live/"+name+".ts");
                    OutputStream out=new FileOutputStream(sample)){
                    byte[] buf=new byte[4096];int n;
                    while((n=in.read(buf))>0)out.write(buf,0,n);
                }
                ui(()->controller.getClass().getMethod("playUrl",String.class,format)
                   .invoke(controller,android.net.Uri.fromFile(sample).toString(),format.getField("MPEG_TS").get(null)));
                StringBuilder series=new StringBuilder();
                int[] frames={0,0};long[] pos={0,0};
                for(int n=0;n<13;n++){
                    SystemClock.sleep(3000);
                    ui(()->{
                        Object p=controller.getClass().getMethod("getExoPlayer").invoke(controller);
                        Object video=exo.getMethod("getVideoDecoderCounters").invoke(p);
                        Object audio=exo.getMethod("getAudioDecoderCounters").invoke(p);
                        Object track=exo.getMethod("getVideoFormat").invoke(p);
                        long ms=(Long)player.getMethod("getCurrentPosition").invoke(p);
                        int count=0,lost=0,sound=0;
                        if(video!=null){
                            video.getClass().getMethod("ensureUpdated").invoke(video);
                            count=video.getClass().getField("renderedOutputBufferCount").getInt(video);
                            lost=video.getClass().getField("droppedBufferCount").getInt(video);
                        }
                        if(audio!=null)sound=audio.getClass().getField("renderedOutputBufferCount").getInt(audio);
                        if(ms>pos[0]&&count>frames[0])frames[1]++;
                        pos[0]=ms;frames[0]=count;
                        series.append(" [").append(ms).append(",v=").append(count).append(",a=").append(sound)
                            .append(",drops=").append(lost).append(",fps=").append(track==null?null:track.getClass().getField("frameRate").get(track))
                            .append(",state=").append(player.getMethod("getPlaybackState").invoke(p))
                            .append(",vote=").append(exo.getMethod("getVideoChangeFrameRateStrategy").invoke(p)).append("]");
                    });
                }
                if(name.equals("25")){
                    select(-1,"P4");
                    SystemClock.sleep(1800);
                    report.putString("manual",ls.getMethod("getCurrent").invoke(store).toString());
                    select(-1,"AUTO");
                    SystemClock.sleep(1800);
                    report.putString("auto",ls.getMethod("getCurrent").invoke(store).toString());
                }
                report.putString("ts"+name,series.toString());
                ok&=frames[1]>=10&&pos[0]>30000;
            }
            ui(()->invoke(controller,"stop"));
            report.putString("advance",Boolean.toString(ok));
            finish(ok?Activity.RESULT_OK:Activity.RESULT_CANCELED,report);
        }catch(Throwable t){
            android.util.Log.e("CristalBench","test",t);
            while(t.getCause()!=null)t=t.getCause();
            report.putString("failure",t.toString());
            finish(Activity.RESULT_CANCELED,report);
        }
    }
}
