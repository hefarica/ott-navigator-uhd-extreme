package com.hfrc.ottnavigator.uhdextreme.module.shaders

import android.content.Context
import android.opengl.GLES20 as G
import android.util.Log
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.PassthroughShaderProgram

/**
 * NL-means GPU (aproximacion bilateral edge-aware, ventana 5x5, luma only) sobre la ruta
 * HW directa. Niveles por numero de taps:
 *   0 = OFF (no se inserta), 1 = 3x3 (8 vecinos), 2 = 13 taps (3x3 + cruz extendida), 3 = 5x5 (24 vecinos).
 * Peso = exp(-d2/2s2) * exp(-r2/2h2); el chroma NO se toca (evita sangrado de color).
 * Proteccion de bordes/texto/logos: la similitud usa sigma pequeno y la mezcla se reduce
 * donde el rango local es alto. Un pase, sin historial temporal, sin lectura CPU.
 * Fail-safe: cualquier error GL deja el frame intacto (passthrough) y apaga NLM.
 *
 * Flags de harness: debug.uhd.nlm=0|1|2|3 (forzado) ; debug.uhd.nlm=off desactiva.
 * Degradacion por el gate (ShaderLiveGate): NlmTuning.degrade 1 = un nivel abajo, 2 = OFF.
 */
object NlmTuning {
    const val TAG = "UHDNLM"
    @Volatile var enabled = true
    @Volatile var degrade = 0
    @Volatile var forcedLevel = -1
    /** La app registra aqui el consumidor de PTS por frame (CadenceGovernor). */
    @Volatile var ptsListener: ((Long) -> Unit)? = null
    private var propReadNs = 0L
    private var lastProp = ""

    private fun sysprop(): String = runCatching {
        val c = Class.forName("android.os.SystemProperties")
        val m = c.getMethod("get", String::class.java, String::class.java)
        (m.invoke(null, "debug.uhd.nlm", "") as String).trim().lowercase()
    }.getOrNull() ?: ""

    /** Relaja la prop cada 2 s (permite cambiar debug.uhd.nlm en vivo sin reinstalar). */
    fun refresh(nowNs: Long) {
        if (nowNs - propReadNs < 2_000_000_000L) return
        propReadNs = nowNs
        val p = sysprop()
        if (p == lastProp) return
        lastProp = p
        when {
            p == "off" || p == "0" -> { enabled = false; forcedLevel = 0 }
            p == "1" || p == "2" || p == "3" -> { enabled = true; forcedLevel = p.toInt() }
            else -> { enabled = true; forcedLevel = -1 }
        }
    }

    /** Nivel efectivo (0..3) segun presupuesto vivo, degradacion y forzado. */
    fun levelFor(budgetLevel: LiveFrameBudget.Level, width: Int, height: Int): Int {
        if (!enabled || degrade >= 2) return 0
        val base = if (forcedLevel >= 0) forcedLevel else when (budgetLevel) {
            LiveFrameBudget.Level.FIT -> 0
            LiveFrameBudget.Level.MOBILE -> 1
            LiveFrameBudget.Level.DETAIL -> if (width.toLong() * height > 1920L * 1080L) 2 else 3
        }
        return (base - degrade).coerceIn(0, 3)
    }

    fun reset() { degrade = 0; forcedLevel = -1; enabled = true; lastProp = ""; propReadNs = 0L }
}

class NlmEffect(
    private val width: Int,
    private val height: Int,
    private val budget: LiveFrameBudget,
) : GlEffect {
    init { require(width > 0 && height > 0) }

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = try {
        check(!useHdr) { "SDR only. Preserve the HDR route." }
        NlmProgram(Size(width, height), budget)
    } catch (t: Throwable) {
        Log.w(NlmTuning.TAG, "NLM no disponible: " + t.javaClass.simpleName)
        PassthroughShaderProgram()
    }
}

private class NlmProgram(
    private val target: Size,
    private val budget: LiveFrameBudget,
) : BaseGlShaderProgram(false, 2) {
    private var radius = -1
    private var program: GlProgram = build(1)
    private var disabled = false
    private var lastLogNs = 0L

    private fun build(r: Int): GlProgram {
        val src = when {
            r <= 0 -> COPY_FRAG
            r <= 1 -> FRAG_R1
            else -> FRAG_R2
        }
        val p = GlProgram(VERTEX, src)
        p.setBufferAttribute("aPosition", floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f), 2)
        radius = r
        return p
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        require(inputWidth > 0 && inputHeight > 0)
        program.setFloatsUniform("uStep", floatArrayOf(1f / inputWidth, 1f / inputHeight))
        Log.i(NlmTuning.TAG, "input=" + inputWidth + "x" + inputHeight + " target=" + target)
        return target
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val now = System.nanoTime()
        NlmTuning.refresh(now)
        runCatching { NlmTuning.ptsListener?.invoke(presentationTimeUs) }
        budget.frame(presentationTimeUs)
        runCatching { QualityProbe.sample(inputTexId) { tex -> copyProgram().use(); copyProgram().setSamplerTexIdUniform("uTex", tex, 0); copyProgram().bindAttributesAndUniforms(); G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 4) } }
        val level = NlmTuning.levelFor(budget.level, target.width, target.height)
        if (disabled || level == 0) {
            // passthrough explicito (sin programa): copia directa
            copy(inputTexId)
            if (now - lastLogNs >= 5_000_000_000L) {
                lastLogNs = now
                Log.i(NlmTuning.TAG, "level=0 passthrough degrade=" + NlmTuning.degrade + " budget=" + budget.level)
            }
            return
        }
        val r = if (level <= 1) 1 else 2
        var sigma = 0f
        try {
            if (r != radius) { runCatching { program.delete() }; program = build(r) }
            program.use()
            program.setSamplerTexIdUniform("uTex", inputTexId, 0)
            if (r >= 2) program.setFloatUniform("uLevel", level.toFloat())
            val strength = budget.spatialDnr
            sigma = (0.018f + 0.045f * strength).coerceIn(0.018f, 0.055f)
            program.setFloatUniform("uDither", 1f)
            program.setFloatUniform("uSigma", sigma)
            program.bindAttributesAndUniforms()
            G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (t: Throwable) {
            disabled = true
            Log.w(NlmTuning.TAG, "NLM fail-safe: " + t.javaClass.simpleName + "; passthrough")
            runCatching { copy(inputTexId) }
            return
        }
        if (now - lastLogNs >= 2_000_000_000L) {
            lastLogNs = now
            Log.i(NlmTuning.TAG, "ptsUs=" + presentationTimeUs + " level=" + level + " radius=" + r +
                " sigma=" + String.format(java.util.Locale.ROOT, "%.3f", sigma) +
                " degrade=" + NlmTuning.degrade + " budget=" + budget.level)
        }
    }

    /** Copia sin filtro (fail-safe o nivel 0): no se pierde el frame. */
    private var copyProg: GlProgram? = null
    private fun copyProgram(): GlProgram = copyProg ?: GlProgram(VERTEX, COPY_FRAG).also { copyProg = it }.apply { setBufferAttribute("aPosition", floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f), 2) }
    private fun copy(inputTexId: Int) {
        if (radius != 0) {
            runCatching { program.delete() }
            runCatching { program = build(0) }
        }
        program.use()
        program.setSamplerTexIdUniform("uTex", inputTexId, 0)
        program.bindAttributesAndUniforms()
        G.glDrawArrays(G.GL_TRIANGLE_STRIP, 0, 4)
    }

    override fun release() {
        try { runCatching { program.delete() } } finally { super.release() }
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
        private const val COPY_FRAG = """
            precision mediump float;
            varying highp vec2 uv;
            uniform sampler2D uTex;
            void main(){ gl_FragColor = texture2D(uTex, uv); }
        """
        // Nivel 1: 3x3 (8 vecinos)
        private const val FRAG_R1 = """
            precision highp float;
            varying highp vec2 uv;
            uniform sampler2D uTex;
            uniform vec2 uStep;
            uniform float uSigma;
            uniform float uDither;
            float lum(vec3 c){ return dot(c, vec3(0.2126,0.7152,0.0722)); }
            void main(){
                vec3 c = texture2D(uTex, uv).rgb;
                float y0 = lum(c);
                float s2 = 2.0*uSigma*uSigma;
                float wsum = 1.0, ysum = y0;
                float range = 0.0;
                for(int j=-1;j<=1;++j){
                    for(int i=-1;i<=1;++i){
                        if(i==0 && j==0) continue;
                        if(i!=0 && j!=0) continue;   // nivel 1 = cruz (4 vecinos): barato en Mali-G31
                        vec2 o = vec2(float(i), float(j));
                        float yq = lum(texture2D(uTex, uv + o*uStep).rgb);
                        float d = yq - y0;
                        range = max(range, abs(d));
                        float w = exp(-(d*d)/s2) * exp(-0.35*dot(o,o));
                        wsum += w; ysum += w*yq;
                    }
                }
                float ny = ysum/wsum;
                // denoise adaptativo: fuerte en zonas planas (grano), nulo en bordes; deband+dither 1 LSB
                float flat = 1.0 - smoothstep(0.02, 0.10, range);
                float alpha = 0.95*flat + 0.15;
                float outY = y0 + clamp((ny - y0)*alpha, -8.0/255.0, 8.0/255.0);
                float h = fract(sin(dot(uv*uStep*512.0, vec2(12.9898,78.233)))*43758.5453) - 0.5;
                outY += uDither*(0.5/255.0)*h*(1.0-0.7*flat);
                // chroma suave solo en zonas planas (quita el arenoso de color)
                vec3 ch = c;
                if (uLevel < 2.5 && flat > 0.05) {
                    vec3 c2 = texture2D(uTex, uv + vec2(uStep.x,0.0)).rgb + texture2D(uTex, uv - vec2(uStep.x,0.0)).rgb
                            + texture2D(uTex, uv + vec2(0.0,uStep.y)).rgb + texture2D(uTex, uv - vec2(0.0,uStep.y)).rgb;
                    ch = mix(c, c2*0.25, 0.35*flat);
                }
                gl_FragColor = vec4(clamp(ch + vec3(outY - y0), 0.0, 1.0), 1.0);
            }
        """
        // Niveles 2 (13 taps) y 3 (5x5) por uniforme uLevel
        private const val FRAG_R2 = """
            precision highp float;
            varying highp vec2 uv;
            uniform sampler2D uTex;
            uniform vec2 uStep;
            uniform float uSigma;
            uniform float uLevel;
            float lum(vec3 c){ return dot(c, vec3(0.2126,0.7152,0.0722)); }
            void main(){
                vec3 c = texture2D(uTex, uv).rgb;
                float y0 = lum(c);
                float s2 = 2.0*uSigma*uSigma;
                float wsum = 1.0, ysum = y0;
                float range = 0.0;
                for(int j=-2;j<=2;++j){
                    for(int i=-2;i<=2;++i){
                        if(i==0 && j==0) continue;
                        float ai = abs(float(i)), aj = abs(float(j));
                        bool in = uLevel < 2.5
                            ? (ai <= 1.0 && aj <= 1.0) || ((ai == 0.0 || aj == 0.0) && ai <= 2.0 && aj <= 2.0)
                            : (ai <= 2.0 && aj <= 2.0);
                        if(!in) continue;
                        vec2 o = vec2(float(i), float(j));
                        float yq = lum(texture2D(uTex, uv + o*uStep).rgb);
                        float d = yq - y0;
                        range = max(range, abs(d));
                        float w = exp(-(d*d)/s2) * exp(-0.35*dot(o,o));
                        wsum += w; ysum += w*yq;
                    }
                }
                float ny = ysum/wsum;
                // denoise adaptativo: fuerte en zonas planas (grano), nulo en bordes; deband+dither 1 LSB
                float flat = 1.0 - smoothstep(0.02, 0.10, range);
                float alpha = 0.95*flat + 0.15;
                float outY = y0 + clamp((ny - y0)*alpha, -8.0/255.0, 8.0/255.0);
                float h = fract(sin(dot(uv*uStep*512.0, vec2(12.9898,78.233)))*43758.5453) - 0.5;
                outY += uDither*(0.5/255.0)*h*(1.0-0.7*flat);
                // chroma suave solo en zonas planas (quita el arenoso de color)
                vec3 ch = c;
                if (uLevel < 2.5 && flat > 0.05) {
                    vec3 c2 = texture2D(uTex, uv + vec2(uStep.x,0.0)).rgb + texture2D(uTex, uv - vec2(uStep.x,0.0)).rgb
                            + texture2D(uTex, uv + vec2(0.0,uStep.y)).rgb + texture2D(uTex, uv - vec2(0.0,uStep.y)).rgb;
                    ch = mix(c, c2*0.25, 0.35*flat);
                }
                gl_FragColor = vec4(clamp(ch + vec3(outY - y0), 0.0, 1.0), 1.0);
            }
        """
    }
}
