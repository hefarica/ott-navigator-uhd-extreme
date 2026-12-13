package com.hfrc.ottnavigator.uhdextreme.module.shaders

import android.content.Context
import android.opengl.GLES20 as G
import android.opengl.GLES30 as G3
import android.util.Log
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram

/**
 * SDR directional reconstruction inspired by EASU. The mobile variant uses the cross,
 * the detail variant uses the full 12-sample diamond. This is not AMD's bit-exact FSR.
 * The input texture is borrowed from Media3. The output FBO and its allocation belong
 * to BaseGlShaderProgram. No readback, texture deletion or blocking wait in drawFrame.
 */
class EasuEffect(
    private val width: Int,
    private val height: Int,
    private val budget: LiveFrameBudget,
    private val sharpen: Float = 0.23f,
) : GlEffect {
    init { require(width > 0 && height > 0 && sharpen in 0f..0.35f) }
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        check(!useHdr) { "SDR only. Preserve the HDR route." }
        return EasuProgram(Size(width,height),budget,sharpen)
    }
}

/** OpenGL EXT timer queries are asynchronous. No substitution of CPU time for unknown GPU time. */
private class GpuTimer {
    private val timeElapsed = 0x88BF
    private val disjoint = 0x8FBB
    private val names = IntArray(3)
    private val pending = BooleanArray(3)
    private val result = IntArray(1)
    private var current = 0
    private var started = false
    private var supported = G.glGetString(G.GL_VERSION).orEmpty().contains("OpenGL ES 3") &&
        G.glGetString(G.GL_EXTENSIONS).orEmpty().contains("GL_EXT_disjoint_timer_query")
    init { if (supported) G3.glGenQueries(names.size,names,0) }

    fun begin(budget: LiveFrameBudget) {
        if (!supported) return
        val id = names[current]
        if (pending[current]) {
            G3.glGetQueryObjectuiv(id,G3.GL_QUERY_RESULT_AVAILABLE,result,0)
            if (result[0] == 0) {
                budget.sample(null)
                return
            }
            G.glGetIntegerv(disjoint,result,0)
            if (result[0] == 0) {
                G3.glGetQueryObjectuiv(id,G3.GL_QUERY_RESULT,result,0)
                budget.sample(result[0].toLong() and 0xffffffffL)
            } else budget.sample(null)
            pending[current] = false
        }
        G3.glBeginQuery(timeElapsed,id)
        started = G.glGetError() == G.GL_NO_ERROR
        if (!started) supported = false
    }
    fun end() {
        if (!started) return
        G3.glEndQuery(timeElapsed)
        pending[current] = true
        current = (current+1) % names.size
        started = false
    }
    fun release() {
        if (names[0] != 0) G3.glDeleteQueries(names.size,names,0)
    }
}

private class EasuProgram(
    private val target: Size,
    private val budget: LiveFrameBudget,
    private val strength: Float,
) : BaseGlShaderProgram(false, 2) {
    private val program = GlProgram(VERTEX, FRAGMENT)
    private val timer = GpuTimer()
    private var lastPts = Long.MIN_VALUE
    init {
        program.setBufferAttribute("aPosition", floatArrayOf(-1f,-1f, 1f,-1f, -1f,1f, 1f,1f),2)
        program.setFloatUniform("uSharp",strength)
    }
    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        require(inputWidth > 0 && inputHeight > 0)
        program.setFloatsUniform("uStep",floatArrayOf(1f/inputWidth,1f/inputHeight))
        Log.i("UHDEASU","input=" + inputWidth + "x" + inputHeight + " target=" + target)
        return target
    }
    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        budget.frame(presentationTimeUs)
        if (budget.level == LiveFrameBudget.Level.FIT) {
            budget.observeCadence(presentationTimeUs, System.nanoTime())
        }
        program.use()
        program.setSamplerTexIdUniform("uTex",inputTexId,0)
        program.setFloatUniform("uLevel",budget.level.ordinal.toFloat())
        program.bindAttributesAndUniforms()
        timer.begin(budget)
        try {
            G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4)
        } finally {
            timer.end()
        }
        GlUtil.checkGlError()
        if (lastPts == Long.MIN_VALUE || presentationTimeUs < lastPts || presentationTimeUs - lastPts >= 2_000_000L) {
            Log.i("UHDEASU","ptsUs=" + presentationTimeUs + " level=" + budget.level +
                " gpuNs=" + (budget.lastCostNs ?: "N_D") + " limitNs=" + budget.limitNs + " target=" + target)
            lastPts = presentationTimeUs
        }
    }
    override fun release() {
        try { timer.release(); program.delete() } finally { super.release() }
    }
    companion object {
        private const val VERTEX = """
            attribute vec2 aPosition;
            varying highp vec2 uv;
            void main() {
                gl_Position = vec4(aPosition, 0.0, 1.0);
                uv = (aPosition + 1.0) * 0.5;
            }
        """
        private const val FRAGMENT = """
            precision highp float;
            varying highp vec2 uv;
            uniform sampler2D uTex;
            uniform vec2 uStep;
            uniform float uLevel;
            uniform float uSharp;
            float y(vec3 c){return dot(c,vec3(0.2126,0.7152,0.0722));}
            float value(vec2 at){return y(texture2D(uTex,at).rgb);}
            // Directional, windowed negative lobe with bounded response on flat regions.
            vec2 sampleWeight(vec2 q,vec2 origin,vec2 phase,vec2 axis,float anisotropy) {
                vec2 r = q - phase;
                float along = dot(r,axis);
                float d = clamp(dot(r,r) - anisotropy * along * along,0.0,4.0);
                float w = (1.0 - d * 0.25);
                w *= w * (1.0 - 0.82 * d);
                return vec2(value(origin + q*uStep)*w,w);
            }
            void main(){
                vec3 center = texture2D(uTex,uv).rgb;
                if(uLevel < 0.5){ gl_FragColor=vec4(center,1.0);return; }
                vec2 x=vec2(uStep.x,0.0), z=vec2(0.0,uStep.y);
                float n=value(uv-z),s=value(uv+z),e=value(uv+x),w=value(uv-x);
                float c=y(center);
                float lo=min(c,min(min(n,s),min(e,w)));
                float hi=max(c,max(max(n,s),max(e,w)));
                vec2 grad=vec2(e-w,s-n);
                float power=dot(grad,grad);
                vec2 along=vec2(-grad.y,grad.x)*inversesqrt(max(power,0.000001));
                float edge=smoothstep(0.001,0.045,power);
                float mean=0.25*(n+s+e+w);
                float restored=c;
                if(uLevel>1.5){
                    vec2 grid=uv/uStep-0.5;
                    vec2 phase=fract(grid);
                    vec2 origin=(floor(grid)+0.5)*uStep;
                    vec2 sum=vec2(0.0);
                    for(int j=-1;j<=2;++j){
                        for(int i=-1;i<=2;++i){
                            if((i==-1 || i==2) && (j==-1 || j==2)) continue;
                            sum+=sampleWeight(vec2(float(i),float(j)),origin,phase,along,0.40*edge);
                        }
                    }
                    restored=mix(c,clamp(sum.x/max(0.01,sum.y),lo,hi),0.68);
                }else{
                    // Fused mobile variant uses a single cross to estimate edge orientation.
                    float across=mix(0.5*(n+s),0.5*(w+e),grad.x*grad.x/max(power,0.000001));
                    restored=c+0.22*edge*(c-across);
                }
                // One soft, range-limited contrast-adaptive luma enhancement. No grain injection.
                float amount=uSharp*smoothstep(0.014,0.085,hi-lo)*(1.0-0.6*edge);
                float outY=clamp(restored+amount*(restored-mean),lo,hi);
                gl_FragColor=vec4(clamp(center+vec3(outY-c),0.0,1.0),1.0);
            }
        """
    }
}
