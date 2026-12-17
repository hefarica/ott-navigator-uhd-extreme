package com.hfrc.ottnavigator.uhdextreme.uhd.engine

import android.content.Context
import android.os.Build
import android.util.Log
import android.view.SurfaceView
import android.view.ViewGroup
import android.widget.FrameLayout

/**
 * Host de motores alternativos (libVLC / Shaka). Por defecto NO interfiere: el
 * motor activo es ExoPlayer. Se activa solo si `debug.uhd.engine` vale
 * "vlc" o "shaka" (o "auto": deja decidir a EngineRouter). La logica del solver
 * siempre se calcula y se registra (UHDENGINE) aunque el motor siga en ExoPlayer,
 * para comparar sin regresiones.
 */
object EngineHost {
    const val TAG = "UHDENGINE"
    private var host: FrameLayout? = null
    private var vlc: VlcEngine? = null
    private var shaka: ShakaEngine? = null
    @Volatile var activeEngine: String = "EXO_MEDIACODEC"; private set
    @Volatile var lastRoute: String = ""; private set

    /** Registra (o limpia) el contenedor donde se superpone el motor alternativo. */
    fun bind(f: FrameLayout?) { host = f }

    private fun forced(): String = runCatching {
        val c = Class.forName("android.os.SystemProperties")
        val m = c.getMethod("get", String::class.java, String::class.java)
        (m.invoke(null, "debug.uhd.engine", "") as String).lowercase()
    }.getOrNull() ?: ""

    fun onBegin(ctx: Context, url: String, codecMime: String?, res: Int) {
        runCatching {
            EngineRouter.load(ctx)
            val codec = EngineRouter.codecOf(codecMime)
            val r = EngineRouter.decide(codec, res) ?: return
            lastRoute = "${r.engine}/${r.codec}/res${r.res}/u=${"%.3f".format(r.u)}/${r.prov}"
            Log.i(TAG, "route=$lastRoute containers=" + r.containers.joinToString(","))
            val want = forced()
            if (want != "vlc" && want != "shaka") { activeEngine = "EXO_MEDIACODEC"; return }
            val h = host ?: run { Log.w(TAG, "sin host de motores"); return }
            if (!Build.SUPPORTED_ABIS.contains("arm64-v8a") && want == "vlc") { Log.w(TAG, "vlc: sin arm64"); return }
            stop()
            if (want == "vlc") {
                val sv = SurfaceView(ctx)
                h.removeAllViews(); h.addView(sv)
                vlc = VlcEngine(ctx).also { it.attach(sv); it.open(url) }
                activeEngine = "LIBVLC"
            } else {
                val sh = ShakaEngine(ctx).also { it.init(); h.removeAllViews(); h.addView(it.view); it.open(url) }
                shaka = sh
                activeEngine = "SHAKA_WEBVIEW"
            }
            Log.i(TAG, "engine=" + activeEngine + " for " + codec + " res" + res)
        }.onFailure { Log.w(TAG, "onBegin: " + it.message) }
    }

    fun onFinish() { runCatching { stop() }; activeEngine = "EXO_MEDIACODEC" }

    private fun stop() {
        runCatching { vlc?.release(); vlc = null; host?.removeAllViews() }
        runCatching { shaka?.release(); shaka = null }
    }
}
