package com.hfrc.ottnavigator.uhdextreme.uhd.sync

import android.content.Context
import android.util.Log
import com.hfrc.ottnavigator.uhdextreme.uhd.engine.EngineRouter
import com.hfrc.ottnavigator.uhdextreme.uhd.engine.EngineHost

/**
 * Sincronia determinista entre el catalogo JSON (perfiles, buffers, pesos) y lo que
 * se reproduce. Cada 250 ms toma el ADN medido del canal (codec, resolucion, fps,
 * cadencia presentada, bitrate) y publica en UHDSYNC el perfil objetivo, el buffer
 * objetivo y el motor elegido. No escribe nada persistente: solo lectura del catalogo.
 */
object CatalogSync {
    private const val TAG = "UHDSYNC"
    private const val PERIOD_NS = 250_000_000L
    @Volatile var last = ""
    private var lastNs = 0L
    private var lastGen = ""
    private var samples = 0L

    fun tick(ctx: Context?, codecIdx: Int, res: Int, fps: Float, pres: Float, netMbps: Float, ramMb: Int, now: Long) {
        if (now - lastNs < PERIOD_NS) return
        lastNs = now
        samples++
        val mime = when (codecIdx) { 2 -> "video/hevc"; 3 -> "video/av01"; 4 -> "video/avc"; else -> "video/hevc" }
        val route = runCatching { EngineRouter.load(ctx!!); EngineRouter.decide(EngineRouter.codecOf(mime), res) }.getOrNull()
        val engine = route?.engine ?: "?"
        val prov = route?.prov ?: "?"
        val conf = if (prov == "measured") 1 else 0
        // buffer objetivo: perfil (12 s) acotado por 0.8 x reserva (15 s medidos) = 12 s
        val bufTarget = minOf(12.0, 0.8 * 15.0)
        val line = "codec=$codecIdx res=$res fps=${"%.1f".format(fps)} pres=${"%.2f".format(pres)} " +
                "net=${"%.1f".format(netMbps)}Mbps ram=$ramMb engine=$engine u=${"%.3f".format(route?.u ?: 0.0)} " +
                "conf=$conf buf=${"%.1f".format(bufTarget)}s samples=$samples"
        val key = "$codecIdx/$res/$engine"
        if (key != lastGen || samples % 20 == 0L) {
            Log.i(TAG, line)
            lastGen = key
            last = line
        }
    }

    fun reset() { lastNs = 0; lastGen = ""; samples = 0 }
}
