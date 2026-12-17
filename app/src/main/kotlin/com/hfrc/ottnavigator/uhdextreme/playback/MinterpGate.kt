package com.hfrc.ottnavigator.uhdextreme.playback

import android.util.Log

/**
 * minterpolate (ME + MC + blend, estilo FFmpeg) registrado como modulo EXPERIMENTAL y
 * APAGADO por defecto. No esta cableado al pipeline de video: no existe una medicion en TV
 * que muestre que la interpolacion de movimiento sostiene la cadencia, por lo que el gate
 * lo rechaza siempre hasta que `debug.uhd.minterp=1` se active Y se cumplan todas las
 * condiciones: fuente <= 1080p, cadencia >= 50 fps sostenida (liveBudget.measuredFps),
 * GPU sin caida y escalon de degradacion 0. Con cualquier fallo devuelve false y el
 * pipeline queda intacto (passthrough). No se presenta como activo.
 */
object MinterpGate {
    const val TAG = "UHDMINTERP"
    private var propReadNs = 0L
    private var propOn = false
    private var propSeen = false

    /** Lee debug.uhd.minterp una vez cada 2 s. */
    private fun enabledNow(nowNs: Long): Boolean {
        if (nowNs - propReadNs < 2_000_000_000L) return propOn
        propReadNs = nowNs
        val p = runCatching {
            val c = Class.forName("android.os.SystemProperties")
            val m = c.getMethod("get", String::class.java, String::class.java)
            (m.invoke(null, "debug.uhd.minterp", "0") as String).trim()
        }.getOrNull() ?: "0"
        val on = p == "1" || p.equals("on", true)
        if (on && !propSeen) Log.w(TAG, "minterpolate solicitado por flag; solo <=1080p y fps>=50 sostenido")
        propSeen = propSeen || on
        propOn = on
        return on
    }

    /** True solo si la interpolacion es admisible AHORA; nunca activa nada por si sola. */
    fun eligible(width: Int, height: Int, measuredFps: Float, degradeStep: Int, nowNs: Long): Boolean {
        if (width <= 0 || height <= 0) return false
        if (width.toLong() * height > 1920L * 1080L) return false
        if (degradeStep > 0) return false
        if (measuredFps < 50f) return false
        return enabledNow(nowNs)
    }

    fun reset() { propReadNs = 0L; propOn = false; propSeen = false }
}
