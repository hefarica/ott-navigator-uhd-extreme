package cristal.krystal;

import android.content.Context;
import android.opengl.GLES20;
import androidx.media3.common.VideoFrameProcessingException;
import androidx.media3.common.util.GlProgram;
import androidx.media3.common.util.GlUtil;
import androidx.media3.common.util.Size;
import androidx.media3.effect.BaseGlShaderProgram;
import androidx.media3.effect.GlEffect;
import androidx.media3.effect.GlShaderProgram;
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ContourPass;
import com.hfrc.ottnavigator.uhdextreme.module.shaders.EasuEffect;
import com.hfrc.ottnavigator.uhdextreme.module.shaders.LiveFrameBudget;

/** Media3 selects the working texture format. No reinterpretation of SDR as HDR. */
public final class CrystalEffect implements GlEffect {
    private final LiveFrameBudget budget;
    private final int width,height;
    public CrystalEffect(int w,int h,LiveFrameBudget b){width=w;height=h;budget=b;}
    @Override public GlShaderProgram toGlShaderProgram(Context c,boolean useHdr)
            throws VideoFrameProcessingException {
        if(!useHdr)return new EasuEffect(width,height,budget,.23f).toGlShaderProgram(c,false);
        try{return new HdrPass(budget);}
        catch(Exception e){throw VideoFrameProcessingException.from(e);}
    }
    // One FP16 output slot at source size. Media3 performs the final aspect fit.
    private static final class HdrPass extends BaseGlShaderProgram {
        final LiveFrameBudget budget;
        final GlProgram base;
        private Render engine;
        private static final float[] ZERO=new float[4];
        HdrPass(LiveFrameBudget b)throws Exception {
            super(true,1);budget=b;
            base=new GlProgram(HdrShader.VERTEX,HdrShader.FRAGMENT);
            base.setBufferAttribute("aPosition",new float[]{-1,-1,1,-1,-1,1,1,1},2);
            base.setFloatsUniform("uApe",ZERO);
            base.setFloatUniform("uMask",0);
            base.setFloatUniform("uMode",0);
        }
        @Override public Size configure(int w,int h){
            Size size=new Size(w,h);
            Render.close(engine);
            engine=Render.create(size,budget,base,w,h,true);
            base.setFloatsUniform("uStep",new float[]{1f/w,1f/h});
            return size;
        }
        @Override public void drawFrame(int tex,long pts)throws VideoFrameProcessingException {
            try {
                budget.frame(pts);
                Lab.Track t=Lab.track;
                ContourPass pass=ContourPass.Companion.getCurrent();
                boolean armed=pass!=null&&pass.getAmount()>0&&t!=null&&t.valid&&t.hdr;
                base.use();
                base.setSamplerTexIdUniform("uTex",tex,0);
                base.setFloatUniform("uNoise",armed?pass.getAmount():0);
                base.setFloatUniform("uDetail",armed?pass.getDetail():0);
                base.bindAttributesAndUniforms();
                if(!Render.submit(engine,tex,pass,armed))
                    GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);
                GlUtil.checkGlError();
                if(armed)pass.getDraws().incrementAndGet();
            }catch(Exception e){throw VideoFrameProcessingException.from(e,pts);}
        }
        @Override public void release()throws VideoFrameProcessingException {
            try{Render.close(engine);base.delete();}
            catch(Exception e){throw VideoFrameProcessingException.from(e);}
            finally{super.release();}
        }
    }
}
