package cristal.krystal;

import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.media3.common.Format;
import androidx.media3.common.C;
import androidx.media3.exoplayer.ExoPlayer;
import cristal.metadata.CristalMetadata.Profile;
import com.hfrc.ottnavigator.uhdextreme.playback.ContourLab;
import com.hfrc.ottnavigator.uhdextreme.uhd.geometry.UhdGeometryPlan;
import org.json.JSONObject;
import java.util.concurrent.atomic.AtomicLong;

public final class Lab {
    static final String[] MODES={"Normal","Limpieza HD","Deportes","Detalle","Máximo","Auto","APE en vivo"};
    static final String[] OPTIONS={"Normal · conserva la selección de contornos","Limpieza HD · grano sin suavizar césped",
        "Deportes · manual, SDR y HDR","Detalle · manual, SDR y HDR","Máximo · SDR y HDR",
        Governor.AUTO_RELEASED?"Auto · limpieza suave en señales de baja tasa":"Auto · solo Normal mientras se valida Limpieza HD",
        "APE en vivo · ajuste visual por escena SDR y HDR de 350p a 4K"};
    private static Context app;
    static volatile int mode;
    private static int savedMode;
    static volatile Profile imported;
    static final AtomicLong generation=new AtomicLong();
    // All counters belong to the same track generation. No GL objects are retained.
    private static final Object costLock=new Object();
    private static long submitted,submitCpuNs,lastTextureBytes;
    private static int lastMask=-1;
    /**
     * Independent snapshot, safe to read without a GL context. Reset by reset().
     * [0] Successful primary submissions by Render with contours armed, not displayed frames.
     * [1] Cumulative rendering-thread CPU ns for analysis, setup and submission, or -1
     *     if the thread clock was unavailable. Excludes post-draw metering and reports.
     * [2] Selected mode at sampling time. [3] Last drawn APE mask, zero for the
     *     base contour pass, -1 before a draw. Neither field describes every frame.
     * [4] Primary passes per submitted frame (one) or zero before a sample.
     * [5] Nominal bytes for the last working texture set, not allocated process memory.
     * [6..7] Both -1. Unfiltered fallback draws occur outside Render. There is no
     *     timed untreated reference, incremental CPU measurement or GPU estimate.
     */
    public static long[] visualCost(){
        long[] out=new long[8];
        synchronized(costLock){
            out[0]=submitted;out[1]=submitCpuNs;out[2]=mode;out[3]=lastMask;
            out[4]=submitted==0?0:1;out[5]=lastTextureBytes;
        }
        out[6]=out[7]=-1;
        return out;
    }
    static void recordSubmission(long epoch,long elapsedNs,int mask,long bytes){
        synchronized(costLock){
            if(generation.get()!=epoch)return;
            submitted++;
            submitCpuNs=elapsedNs<0||submitCpuNs<0?-1:submitCpuNs+elapsedNs;
            lastMask=mask;
            lastTextureBytes=bytes;
        }
    }
    static volatile Track track;
    static volatile String notice="NORMAL", snapshot;
    static final class Track {
        final int width,height,thermal,rate;
        final float fps;
        final boolean valid,ram,hdr;
        final double floor;
        final long taken=SystemClock.elapsedRealtime();
        final String name;
        Track(Format f,int heat,boolean memory,String key){
            width=f.width;height=f.height;rate=f.averageBitrate;fps=f.frameRate;thermal=heat;ram=memory;name=key;
            int transfer=f.colorInfo==null?-1:f.colorInfo.colorTransfer;
            hdr=transfer==C.COLOR_TRANSFER_ST2084||transfer==C.COLOR_TRANSFER_HLG;
            valid=width>0&&width<=3840&&height>=350&&height<=2160&&f.drmInitData==null&&
               !"video/dolby-vision".equals(f.sampleMimeType)&&(hdr||transfer==C.COLOR_TRANSFER_SDR);
            floor=Pins.bpp(key);
        }
        boolean low(float observed){
            float f=observed>=1?observed:fps;
            return valid&&rate>0&&f>=1&&f<=240&&rate/(width*(double)height*f)<floor;
        }
    }
    static SharedPreferences prefs(){return app.getSharedPreferences("cristal917",0);}
    public static void init(Context c){
        try{
            app=c.getApplicationContext();
            int x=prefs().getInt("mode",Governor.LIVE);
            savedMode=x>=0&&x<MODES.length?x:0;
            if(imported==null)mode=savedMode;
            KrystalProbe.start(app);
            try{com.hfrc.ottnavigator.uhdextreme.playback.Flujo.prepare(app);}
            catch(Throwable ignored){notice="CATALOGUE_SAFE";}
        }catch(Throwable e){mode=0;notice="INIT_SAFE";}
    }
    /** Main thread only. The active catalogue never writes the user's preferences. */
    public static void overlay(int requested,Profile profile){
        if(profile==null){
            if(requested!=-1)return;
            requested=savedMode;
        }else if(requested<0||requested>=MODES.length)return;
        if(imported==profile&&mode==requested)return;
        // Keep the current track and scene through a live configuration change.
        // The render thread replaces the controls on its next eligible frame.
        boolean enhance=profile!=null&&requested>0&&(requested!=Governor.AUTO||Governor.AUTO_RELEASED);
        ContourLab.INSTANCE.overlay(profile,enhance);
        imported=profile;
        mode=requested;
        snapshot=null;
        VisualAdvice.reset();
    }
    public static void reset(){
        VisualAdvice.reset();track=null;snapshot=null;
        synchronized(costLock){
            generation.incrementAndGet();
            submitted=submitCpuNs=lastTextureBytes=0;
            lastMask=-1;
        }
        notice=mode==0?"NORMAL":"WAIT_TRACK";
    }
    public static void sample(ExoPlayer player,String id){
        try{
            Format f=player.getVideoFormat();
            if(f==null){track=null;return;}
            int heat=Build.VERSION.SDK_INT>=29?((PowerManager)app.getSystemService(Context.POWER_SERVICE)).getCurrentThermalStatus():-1;
            ActivityManager.MemoryInfo mi=new ActivityManager.MemoryInfo();
            ((ActivityManager)app.getSystemService(Context.ACTIVITY_SERVICE)).getMemoryInfo(mi);
            track=new Track(f,heat,!mi.lowMemory&&mi.availMem>=250000000L,id);
        }catch(Throwable e){track=null;notice="TRACK_SAFE";}
    }
    public static boolean single(UhdGeometryPlan plan){
        try{
            int m=mode;
            if(m==0||m==5&&!Governor.AUTO_RELEASED||KrystalProbe.lut==null)return false;
            Track current=track;
            if(m==Governor.AUTO&&(current==null||!current.low(0)))return false;
            int w=plan.getSquareWidth(),h=plan.getSquareHeight();
            int ow=plan.getCanvasWidth(),oh=plan.getCanvasHeight();
            if(h>2160||h<350||plan.getPillarboxPx()!=0||plan.getLetterboxPx()!=0||Math.abs(w*(long)oh-h*(long)ow)>.005*w*oh)return false;
            return Governor.can(w,h,ow,oh)&&ContourLab.INSTANCE.permits(w,h,ow,oh);
        }catch(Throwable e){notice="PLAN_SAFE";return false;}
    }
    public static void report(JSONObject receipt){
        try{
            String s=snapshot;
            JSONObject o=s==null?new JSONObject():new JSONObject(s);
            o.put("mode",MODES[mode]);o.put("probe",KrystalProbe.run());
            o.put("state",notice);o.put("policy_sha256",Pins.POLICY);
            o.put("offline_device_calibration",false);o.put("auto_released",Governor.AUTO_RELEASED);
            o.put("presented_size",JSONObject.NULL);
            o.put("presentation_path",s==null?"N_D":"GL_CHAIN");
            o.put("script_sha256",Pins.SCRIPT);o.put("visual_sha256",Pins.VISUAL);
            Profile p=imported;
            o.put("catalogue_profile",p==null?JSONObject.NULL:p.id);
            o.put("build",90523);
            receipt.put("cristal921",o); // Preserve the telemetry contract.
        }catch(Throwable ignored){}
    }
    static String label(){return "Cristal 923 APE    ·    "+MODES[mode]+(imported==null?"":" · JSON")+"    ›";}
    static void choose(Context c,int i){
        if(i<0||i>=MODES.length)return;
        if(imported!=null){
            Toast.makeText(c,"El catálogo JSON controla la imagen. Desactívalo para elegir un modo manual.",Toast.LENGTH_LONG).show();
            return;
        }
        int former=mode;
        int original=c.getSharedPreferences("contour-sdr-v1",0).getInt("mode",1);
        boolean oldManual=former>=1&&(former!=Governor.AUTO||Governor.AUTO_RELEASED),manual=i>=1&&(i!=Governor.AUTO||Governor.AUTO_RELEASED);
        SharedPreferences.Editor e=prefs().edit();
        if(!oldManual&&manual)e.putInt("previous",original);
        int target=manual?(original==2?2:1):oldManual?prefs().getInt("previous",1):original;
        savedMode=mode=i;reset();
        ContourLab.INSTANCE.choose(c,target>=0&&target<=2?target:1);
        e.putInt("mode",i).apply();
        if(i==5&&!Governor.AUTO_RELEASED)notice="AUTO_LOCK";
        Toast.makeText(c,MODES[i]+" · Vuelve a sintonizar para renovar la ruta de vídeo",Toast.LENGTH_LONG).show();
    }
    public static void menu(final LinearLayout row){
        try{
            final Context c=row.getContext();
            if(app==null)init(c);
            final Button button=new Button(c);
            button.setAllCaps(false);button.setTextSize(14);button.setText(label());button.setFocusable(true);
            button.setTextColor(Color.WHITE);button.setBackgroundColor(0xff173743);
            button.setOnFocusChangeListener(new View.OnFocusChangeListener(){
                public void onFocusChange(View v,boolean selected){v.setBackgroundColor(selected?0xff007066:0xff173743);}
            });
            row.addView(button,new LinearLayout.LayoutParams(0,-2,1f));
            button.setOnClickListener(new View.OnClickListener(){
                public void onClick(View v){
                    new AlertDialog.Builder(c).setTitle("Laboratorio UHD · Cristal 923 APE")
                    .setSingleChoiceItems(OPTIONS,mode,new DialogInterface.OnClickListener(){
                        public void onClick(DialogInterface d,int which){
                            try{choose(c,which);}catch(Throwable e){mode=0;reset();notice="MODE_SAFE";}
                            button.setText(label());d.dismiss();
                        }
                    }).setNegativeButton("Volver",null).show();
                }
            });
            final Button info=new Button(c);
            info.setText("Diagnóstico 923");info.setAllCaps(false);info.setTextSize(14);info.setFocusable(true);
            info.setOnClickListener(new View.OnClickListener(){
                public void onClick(View v){
                    String s=snapshot;
                    new AlertDialog.Builder(c).setTitle(MODES[mode]+" · "+notice)
                     .setMessage(KrystalProbe.run()+" · "+VisualAdvice.status()+"\n"+(s==null?"Sin muestra GL de esta sesión.":s))
                     .setPositiveButton("Volver",null).show();
                }
            });
            row.addView(info,new LinearLayout.LayoutParams(0,-2,.75f));
            final Button operator=new Button(c);
            operator.setFocusable(true);operator.setTextSize(14);operator.setAllCaps(false);
            operator.setText("Operador de imagen");
            operator.setOnClickListener(new View.OnClickListener(){
                public void onClick(View v){
                    new AlertDialog.Builder(c).setTitle("Imagen · "+VisualAdvice.status())
                      .setMessage("El operador local evalúa las reglas de imagen cada seis cuadros aptos en los modos de realce. Normal conserva la imagen original.\n\nLa opción LLM dura hasta cerrar el proceso y requiere activar el asistente y configurar su API en Laboratorio UHD. Solo envía indicadores numéricos de imagen y modo, sin capturas ni canales. Máximo una consulta por minuto. Puede generar costes. El consejo caduca y no cambia la reproducción.")
                      .setPositiveButton("Local + LLM",new DialogInterface.OnClickListener(){
                         public void onClick(DialogInterface d,int i){VisualAdvice.enable(true);Toast.makeText(c,VisualAdvice.status(),Toast.LENGTH_LONG).show();}
                      }).setNeutralButton("Solo local",new DialogInterface.OnClickListener(){
                         public void onClick(DialogInterface d,int i){VisualAdvice.enable(false);Toast.makeText(c,"Operador visual local",Toast.LENGTH_SHORT).show();}
                      }).setNegativeButton("Volver",null).show();
                }
            });
            row.addView(operator,new LinearLayout.LayoutParams(0,-2,.95f));
        }catch(Throwable e){mode=0;notice="UI_SAFE";}
    }
}
