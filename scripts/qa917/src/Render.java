package cristal.krystal;

import android.opengl.GLES20;
import android.os.Build;
import android.os.Debug;
import androidx.media3.common.util.GlProgram;
import androidx.media3.common.util.Size;
import cristal.metadata.CristalMetadata.Profile;
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ContourPass;
import com.hfrc.ottnavigator.uhdextreme.module.shaders.LiveFrameBudget;
import org.json.JSONObject;

/** One instance per EasuProgram. Media3 already owns the target, input and timer.
 * false hands the SAME frame back to its original draw instruction. */
public final class Render {
    private final int w,h,ow,oh;
    private final GlProgram original;
    private final LiveFrameBudget budget;
    private final Governor controller=new Governor();
    private final Vision vision=new Vision();
    private final Scene scene=new Scene();
    private final DeviceCosts costs=new DeviceCosts();
    private final Meter meter;
    private final boolean hdr;
    private final long workingBytes;
    private static volatile boolean threadClock=true;
    private GlProgram filter;
    private long generation=-1,frames,draws;
    private long meterFailures,retryMeterAt;
    private boolean failed;
    private Long previous;
    private int same;
    private String renderer="";
    private Render(Size dst, LiveFrameBudget budget,GlProgram original,int w,int h,boolean hdr){
        this.hdr=hdr;this.meter=new Meter(hdr);
        this.w=w;this.h=h;this.ow=dst.getWidth();this.oh=dst.getHeight();
        this.original=original;this.budget=budget;
        // One input plus one output used by this draw. Do not count the Media3 pool,
        // decoder surfaces, allocator padding or spare buffers as measured allocations.
        this.workingBytes=((long)w*h+(long)ow*oh)*(hdr?8L:4L);
    }
    private static long cpuNs(){
        if(!threadClock)return -1L;
        try{return Debug.threadCpuTimeNanos();}
        catch(Throwable unsupported){threadClock=false;return -1L;}
    }
    public static Render create(Size dst,LiveFrameBudget b,GlProgram p,int w,int h){
        return create(dst,b,p,w,h,false);
    }
    public static Render create(Size dst,LiveFrameBudget b,GlProgram p,int w,int h,boolean hdr){
        try{
            if(Build.VERSION.SDK_INT<24||!Governor.can(w,h,dst.getWidth(),dst.getHeight()))return null;
            Render r=new Render(dst,b,p,w,h,hdr);
            if(KrystalProbe.lut!=null&&
               (Lab.mode!=Governor.AUTO||Governor.AUTO_RELEASED)){
                try{r.setup();}catch(Throwable e){r.failed=true;Lab.notice="GL_COMPILE_SAFE";}
                finally{
                    for(int i=0;i<8&&GLES20.glGetError()!=0;i++){}
                    p.use();
                }
            }
            return r;
        }catch(Throwable e){return null;}
    }
    public static void close(Render r){
        if(r==null)return;
        try{r.meter.release();}catch(Throwable ignored){}
        try{if(r.filter!=null)r.filter.delete();}catch(Throwable ignored){}
        r.filter=null;
    }
    private void publish(Lab.Track t){
        if(Lab.generation.get()!=generation)return;
        try{
            JSONObject x=new JSONObject();
            x.put("input",w+"x"+h);x.put("canvas",ow+"x"+oh);x.put("profile",t.name);
            long local=costs.p95(controller.mask);
            x.put("mask_p95_ns",local<0?JSONObject.NULL:local);
            x.put("mask_samples",costs.counts[controller.mask]);
            x.put("effective_controls",controller.mask!=0);x.put("mask",controller.mask);x.put("draws",draws);x.put("inputs",frames);
            x.put("gpu_p95_ns",controller.p95<=0?JSONObject.NULL:controller.p95);
            x.put("limit_ns",controller.limit<=0?JSONObject.NULL:controller.limit);
            x.put("thermal",t.thermal);x.put("timer_available",controller.p95>0);
            x.put("contour_frames",frames);x.put("gpu",renderer);
            float fps=budget.getMeasuredFps()>0?budget.getMeasuredFps():t.fps;
            x.put("fps",fps>0?fps:JSONObject.NULL);
            x.put("bps",t.rate>0?t.rate:JSONObject.NULL);x.put("bpp_floor",t.floor);
            x.put("low_rate",t.low(budget.getMeasuredFps()));
            x.put("working_format",hdr?"FP16_BT2020":"SDR");
            x.put("filter_bytes_est",hdr?w*(long)h*18+17039360L:Governor.bytes(w,h,ow,oh));x.put("scene",scene.flags);
            x.put("samples",scene.seq);x.put("hist",scene.currentHistogram());
            x.put("meter_failures",meterFailures);x.put("meter_retry",frames<retryMeterAt);
            x.put("movement",scene.movement);x.put("chroma",scene.chroma);x.put("grain_var",scene.grain);
            x.put("edges",scene.edges);x.put("static_edges",scene.stationary);
            x.put("psnr",JSONObject.NULL);x.put("logo_rmse",JSONObject.NULL);
            vision.report(x);
            Lab.snapshot=x.toString();
        }catch(Throwable ignored){}
    }
    private void base()throws Exception{original.use();original.bindAttributesAndUniforms();}
    private void invalidateMeter(){
        meterFailures++;
        retryMeterAt=frames+60;
        Lab.notice="METER_RETRY";
        Lab.snapshot=null;
        try{meter.release();}catch(Throwable ignored){}
        try{for(int i=0;i<8&&GLES20.glGetError()!=0;i++){}}catch(Throwable ignored){}
        scene.clear();
        vision.clear();
        controller.reset();
        previous=null;
    }
    private void setup()throws Exception{
        filter=hdr?new GlProgram(HdrShader.VERTEX,HdrShader.FRAGMENT):new GlProgram(KrystalProbe.vs,KrystalProbe.fs);
        filter.setBufferAttribute("aPosition",new float[]{-1,-1,1,-1,-1,1,1,1},2);
        filter.setFloatsUniform("uStep",new float[]{1f/w,1f/h});
        if(!hdr)filter.setFloatsUniform("uOutput",new float[]{ow,oh});
    }
    public static boolean submit(Render r,int tex,ContourPass contour,boolean armed){
        int mode=Lab.mode;
        if(r==null||mode==Governor.NORMAL||r.failed)return false;
        if(mode==Governor.AUTO&&!Governor.AUTO_RELEASED){Lab.notice="AUTO_LOCK";return false;}
        try{
            return r.draw(tex,contour,armed,mode);
        }catch(Throwable e){
            r.failed=true;
            Lab.notice="NORMAL_"+e.getClass().getSimpleName();
            for(int i=0;i<8&&GLES20.glGetError()!=0;i++){}
            try{r.base();}catch(Throwable ignored){}
            return false;
        }
    }
    private boolean draw(int tex,ContourPass c,boolean armed,int mode)throws Exception{
        long g=Lab.generation.get();
        if(g!=generation){
            generation=g;vision.clear();controller.reset();costs.clear();previous=null;scene.clear();frames=draws=0;
            meterFailures=retryMeterAt=0;
            meter.release();
            String v=GLES20.glGetString(GLES20.GL_VERSION);
            renderer=GLES20.glGetString(GLES20.GL_RENDERER);
            if(v==null||!v.contains("OpenGL ES 3")){failed=true;Lab.notice="ES3_REQUIRED";return false;}
        }
        Lab.Track t=Lab.track;
        Enum<?> current=budget.getLevel();
        boolean fit=current==null||"FIT".equals(current.name());
        if(!armed||c==null||t==null||!t.valid||
            hdr!=t.hdr||KrystalProbe.lut==null){
            controller.reset();
            if(frames>0){meter.release();scene.clear();vision.clear();frames=retryMeterAt=0;previous=null;}
            Lab.notice=t==null?"WAIT_TRACK":!t.valid?"NATIVE_OR_PROTECTED":
                !armed?"NOT_ARMED":"CONTOUR_ONLY";
            Lab.snapshot=null;
            return false;
        }
        long startCpu=cpuNs();
        Long ns=budget.getLastCostNs();
        if(ns==null||ns!=previous){same=0;controller.measure(ns);costs.accept(controller.mask,ns);}
        else if(++same>6){controller.measure(null);costs.accept(controller.mask,null);}
        previous=ns;
        float fps=budget.getMeasuredFps()>0?budget.getMeasuredFps():t.fps;
        frames++;scene.cut=false;scene.age++;
        int prevSeq=scene.seq;
        if(frames>=retryMeterAt){
            try{meter.collect(scene,t.low(fps));}
            catch(Throwable ignored){invalidateMeter();}
        }
        int visualMode=mode==Governor.LIVE?Governor.MAX:mode;
        Profile imported=Lab.imported;
        if(scene.known && (prevSeq!=scene.seq || !vision.ready(t.name,imported,visualMode))){
            if(Lab.generation.get()!=generation)return false;
            vision.update(t.name,w,h,ow,oh,scene,visualMode,imported);
        }
        int mask=controller.decide(KrystalProbe.lut,mode,scene.flags,scene.cut,w!=ow||h!=oh,
            t.thermal,scene.known,fit,fps,budget.getLimitNs());
        // The original contour program is already bound. It processes each frame
        // while waiting for the first scene and whenever a specialised mask is not needed.
        Lab.notice=frames<retryMeterAt?"METER_RETRY":controller.reason;
        if(mask!=0){
            if(filter==null)setup();
            if(!vision.ready(t.name,imported,visualMode)){Lab.notice="VISUAL_PROFILE";return false;}
            filter.use();
            filter.setFloatsUniform("uApe",vision.weights);
            filter.setSamplerTexIdUniform("uTex",tex,0);
            if(!hdr)filter.setSamplerTexIdUniform("uPrev",meter.texture(),1);
            filter.setFloatUniform("uMask",mask);
            filter.setFloatUniform("uMode",visualMode);
            filter.setFloatUniform("uNoise",c.getAmount());
            filter.setFloatUniform("uDetail",c.getDetail());
            if(!hdr)filter.setFloatUniform("uHistory",scene.known&&!scene.cut?1:0);
            filter.bindAttributesAndUniforms();
        }
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);
        if(GLES20.glGetError()!=GLES20.GL_NO_ERROR)throw new IllegalStateException("draw");
        if(mask!=0)draws++;
        // The frame is committed. A telemetry failure must never cause a second draw.
        try{
            long endCpu=cpuNs();
            long elapsed=startCpu<0||endCpu<startCpu?-1:endCpu-startCpu;
            long preview=meter.texture()!=0?Scene.N*(hdr?8L:4L):0L;
            Lab.recordSubmission(g,elapsed,mask,workingBytes+preview);
        }catch(Throwable ignored){}
        try{
            if(frames%6==1&&frames>=retryMeterAt)meter.queue(ow,oh);
            if(frames%30==1||draws==1&&mask!=0||scene.cut||prevSeq!=scene.seq)publish(t);
        }catch(Throwable ignored){
            try{invalidateMeter();}catch(Throwable cleanup){Lab.notice="METER_SAFE";}
        }
        return true;
    }
}
