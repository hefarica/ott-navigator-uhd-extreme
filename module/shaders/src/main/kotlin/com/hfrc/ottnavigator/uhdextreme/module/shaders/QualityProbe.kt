package com.hfrc.ottnavigator.uhdextreme.module.shaders

import android.opengl.GLES20
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Medidor de calidad de la FUENTE (lo que llega), en device, sin MediaProjection.
 * Reduce el cuadro de entrada a 160x90 en un FBO propio, lo lee con glReadPixels (57 KB)
 * y calcula en un hilo aparte: ruido (varianza del Laplaciano en zonas planas),
 * nitidez (varianza del Laplaciano), bloqueos (energia de diferencias en bordes de 8x8)
 * y contraste (desviacion estandar de luma). Log UHDQ cada 6 s. Nunca lanza.
 */
object QualityProbe {
    const val TAG = "UHDQ"
    private const val W = 320
    private const val H = 180
    @Volatile var last: String = "n/a"
    private var texId = 0
    private var fboId = 0
    private val px = ByteBuffer.allocateDirect(W * H * 4).order(ByteOrder.nativeOrder())
    private var busy = false
    private var lastNs = 0L

    private fun initGl() {
        val t = IntArray(1); GLES20.glGenTextures(1, t, 0); texId = t[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, W, H, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        val f = IntArray(1); GLES20.glGenFramebuffers(1, f, 0); fboId = f[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, texId, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
    }

    /** Renderiza inputTex a 160x90, lo lee y lanza el calculo en otro hilo. Llamar en hilo GL. */
    fun sample(inputTexId: Int, draw: (Int) -> Unit) {
        val now = System.nanoTime()
        if (busy || now - lastNs < 6_000_000_000L) return
        lastNs = now
        try {
            if (fboId == 0) initGl()
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
            GLES20.glViewport(0, 0, W, H)
            draw(inputTexId)
            px.position(0)
            GLES20.glReadPixels(0, 0, W, H, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, px)
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            busy = true
            val copy = ByteArray(W * H * 4); px.position(0); px.get(copy)
            Thread({ compute(copy) }, "uhd-q").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }.start()
        } catch (t: Throwable) {
            busy = false
            runCatching { GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0) }
            Log.w(TAG, "probe fallo: " + t.javaClass.simpleName)
        }
    }

    private fun compute(b: ByteArray) {
        try {
            val y = FloatArray(W * H)
            for (i in 0 until W * H) {
                val r = b[i * 4].toInt() and 255; val g = b[i * 4 + 1].toInt() and 255; val bb = b[i * 4 + 2].toInt() and 255
                y[i] = (0.299f * r + 0.587f * g + 0.114f * bb) / 255f
            }
            var mean = 0f; for (v in y) mean += v; mean /= y.size
            var varS = 0f; for (v in y) varS += (v - mean) * (v - mean); val std = kotlin.math.sqrt(varS / y.size)
            var lapS = 0f; var lapN = 0; var flatLap = 0f; var flatN = 0
            var block = 0f; var blockN = 0
            for (j in 1 until H - 1) for (i in 1 until W - 1) {
                val c = y[j * W + i]
                val lap = 4 * c - y[j * W + i - 1] - y[j * W + i + 1] - y[(j - 1) * W + i] - y[(j + 1) * W + i]
                lapS += lap * lap; lapN++
                val gx = y[j * W + i + 1] - y[j * W + i - 1]; val gy = y[(j + 1) * W + i] - y[(j - 1) * W + i]
                val grad = gx * gx + gy * gy
                if (grad < 1e-5f) { flatLap += lap * lap; flatN++ }
                // bloqueos: frontera de macrobloque (cada 8 px de la fuente 1920 -> ~1 px de 160? usar rejilla 8 px)
                if (i % 6 == 0) { val d = y[j * W + i] - y[j * W + i - 1]; block += d * d; blockN++ }
            }
            val sharp = lapS / lapN
            val noise = if (flatN > 50) flatLap / flatN else 0f
            val blk = if (blockN > 0) block / blockN else 0f
            last = "src_std=" + f(std) + " src_sharp=" + f(sharp) + " src_noise=" + f(noise) + " src_block=" + f(blk)
            Log.i(TAG, last)
        } catch (t: Throwable) {
            Log.w(TAG, "compute fallo: " + t.javaClass.simpleName)
        } finally { busy = false }
    }
    private fun f(x: Float) = String.format(java.util.Locale.ROOT, "%.5f", x)
}
