package com.hfrc.ottnavigator.uhdextreme.playback

import android.util.Log
import com.hfrc.ottnavigator.uhdextreme.module.shaders.NlmTuning

/**
 * Regla fail-closed de los filtros GL sobre la ruta HW directa (MediaCodec + GL chain).
 * Orden de degradacion pedido (de menos a mas agresivo):
 *   escalon 0: todo ON (GL + NL-means nivel del presupuesto)
 *   escalon 1: NLM un nivel abajo
 *   escalon 2: NLM OFF
 *   escalon 3: HOLD_NATIVE (sin GL, scaler de hardware) durante 30 s, luego reintento desde 0.
 * Cada escalon exige cadencia < 28 fps SOSTENIDA 3 s (nunca por defecto; el passthrough
 * solo llega al final de la escalera). Minterp esta registrado pero apagado (ver MinterpGate).
 * No toca el reloj A/V: OutputClocks sigue siendo la unica fuente de sincronia.
 */
object ShaderLiveGate {
    const val TAG = "UHDGLES"
    const val MIN_FPS = 28f
    const val SUSTAIN_MS = 3_000L
    const val RETRY_MS = 30_000L
    @Volatile var enabled = true
    @Volatile var holdUntilMs = 0L
    @Volatile var nativeForced = false
    @Volatile var step = 0; private set
    private var lowSinceMs = 0L
    private var lastFps = 0f

    private fun applyStep(s: Int, why: String) {
        step = s
        when (s) {
            0, 1 -> { NlmTuning.degrade = s; nativeForced = false }
            2 -> { NlmTuning.degrade = 2; nativeForced = false }
            else -> { NlmTuning.degrade = 2; nativeForced = true }
        }
        Log.w(TAG, "degradacion escalon=" + s + " (" + why + ")")
    }

    /** Devuelve true si hay que forzar la ruta nativa (sin shaders) AHORA. */
    fun observe(fps: Float, nowMs: Long): Boolean {
        if (!enabled) return false
        if (fps > 0f) lastFps = fps
        if (nowMs < holdUntilMs) { nativeForced = true; return true }
        if (step >= 3 && nowMs >= holdUntilMs) {
            applyStep(0, "fin de cooldown, reintento GL fps=" + lastFps)
            lowSinceMs = 0L
        }
        if (fps in 0.01f..(MIN_FPS - 0.01f)) {
            if (lowSinceMs == 0L) lowSinceMs = nowMs
            if (nowMs - lowSinceMs >= SUSTAIN_MS) {
                lowSinceMs = 0L
                if (step < 3) applyStep(step + 1, "fps=" + fps + " < " + MIN_FPS + " durante 3 s")
                if (step >= 3) holdUntilMs = nowMs + RETRY_MS
            }
        } else if (step < 3) lowSinceMs = 0L
        return nativeForced
    }

    fun reset() {
        lowSinceMs = 0L; holdUntilMs = 0L; nativeForced = false; lastFps = 0f
        step = 0; NlmTuning.reset()
    }
}
