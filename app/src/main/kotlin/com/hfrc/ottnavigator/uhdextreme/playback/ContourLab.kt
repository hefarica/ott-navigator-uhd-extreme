package com.hfrc.ottnavigator.uhdextreme.playback

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ContourPass
import org.json.JSONObject
import java.security.MessageDigest

/** The render counter is per decoder. No elapsed-time substitution for stable frames. */
internal class ContourWindow {
    private var first = -1
    private var last = -1
    private var until = 0L
    fun check(now: Long, frames: Int, stable: Int, drops: Int, bufferMs: Long,
              targetMs: Int, hot: Boolean, playing: Boolean): String {
        val reason = when {
            hot -> "THERMAL"
            drops > 0 -> "DROPS"
            !playing -> "PAUSED"
            frames < 0 || drops < 0 || frames < last -> "COUNTERS"
            bufferMs * 10 < targetMs * 3L -> "RESERVE"
            else -> null
        }
        last = frames
        if (reason != null) {
            first = -1
            if (hot || drops > 0 || reason == "RESERVE") until = now + 60_000L
            return reason
        }
        if (first < 0) first = frames
        if (now < until) return "COOLDOWN"
        return if (frames - first >= stable && stable > 0) "ARMED" else "WARMUP"
    }
}

internal object ContourLab {
    const val SEAL="0f37b7cbd01d78003959729e7458e00b0d840c4d7c56631a6b3ebdb30cb11ddb"
    private const val PREF = "contour-sdr-v1"
    private data class Setting(val noise: Float, val detail: Float, val gx: GrainX)
    private var bpp: Double? = null
    @Volatile var grainStatus = "GRAIN-X · sin muestra"
        private set
    private val idle = ContourPass(0f,0f)
    private var profiles = emptyMap<String,Setting>()
    private var power: PowerManager? = null
    private var memory: android.app.ActivityManager? = null
    @Volatile private var available = 0L
    // APE REA estimates input plus two output textures, overhead and 16 MiB.
    // The decoder and SurfaceFlinger allocations are outside this estimate.
    fun textureBytes(w: Int, h: Int, ow: Int, oh: Int): Long {
        if (w <= 0 || h <= 0 || ow <= 0 || oh <= 0) return Long.MAX_VALUE
        return kotlin.math.ceil((w.toDouble()*h + 2.0*ow*oh)*4*1.125 + 16777216).toLong()
    }
    private fun headroom(): Long = runCatching {
        val info = android.app.ActivityManager.MemoryInfo()
        memory?.getMemoryInfo(info)
        if (info.lowMemory) 0L else minOf(info.totalMem/10,
            (info.availMem-info.threshold).coerceAtLeast(0L))
    }.getOrDefault(0L)
    fun permits(w: Int,h: Int,ow: Int,oh: Int): Boolean {
        if (!enabled(h)) return false
        available = headroom()
        return textureBytes(w,h,ow,oh) <= available
    }
    @Volatile private var selected = 0
    @Volatile var status = "Original"
        private set
    private var key = ""
    private var meter = ContourWindow()
    private var pass = idle
    private var count = 0L
    private var lastCount = 0L
    private var state = "OFF"

    fun load(context: Context) {
        profiles = runCatching {
            val bytes = context.assets.open("contours.json").use { it.readBytes() }
            val hash = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            require(hash == SEAL)
            val doc = JSONObject(bytes.toString(Charsets.UTF_8))
            require(doc.getString("schema") == "cristal.contours/1" &&
                doc.getString("baseSha256") == TomaDna.PIN)
            val gx = doc.getJSONObject("grainX")
            require(gx.getString("version") == "1.0.1")
            val array = gx.getJSONArray("classes")
            require(array.length() == 4)
            val limits = (0 until array.length()).associate { i ->
                val spec = array.getJSONObject(i)
                val name = spec.getString("id")
                name to GrainX(name,spec.getDouble("bppFloor"),
                    spec.getDouble("spatialLuma").toFloat(),spec.getDouble("sharpLimit").toFloat())
            }
            require(limits.size == 4)
            val rows = doc.getJSONArray("profiles")
            require(rows.length() == 12)
            LabPolicy.ids.mapIndexed { i,id ->
                val row = rows.getJSONObject(i)
                require(row.getString("id") == id)
                val noise = row.getInt("denoiseMilli")
                val edge = row.getInt("detailMilli")
                require(noise in 1..450 && edge in 1..250)
                val spec = limits.getValue(row.getString("grainClass"))
                id to Setting(spec.amount(noise/1000f),spec.detail(edge/1000f),spec)
            }.toMap()
        }.getOrDefault(emptyMap())
        power = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        memory = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        available = headroom()
        selected = if (profiles.size == 12) context.getSharedPreferences(PREF,0)
            .getInt("mode",1).takeIf { it in 0..2 } ?: 0 else 0
    }

    @Synchronized fun choose(context: Context, requested: Int): String {
        require(requested in 0..2)
        if (profiles.size != 12) return "Ajuste no disponible · se conserva Original"
        context.getSharedPreferences(PREF,0).edit().putInt("mode",requested).apply()
        selected = requested
        reset()
        return status + " · vuelve a sintonizar si cambia la ruta"
    }

    fun policy(mode: Int, valid: Boolean, height: Int, hdr: Boolean): Boolean =
        valid && !hdr && height > 0 && when (mode) {
            1 -> height <= 1080
            2 -> height <= 2160
            else -> false
        }

    fun enabled(height: Int = 1) = policy(selected,TomaDna.active?.sha == TomaDna.PIN,height,false)
    private fun label() = when {
        profiles.size != 12 -> "Ajuste no disponible"
        selected == 0 -> "Original"
        !enabled() -> "Solo disponible en TOMA 3.0"
        selected == 2 -> "SDR hasta 4K"
        else -> "SDR hasta 1080p"
    }

    @Synchronized fun reset() {
        key = ""
        bpp = null
        grainStatus = "GRAIN-X · sin muestra"
        meter = ContourWindow()
        pass = idle
        count = 0
        lastCount = 0
        state = if (enabled()) "WAIT" else "OFF"
        status = label()
        ContourPass.current = if (enabled()) idle else null
    }

    @Synchronized fun sample(p: ExoPlayer, id: String, rule: DnaRule, now: Long,
                            drops: Int, buffer: Long, direct: Boolean, observed: Double) {
        val setting = profiles[id]
        if (!enabled() || setting == null) return
        if (key != id) {
            reset()
            key = id
            pass = ContourPass(setting.noise,setting.detail)
        }
        val format = p.videoFormat
        bpp = format?.let { setting.gx.bpp(it.averageBitrate,it.width,it.height,observed) }
        val info = when(setting.gx.verdict(bpp)) {
            "OK" -> "pista sobre el mínimo"
            "GRAIN_RISK" -> "pista bajo el mínimo"
            else -> "sin datos de tasa"
        }
        grainStatus = "GRAIN-X local · " + id + " · clase propuesta " + setting.gx.id + " · " + info
        val thermal = Build.VERSION.SDK_INT >= 29 &&
            (power?.currentThermalStatus ?: 0) >= PowerManager.THERMAL_STATUS_SEVERE
        val block = when {
            direct -> "NATIVE"
            format == null || !enabled(format.height) || format.width !in 1..3840 -> "SIZE"
            format.drmInitData != null || format.sampleMimeType == "video/dolby-vision" -> "PROTECTED"
            format.colorInfo?.colorTransfer != C.COLOR_TRANSFER_SDR -> "HDR_OR_UNKNOWN"
            PlaybackCoach.advice == Advice.STABLE -> "STABLE_MODE"
            else -> null
        }
        val frames = p.videoDecoderCounters?.renderedOutputBufferCount ?: -1
        val check = meter.check(now,frames,rule.stableFrames,drops,buffer,rule.targetMs,
            thermal,p.isPlaying && block == null)
        state = block ?: check
        ContourPass.current = if (state == "ARMED") pass else idle
        lastCount = count
        count = pass.draws.get()
        status = label() + " · " + id + " · " + when {
            count > lastCount -> "dibujos GL " + count
            state == "ARMED" -> "en espera de dibujos GL"
            state == "NATIVE" -> "salida nativa"
            state == "WARMUP" -> "verificando estabilidad"
            else -> state
        }
    }

    @Synchronized fun report(o: JSONObject) {
        o.put("contour_sha256",if (profiles.size == 12) SEAL else JSONObject.NULL)
        o.put("contour_mode",selected)
        o.put("rea_budget_bytes",available)
        val gx = profiles[key]?.gx
        o.put("grain_design_class",gx?.id ?: JSONObject.NULL)
        o.put("grain_track_bpp",bpp ?: JSONObject.NULL)
        o.put("grain_bpp_floor",gx?.floor ?: JSONObject.NULL)
        o.put("grain_track_verdict",gx?.verdict(bpp) ?: "UNCLASSIFIED")
        o.put("grain_live_execution_verified",false)
        o.put("contour_state",state)
        o.put("contour_draws",count)
        o.put("contour_delta",count-lastCount)
        o.put("contour_noise",if (count>lastCount) pass.amount.toDouble() else 0.0)
        o.put("contour_detail",if (count>lastCount) pass.detail.toDouble() else 0.0)
    }
}
