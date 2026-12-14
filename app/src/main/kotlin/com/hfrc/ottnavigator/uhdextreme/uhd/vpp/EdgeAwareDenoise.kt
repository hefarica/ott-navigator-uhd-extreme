package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.PassthroughShaderProgram
import java.util.concurrent.atomic.AtomicLong

/** One spatial pass at source size for eligible clear SDR video. No history across seeks. */
internal class EdgeAwareDenoise : GlEffect {
    private val draws = AtomicLong()
    fun takeDraws(): Long = draws.getAndSet(0)
    @Volatile var started = false
        private set

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        // A stream can change after admission. Never run the BT.709 kernel on an HDR texture.
        if (useHdr) return PassthroughShaderProgram()
        return try {
            Program()
        } catch (error: GlUtil.GlException) {
            throw VideoFrameProcessingException.from(error)
        }
    }

    private inner class Program : BaseGlShaderProgram(false, 1) {
        private val shader = GlProgram(VERTEX, FRAGMENT).apply {
            setBufferAttribute("aPosition", GlUtil.getNormalizedCoordinateBounds(), 4)
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            shader.setFloatsUniform("uTexel", floatArrayOf(1f / inputWidth, 1f / inputHeight))
            return Size(inputWidth, inputHeight)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                shader.use()
                shader.setSamplerTexIdUniform("uImage", inputTexId, 0)
                shader.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GlUtil.checkGlError()
                draws.incrementAndGet()
                started = true
            } catch (error: GlUtil.GlException) {
                throw VideoFrameProcessingException.from(error, presentationTimeUs)
            }
        }

        override fun release() {
            try {
                shader.delete()
            } catch (error: GlUtil.GlException) {
                throw VideoFrameProcessingException.from(error)
            } finally {
                super.release()
            }
        }
    }

    companion object {
        const val MODEL = "edge-aware-sdr-v1"

        private const val VERTEX = """
            attribute vec4 aPosition;
            varying highp vec2 vUv;
            void main() {
                gl_Position = aPosition;
                vUv = aPosition.xy * 0.5 + 0.5;
            }
        """

        // A single edge disables smoothing across its axis. Opposite taps share a
        // weight, so a linear ramp cancels exactly. Thresholds are in working RGB.
        private const val FRAGMENT = """
            precision highp float;
            varying highp vec2 vUv;
            uniform sampler2D uImage;
            uniform vec2 uTexel;

            float distanceToCenter(vec4 delta) {
                float y = dot(delta.rgb, vec3(0.2126, 0.7152, 0.0722));
                vec2 chroma = abs(delta.rb - y);
                float edge = max(abs(y) / 0.032, max(chroma.x, chroma.y) / 0.040);
                return max(edge, abs(delta.a) * 255.0);
            }

            vec3 pairDelta(vec4 a, vec4 b) {
                float edge = max(distanceToCenter(a), distanceToCenter(b));
                float weight = 1.0 - smoothstep(0.25, 1.0, edge);
                return weight * (a.rgb + b.rgb);
            }

            void main() {
                vec2 dx = vec2(uTexel.x, 0.0);
                vec2 dy = vec2(0.0, uTexel.y);
                vec4 c = texture2D(uImage, vUv);
                vec4 l = texture2D(uImage, vUv - dx);
                vec4 r = texture2D(uImage, vUv + dx);
                vec4 d = texture2D(uImage, vUv - dy);
                vec4 u = texture2D(uImage, vUv + dy);
                vec3 lo = min(c.rgb, min(min(l.rgb, r.rgb), min(d.rgb, u.rgb)));
                vec3 hi = max(c.rgb, max(max(l.rgb, r.rgb), max(d.rgb, u.rgb)));
                vec3 delta = pairDelta(l - c, r - c) + pairDelta(d - c, u - c);
                gl_FragColor = vec4(clamp(c.rgb + 0.125 * delta, lo, hi), c.a);
            }
        """
    }
}
