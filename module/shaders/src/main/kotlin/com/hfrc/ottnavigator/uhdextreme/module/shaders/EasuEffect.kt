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
    fun available() = supported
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

/**
 * A small copy of the preceding output is used solely to veto spatial filtering.
 * No previous pixel is mixed into the displayed frame. No CPU transfer or wait.
 */
private class MotionMap {
    private val gl3 = G.glGetString(G.GL_VERSION).orEmpty().contains("OpenGL ES 3")
    private val original = IntArray(1)
    private val texture = IntArray(1)
    private val fbo = IntArray(1)
    private var valid = false
    private var usable = gl3
    private var previousUs = -1L
    init {
        if (gl3) {
            G.glGetIntegerv(G.GL_FRAMEBUFFER_BINDING,original,0)
            G.glGenTextures(1,texture,0)
            G.glBindTexture(G.GL_TEXTURE_2D,texture[0])
            G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MIN_FILTER,G.GL_LINEAR)
            G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_MAG_FILTER,G.GL_LINEAR)
            G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_S,G.GL_CLAMP_TO_EDGE)
            G.glTexParameteri(G.GL_TEXTURE_2D,G.GL_TEXTURE_WRAP_T,G.GL_CLAMP_TO_EDGE)
            G.glTexImage2D(G.GL_TEXTURE_2D,0,G.GL_RGBA,160,90,0,G.GL_RGBA,G.GL_UNSIGNED_BYTE,null)
            G.glGenFramebuffers(1,fbo,0)
            G.glBindFramebuffer(G.GL_FRAMEBUFFER,fbo[0])
            G.glFramebufferTexture2D(G.GL_FRAMEBUFFER,G.GL_COLOR_ATTACHMENT0,G.GL_TEXTURE_2D,texture[0],0)
            usable = G.glCheckFramebufferStatus(G.GL_FRAMEBUFFER) == G.GL_FRAMEBUFFER_COMPLETE
            G.glBindFramebuffer(G.GL_FRAMEBUFFER,original[0])
            G.glBindTexture(G.GL_TEXTURE_2D,0)
            if (G.glGetError() != G.GL_NO_ERROR) usable = false
        }
    }
    fun bind(program: GlProgram, input: Int, ptsUs: Long, amount: Float) {
        program.setSamplerTexIdUniform("uPrev",if (usable) texture[0] else input,1)
        val trusted = valid && ptsUs - previousUs in 1L..100_000L
        program.setFloatUniform("uDnr",if (trusted && usable) amount else 0f)
        previousUs = ptsUs
        valid = usable && amount > 0f
    }
    fun store(size: Size) {
        if (!valid) return
        G.glGetIntegerv(G.GL_FRAMEBUFFER_BINDING,original,0)
        G3.glBindFramebuffer(G3.GL_DRAW_FRAMEBUFFER,fbo[0])
        G3.glBlitFramebuffer(0,0,size.width,size.height,0,0,160,90,G.GL_COLOR_BUFFER_BIT,G.GL_LINEAR)
        G3.glBindFramebuffer(G3.GL_DRAW_FRAMEBUFFER,original[0])
        if (G.glGetError() != G.GL_NO_ERROR) {
            usable = false
            valid = false
            Log.w("UHDDNR","motion map unavailable, spatial filter disabled")
        }
    }
    fun active() = usable && valid
    fun release() {
        if (fbo[0] != 0) G.glDeleteFramebuffers(1,fbo,0)
        if (texture[0] != 0) G.glDeleteTextures(1,texture,0)
    }
}

private class EasuProgram(
    private val target: Size,
    private val budget: LiveFrameBudget,
    private val strength: Float,
) : BaseGlShaderProgram(false, 2) {
    private val program = GlProgram(VERTEX, FRAGMENT)
    private val timer = GpuTimer()
    private val motion = MotionMap()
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
        val wallStart = System.nanoTime()
        budget.frame(presentationTimeUs)
        if (budget.level == LiveFrameBudget.Level.FIT) {
            budget.observeCadence(presentationTimeUs, System.nanoTime())
        }
        program.use()
        program.setSamplerTexIdUniform("uTex",inputTexId,0)
        val mode = budget.level
        val contour = ContourPass.current
        val active = contour != null && contour.amount > 0f &&
            mode != LiveFrameBudget.Level.FIT && budget.sharpness > 0.16f
        program.setFloatUniform("uLevel",if (contour != null && !active) 0f else mode.ordinal.toFloat())
        program.setFloatUniform("uContour",if (active) contour!!.amount else 0f)
        program.setFloatUniform("uSharp",contour?.detail ?:
            (strength + budget.sharpness - 0.23f).coerceIn(0f,0.35f))
        val spatial = budget.spatialOnly(target.width,target.height) && mode == LiveFrameBudget.Level.MOBILE
        val lightDnr = if (contour == null && spatial) budget.spatialDnr * 0.65f else 0f
        program.setFloatUniform("uSpatial",lightDnr)
        motion.bind(program,inputTexId,presentationTimeUs,
            if (contour != null || spatial || mode == LiveFrameBudget.Level.FIT) 0f else budget.spatialDnr)
        program.bindAttributesAndUniforms()
        timer.begin(budget)
        try {
            G.glDrawArrays(G.GL_TRIANGLE_STRIP,0,4)
            GlUtil.checkGlError()
            if (active) contour!!.draws.incrementAndGet()
            motion.store(target)
        } finally {
            timer.end()
        }
        GlUtil.checkGlError()
        if (!timer.available()) budget.sampleWall(System.nanoTime() - wallStart)
        if (lastPts == Long.MIN_VALUE || presentationTimeUs < lastPts || presentationTimeUs - lastPts >= 2_000_000L) {
            Log.i("UHDEASU","ptsUs=" + presentationTimeUs + " wallMs=" + (System.nanoTime() - wallStart)/1_000_000 + " level=" + budget.level +
                " dnr=" + motion.active() + " spatial=" + lightDnr + " gpuNs=" + (budget.lastCostNs ?: "N_D") + " limitNs=" + budget.limitNs + " target=" + target)
            lastPts = presentationTimeUs
        }
    }
    override fun release() {
        try { motion.release(); timer.release(); program.delete() } finally { super.release() }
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
            uniform sampler2D uPrev;
            uniform float uDnr;
            uniform float uSpatial;
            uniform float uContour;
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
                if (uContour > 0.0) {
                    // Luma only. In quiet areas suppress small incoherent deviations.
                    // On contours strengthen the normal, never the tangent or an isolated speck.
                    float avg = 0.25*(n+s+e+w);
                    float rangeL = hi-lo;
                    float edge = max(abs(grad.x),abs(grad.y));
                    float calm = (1.0-smoothstep(0.026,0.080,rangeL))
                               * (1.0-smoothstep(0.016,0.050,edge));
                    float coherent = smoothstep(0.050,0.145,edge)
                                   * smoothstep(0.36,0.8,edge/max(0.001,rangeL));
                    float normal = mix(0.5*(n+s),0.5*(w+e),
                                       smoothstep(-0.03,0.03,abs(grad.x)-abs(grad.y)));
                    float soften = clamp((avg-c)*uContour*calm,-3.0/255.0,3.0/255.0);
                    float sharpen = clamp((c-normal)*uSharp*coherent,-2.0/255.0,2.0/255.0);
                    float headroom = 1.0-max(center.r,max(center.g,center.b));
                    float footroom = min(center.r,min(center.g,center.b));
                    float shift = clamp(soften+sharpen,max(lo-c,-footroom),min(hi-c,headroom));
                    // Round the one luma shift, never R, G and B independently.
                    float codes = sign(shift)*floor(abs(shift)*255.0+0.5);
                    shift = clamp(codes/255.0,max(lo-c,-footroom),min(hi-c,headroom));
                    gl_FragColor = vec4(center+vec3(shift),1.0);
                    return;
                }
                if (uSpatial > 0.0) {
                    // An isolated flat neighbourhood can be softened. Protect texture and moving
                    // edges using the local range. No history, ghosting or additional render pass.
                    float meanL = 0.25*(n+s+e+w);
                    float contrast = smoothstep(0.02,0.085,hi-lo);
                    float k = uSharp * contrast - uSpatial * (1.0-contrast);
                    float corrected = clamp(c+k*(c-meanL),lo,hi);
                    gl_FragColor=vec4(clamp(center+vec3(corrected-c),0.0,1.0),1.0);
                    return;
                }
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
                if (uDnr > 0.0) {
                    float prev = y(texture2D(uPrev,uv).rgb);
                    float moving = smoothstep(0.009,0.058,abs(c-prev));
                    float flatRegion = 1.0 - smoothstep(0.02,0.095,hi-lo);
                    float amountDnr = uDnr * (1.0-moving) * flatRegion;
                    restored = mix(restored,mean,amountDnr);
                    amount *= 1.0 - amountDnr;
                }
                float outY=clamp(restored+amount*(restored-mean),lo,hi);
                gl_FragColor=vec4(clamp(center+vec3(outY-c),0.0,1.0),1.0);
            }
        """
    }
}
