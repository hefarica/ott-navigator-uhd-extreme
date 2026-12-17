package com.hfrc.ottnavigator.uhdextreme.uhd.route

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import com.hfrc.ottnavigator.lab.OutputClocks
import com.hfrc.ottnavigator.uhdextreme.playback.PlaybackShaderController
import com.hfrc.ottnavigator.uhdextreme.playback.ShaderMode
import java.util.Locale

/**
 * Consulta la LUT edge (assets/krystal/route_lut.bin) una vez por segundo con mediciones reales y
 * aplica solo la decision segura: si el solver pide HW_DIRECT y la cadena GL esta ACTIVE, se pide
 * el fallback nativo. Buffer/contenedor/preferencia se registran como telemetria UHDROUTE; no se
 * fuerzan aqui (viven en LiveLoadControl/Flujo) para no introducir regresiones.
 * Entradas que no se miden se declaran como tales en el log: bitrate de red NO se mide en este
 * cableado; se usa el bitrate declarado del formato como proxy de demanda.
 */
object RouteAdvisor {
    private const val TAG = "UHDROUTE"
    private const val PERIOD_NS = 1_000_000_000L
    private const val LOG_NS = 5_000_000_000L
    @Volatile private var ctx: Context? = null
    @Volatile private var loaded = false
    private var lastTick = 0L
    private var lastLog = 0L
    private var lastGen = Long.MIN_VALUE
    @Volatile private var url: String = ""
    private var engineGen = Long.MIN_VALUE

    fun init(context: Context) {
        if (ctx != null) return
        val app = context.applicationContext
        ctx = app
        runCatching { com.hfrc.ottnavigator.uhdextreme.uhd.cadence.CadenceGovernor.loadFluency(app) }
        runCatching { com.hfrc.ottnavigator.uhdextreme.module.shaders.NlmTuning.ptsListener = { com.hfrc.ottnavigator.uhdextreme.uhd.cadence.CadenceGovernor.onPtsUs(it) } }
        runCatching { app.assets.open("krystal/route_lut.bin").use { loaded = RouteLut.load(it) } }
            .onFailure { Log.w(TAG, "lut no carga: " + it.message) }
        Log.i(TAG, "lut loaded=" + loaded + " cells=" + RouteLut.cellsCount)
    }

    fun reset(gen: Long, url: String = "") {
        this.url = url
        lastGen = gen
        lastTick = 0L
    }

    fun tick(player: ExoPlayer, pair: OutputClocks, gen: Long) {
        if (!loaded || gen != lastGen) return
        val now = SystemClock.elapsedRealtimeNanos()
        if (now - lastTick < PERIOD_NS) return
        lastTick = now
        val vf = player.videoFormat ?: return
        val mime = vf.sampleMimeType ?: return
        val codec = codecIndex(mime, vf.codecs)
        val res = resTier(vf.height)
        if (engineGen != gen) {
            engineGen = gen
            com.hfrc.ottnavigator.uhdextreme.uhd.engine.EngineHost.onBegin(ctx ?: return, url, mime, res)
        }
        val fps = vf.frameRate.takeIf { it > 1f && it < 121f } ?: 25f
        val pres = (pair.presentedFps() / fps).coerceIn(0f, 1.5f)
        runCatching { com.hfrc.ottnavigator.uhdextreme.uhd.cadence.CadenceGovernor.setPresented(pair.presentedFps().toDouble()) }
        val netMbps = (vf.bitrate.takeIf { it > 0 }?.toFloat() ?: 0f) / 1e6f
        val ramMb = availableRamMb()
        val hw = true
        if (com.hfrc.ottnavigator.uhdextreme.playback.ShaderLiveGate.observe(pair.presentedFps(), SystemClock.elapsedRealtime())) {
            com.hfrc.ottnavigator.uhdextreme.playback.PlaybackShaderController.requestNative("ShaderLiveGate cadencia < 28 fps")
        }
        com.hfrc.ottnavigator.uhdextreme.uhd.sync.CatalogSync.tick(ctx, codec, res, fps, pres, netMbps, ramMb, now)
        // Fase A de buffer/LL no se fuerza aqui: solo telemetria (ver revision critica).
        val a = RouteLut.decide(codec, res, pres, netMbps, ramMb, hw)
        val conf = RouteLut.confidence(codec, res, pres, netMbps, ramMb, hw)
        if (a == 0) return
        if (!loaded) return
        val motor = RouteLut.motor(a)
        val active = PlaybackShaderController.liveStatusMode() == ShaderMode.ACTIVE
        if (motor != "HW_GL" && active) {
            PlaybackShaderController.requestNative(
                "route: motor=" + motor + " pres=" + fmt(pres) + " gl activo -> fallback nativo")
        }
        if (now - lastLog >= LOG_NS) {
            lastLog = now
            Log.i(TAG, "motor=" + motor + " cont=" + RouteLut.container(a) +
                " buf=" + RouteLut.bufferMs(a) + "ms seg=" + RouteLut.segmentMs(a) +
                " ll=" + RouteLut.lowLatency(a) + " pref=" + RouteLut.prefer(a) +
                " gl=" + RouteLut.gl(a) + " conf=" + conf + " codec=" + codec + " res=" + res +
                " pres=" + fmt(pres) + " fps=" + fmt(fps) + " declared_mbps=" + fmt(netMbps) +
                " ram_mb=" + ramMb + " active_gl=" + active)
        }
    }

    private fun codecIndex(mime: String, codecs: String?): Int = when (mime.lowercase(Locale.ROOT)) {
        "video/avc" -> 0
        "video/hevc" -> if (codecs?.lowercase(Locale.ROOT)?.let { it.contains("hvc1.2") || it.contains("hev1.2") } == true) 2 else 1
        "video/av01" -> 3
        else -> 4
    }

    private fun resTier(h: Int): Int = when {
        h <= 720 -> 0
        h <= 1080 -> 1
        h <= 1440 -> 2
        else -> 3
    }

    private fun availableRamMb(): Int = runCatching {
        val c = ctx ?: return -1
        val am = c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        (mi.availMem / (1024L * 1024L)).toInt()
    }.getOrDefault(-1)

    private fun fmt(f: Float): String = String.format(Locale.ROOT, "%.2f", f)
}
