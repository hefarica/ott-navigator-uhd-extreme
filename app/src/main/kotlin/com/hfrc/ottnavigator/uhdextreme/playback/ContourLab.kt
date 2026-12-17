package com.hfrc.ottnavigator.uhdextreme.playback

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import cristal.metadata.CristalMetadata.Profile
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ContourPass
import org.json.JSONObject
import java.security.MessageDigest

/** Frame eligibility has no transport, timer, heat or decoder-counter inputs.
 * A pause produces no frames. It does not reset the configured filter. */
internal object ContourWindow {
    fun state(direct: Boolean, supported: Boolean, restricted: Boolean, known: Boolean): String = when {
        direct -> "NATIVE"
        !supported -> "SIZE"
        restricted -> "PROTECTED"
        !known -> "TRANSFER_UNKNOWN"
        else -> "ARMED"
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
    // A linear HDR source plus one same-size FP16 output. Media3 owns final fit.
    fun hdrBytes(w: Int,h: Int) = if(w !in 1..3840 || h !in 350..2160) Long.MAX_VALUE
        else w.toLong()*h*18L + 16777216L + 262144L
    fun permitsHdr(w: Int,h: Int): Boolean {
        available = headroom()
        return enabled(h) && hdrBytes(w,h) <= available
    }
    @Volatile private var selected = 0
    @Volatile private var enhance = false
    private var imported: Profile? = null
    private fun effective() = if (enhance && selected == 0 && profiles.size == 12) 1 else selected
    @Volatile var status = "Original"
        private set
    private var key = ""
    private var lastHeight = -1
    private var lastTransfer = -1
    private val thermalHistory = ThermalWindow()
    private var pass = idle
    private var count = 0L
    private var lastCount = 0L
    private var state = "OFF"

    fun load(context: Context) {
        cristal.krystal.Lab.init(context)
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

    /** Keep native GrainX ceilings for the detected stream, even for custom IDs.
     * Rebuild only the coefficients on catalogue changes. Keep the active track. */
    private var usedLab = false
    private fun prepare(setting: Setting, height: Int, hdr: Boolean) {
        val p = imported
        val resolved = com.hfrc.ottnavigator.lab.Arranque.current()?.takeIf { Lectura4.active() }
        usedLab = resolved != null
        val lab = resolved?.profile(key)
        val noise = (p?.denoiseMilli ?: lab?.denoiseMilli)?.let { setting.gx.amount(it/1000f) } ?: setting.noise
        val detail = (p?.detailMilli ?: lab?.detailMilli)?.let { setting.gx.detail(it/1000f) } ?: setting.detail
        val f = gain(height.coerceIn(350,2160),effective()==2,hdr)
        pass = ContourPass(setting.gx.amount((noise*f).coerceAtMost(.45f)),
            setting.gx.detail((detail*f).coerceAtMost(.25f)))
        count = 0
        lastCount = 0
    }

    @Synchronized fun overlay(profile: Profile?, forceAdaptive: Boolean) {
        if (imported === profile && enhance == forceAdaptive) return
        imported = profile
        enhance = forceAdaptive
        if (!enabled()) {
            ContourPass.current = null
            status = label()
            state = "OFF"
            pass = idle
            count = 0
            lastCount = 0
            return
        }
        val setting = profiles[key]
        if (setting != null) {
            prepare(setting,lastHeight,lastTransfer == C.COLOR_TRANSFER_HLG || lastTransfer == C.COLOR_TRANSFER_ST2084)
        }
        ContourPass.current = if (state == "ARMED" && setting != null) pass else idle
    }

    @Suppress("UNUSED_PARAMETER")
    fun policy(mode: Int, valid: Boolean, height: Int, hdr: Boolean): Boolean =
        valid && mode in 1..2 && height in 350..2160

    fun gain(h: Int, gentle: Boolean, hdr: Boolean): Float {
        // Anchor at HD. Preserve the profile's own profile-specific ceilings.
        val grad = when {
            h < 720 -> 1f + .10f*(720-h)/370f
            h <= 1080 -> 1f
            else -> 1f - .25f*(h-1080)/1080f
        }
        return grad * (if (gentle) .8f else 1f) * (if (hdr) .85f else 1f)
    }
    fun enabled(height: Int = 720) = policy(effective(),TomaDna.active?.sha == TomaDna.PIN || Lectura4.active(),height,false)
    private fun label() = when {
        profiles.size != 12 -> "Ajuste no disponible"
        effective() == 0 -> "Original"
        !enabled() -> "Disponible en TOMA 3.0 y 3.1"
        selected == 2 -> "Suave · SDR y HDR 350p–4K"
        else -> "Adaptativo · SDR y HDR 350p–4K"
    }

    @Synchronized fun reset() {
        cristal.krystal.Lab.reset()
        key = ""
        lastHeight = -1
        lastTransfer = -1
        bpp = null
        grainStatus = "GRAIN-X · sin muestra"
        pass = idle
        count = 0
        lastCount = 0
        state = if (enabled()) "WAIT" else "OFF"
        status = label()
        ContourPass.current = if (enabled()) idle else null
    }

    // Retain the existing 921 ABI. Only the signal and the selected visual mode
    // are inputs to ContourWindow. The network still receives its original samples.
    @Suppress("UNUSED_PARAMETER")
    @Synchronized fun sample(p: ExoPlayer, id: String, rule: DnaRule, now: Long,
                            drops: Int, buffer: Long, direct: Boolean, observed: Double) {
        val setting = profiles[id]
        if (!enabled() || setting == null) return
        val format = p.videoFormat
        val height = format?.height ?: -1
        val transfer = format?.colorInfo?.colorTransfer ?: -1
        val hdr = transfer == C.COLOR_TRANSFER_HLG || transfer == C.COLOR_TRANSFER_ST2084
        if (key != id || height != lastHeight || transfer != lastTransfer ||
            usedLab != Lectura4.active()) {
            reset()
            key = id
            lastHeight = height
            lastTransfer = transfer
            prepare(setting,height,hdr)
        }
        bpp = format?.let { setting.gx.bpp(it.averageBitrate,it.width,it.height,observed) }
        val info = when(setting.gx.verdict(bpp)) {
            "OK" -> "pista sobre el mínimo"
            "GRAIN_RISK" -> "pista bajo el mínimo"
            else -> "sin datos de tasa"
        }
        grainStatus = "GRAIN-X local · " + id + " · clase propuesta " + setting.gx.id + " · " + info
        val heat = if (Build.VERSION.SDK_INT >= 29)
            runCatching { power?.currentThermalStatus ?: -1 }.getOrDefault(-1) else -1
        thermalHistory.sample(now,heat)
        state = ContourWindow.state(
            direct,
            format != null && enabled(format.height) && format.width in 1..3840,
            format?.drmInitData != null || format?.sampleMimeType == "video/dolby-vision",
            hdr || transfer == C.COLOR_TRANSFER_SDR
        )
        cristal.krystal.Lab.sample(p,id)
        ContourPass.current = if (state == "ARMED") pass else idle
        lastCount = count
        count = pass.draws.get()
        status = label() + " · " + id + " · " + when {
            count > lastCount -> "dibujos GL " + count
            state == "ARMED" -> "en espera de dibujos GL"
            state == "NATIVE" -> "salida nativa"
            else -> state
        }
    }

    @Synchronized fun cost(out: JSONObject) {
        out.put("contour_state",state)
            .put("contour_frames_delta",if(state=="ARMED") (count-lastCount).coerceAtLeast(0) else 0)
            .put("contour_noise",if(count>lastCount) pass.amount.toDouble() else JSONObject.NULL)
            .put("contour_detail",if(count>lastCount) pass.detail.toDouble() else JSONObject.NULL)
    }
    @Synchronized fun report(o: JSONObject) {
        o.put("contour_sha256",if (Lectura4.active()) Lectura4.CONTOURS else if (profiles.size == 12) SEAL else JSONObject.NULL)
        cristal.krystal.Lab.report(o)
        o.put("heat_sustained", thermalHistory.sustained)
        o.put("heat_run_ms", thermalHistory.hotMs)
        o.put("cool_run_ms", thermalHistory.coolMs)
        o.put("visual_policy","CONTINUOUS_350_2160")
        o.put("transfer_id",lastTransfer)
        o.put("contour_mode",effective())
        o.put("contour_saved_mode",selected)
        o.put("contour_profile",imported?.id ?: key.ifEmpty { null } ?: JSONObject.NULL)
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
