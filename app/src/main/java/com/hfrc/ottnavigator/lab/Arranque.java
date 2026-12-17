package com.hfrc.ottnavigator.lab;

import android.content.Context;
import android.content.res.AssetManager;
import java.util.concurrent.atomic.AtomicBoolean;

/** El reproductor conserva sus ajustes mientras termina la comprobación en segundo plano. */
public final class Arranque {
    private static final AtomicBoolean STARTED = new AtomicBoolean();
    private static volatile LabBoot.Resolved state;
    public static volatile Runnable onReady;
    private Arranque() {}
    public static void init(Context context) {
        if(context==null || !STARTED.compareAndSet(false,true)) return;
        Context app=context.getApplicationContext();
        Thread worker=new Thread(() -> scan(app),"Cristal-LAB4");
        worker.start();
    }
    private static void scan(Context app) {
        Anatomy a = new Anatomy();
        try {
            a=AnatomySelfScan.scan(new AndroidAnatomySource(app));
            AssetManager assets=app.getAssets();
            state=LabBoot.signed(a,read(assets,"lab-4.json"),read(assets,"lut.bin"),
                    read(assets,"contours-4.json"),read(assets,"identidad.json"));
        } catch(Exception | LinkageError failure) {
            state=LabBoot.fallback(a,"No se pudo comprobar LAB 4");
        }
        Runnable done=onReady;
        if(done!=null) try {done.run();} catch(Exception | LinkageError ignored) {}
    }
    private static byte[] read(AssetManager assets,String name) throws java.io.IOException {
        return LabBulletproof.readAll(assets.open("lab_bulletproof/"+name));
    }
    public static LabBoot.Resolved current() {return state;}
    public static String summary() {
        LabBoot.Resolved r=state;
        if(r==null) return "LAB 4 · comprobación pendiente";
        if(!r.labActive) return "LAB 4 · "+r.reason+" · ajustes integrados";
        Anatomy a=r.anatomy;
        return "LAB 4 activo · "+r.profiles.size()+" perfiles · HEVC "+(a.hevcDecoder?"sí":"no")
                +" · 10 bits "+(a.hevc10bit?"sí":"no")+" · AV1 "+(a.av1Decoder?"sí":"no")
                +" · HDR compatible "+(a.hdrPassthrough?"sí":"no")+" · LUT "+r.lutCombo
                +" · reserva de referencia "+r.bufferSeconds+" s";
    }
}
