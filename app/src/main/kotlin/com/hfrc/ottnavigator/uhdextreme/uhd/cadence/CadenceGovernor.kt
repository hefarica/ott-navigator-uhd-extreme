package com.hfrc.ottnavigator.uhdextreme.uhd.cadence

import android.util.Log
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Puerto Kotlin de krystal_route/cadence.py (oraculo Python; paridad verificada por harness JVM).
 *
 * CONVENCION DE UNIDADES (corregido tras revision externa F1/F2):
 *  - estimate()/onPtsUs(): las marcas de tiempo son NANOSEGUNDOS. La entrada publica es onPtsUs(us)
 *    porque MediaCodec/Media3 entregan presentationTimeUs; la conversion us->ns es explicita y
 *    con satagio (fuera de rango -> muestra ignorada, nunca overflow).
 *  - onPresentedNs(nowNs): reloj monotonico en NANOSEGUNDOS (System.nanoTime()).
 *  - presentedFps es una proporcion (fps presentados / fps origen), acotada [0,1.5].
 * Entradas invalidas (NaN, infinito, <=0, tiempos no positivos) se descartan (fail-closed:
 * se mantiene el ultimo estado valido; nunca se propaga NaN/inf).
 * Determinista: ventana fija, sin estado que crezca; redondeo HALF_EVEN (igual que round() de Python).
 */
object CadenceGovernor {
    const val TAG = "UHDCAD"
    val PANEL = doubleArrayOf(23.976, 24.0, 25.0, 29.97, 30.0, 50.0, 59.94, 60.0)
    private val PROFILE = mapOf(
        23.976 to "film_23_976", 24.0 to "film_24", 25.0 to "pal_25", 29.97 to "ntsc_29_97",
        30.0 to "ntsc_30", 50.0 to "pal_50", 59.94 to "ntsc_59_94", 60.0 to "ntsc_60",
    )
    private const val NS_PER_S = 1e9
    /** Limites fisicos: fps origen 1..1000; intervalo 1 ms..10 s. Fuera de ahi es ruido o error. */
    private const val MIN_NS = 1_000_000L
    private const val MAX_NS = 10_000_000_000L

    private fun ok(x: Double) = !x.isNaN() && !x.isInfinite()
    private fun okFps(fps: Double) = ok(fps) && fps > 0.0 && fps <= 1000.0

    /** Redondeo identico a round(x, digits) de Python (half-even sobre el valor binario exacto). */
    fun rnd(x: Double, digits: Int): Double {
        if (!ok(x)) return Double.NaN
        return try {
            BigDecimal(x).setScale(digits, RoundingMode.HALF_EVEN).toDouble()
        } catch (_: Throwable) { x }
    }

    fun classify(fps: Double): Double? {
        if (!okFps(fps)) return null
        for (p in PANEL) if (abs(fps - p) / p < 0.012) return p
        return null
    }

    data class Plan(
        val displayHz: Double,
        val k: Int,
        val judder: Double?,
        val profile: String,
        val vfr: Boolean,
        val presentRatio: Double = 0.0,
        val bottleneck: String = "none",
    )

    fun panelPlan(fps: Double, panelHz: Double = 60.0, vfr: Boolean = false): Plan {
        if (!okFps(fps)) return Plan(if (ok(panelHz) && panelHz > 0) panelHz else 60.0, 0, null, "unknown", vfr)
        var best: DoubleArray? = null
        for (hz in PANEL) for (k in 1..3) {
            val target = fps * k
            val err = abs(hz - target) / target
            if (best == null || err < best[0]) best = doubleArrayOf(err, hz, k.toDouble())
        }
        var err = best!![0]
        val hz = best!![1]
        val k = best!![2].toInt()
        if (abs(fps - 24.0) < 0.2 && hz == 60.0) err = max(err, 1 / 3.0 * 0.2)
        val c = classify(fps)
        return Plan(hz, k, rnd(err, 5), if (c != null) PROFILE[c] ?: "custom" else if (vfr) "vfr" else "custom", vfr)
    }

    data class Est(val fps: Double, val jitterCv: Double, val vfr: Boolean, val n: Int, val medianMs: Double, val intervalsNs: DoubleArray = DoubleArray(0))

    /**
     * Fluidez (meta del proyecto, docs/FLUENCY.md): para senal 50 fps se busca p95<=20 ms, ningun
     * intervalo >30 ms y A/V<20 ms. A 25 fps cada cuadro dura 40 ms: mismo umbral seria falso positivo,
     * por eso los umbrales son relativos al periodo (gt30 = period*1.5).
     */
    data class Fluency(val n: Int, val p95Ms: Double, val maxMs: Double, val gt30: Int, val gt60: Int, val dupFrames: Int, val gpuPasses: Int)

    /**
     * Igual que cadence.py: usa las ULTIMAS `window` marcas (Python: t[-window:]);
     * window==0 usa todas; window<0 usa las ultimas -window. Descarta intervalos <=0 o fuera de rango.
     * Devuelve null si no hay suficientes muestras validas o si el resultado no es finito.
     */
    fun estimate(timesNs: LongArray, window: Int = 90): Est? {
        if (timesNs.size < 4) return null
        val n0 = when {
            window > 0 -> min(timesNs.size, window)
            window < 0 -> min(timesNs.size, -window)
            else -> timesNs.size
        }
        if (n0 < 4) return null
        val start = timesNs.size - n0
        val d = DoubleArray(n0 - 1)
        var m = 0
        for (i in 1 until n0) {
            val prev = timesNs[start + i - 1]
            val cur = timesNs[start + i]
            if (cur <= prev) continue
            val x = (cur - prev).toDouble()
            if (!ok(x) || x < MIN_NS || x > MAX_NS) continue
            d[m++] = x
        }
        if (m < 3) return null
        val a = d.copyOf(m).also { it.sort() }
        val med = if (m % 2 == 1) a[m / 2] else (a[m / 2 - 1] + a[m / 2]) / 2.0
        var sum = 0.0
        for (i in 0 until m) sum += d[i]
        val mean = sum / m
        var ss = 0.0
        for (i in 0 until m) ss += (d[i] - mean).pow(2)
        val sd = sqrt(ss / m)
        val cv = if (mean > 0) sd / mean else 1.0
        val fps = NS_PER_S / med
        if (!ok(fps) || !ok(cv) || !ok(med)) return null
        return Est(rnd(fps, 3), rnd(cv, 4), cv > 0.08, m, rnd(med / 1e6, 3), d.copyOf(m))
    }

    /** Perfil ADN por canal: memoria acotada, alpha 0.2, determinista, fail-closed ante entradas invalidas. */
    class Adn(private val alpha: Double = 0.2) {
        var fps = 0.0; var cv = 0.0; var vfr = false; var presentRatio = 1.0; var updates = 0
        fun feed(e: Est?, presentedFps: Double?): Adn {
            if (e == null || !okFps(e.fps) || !ok(e.jitterCv) || e.jitterCv < 0.0) return this
            val a = if (updates == 0) 1.0 else alpha.coerceIn(0.01, 1.0)
            fps = if (updates == 0) e.fps else fps + a * (e.fps - fps)
            cv = if (updates == 0) e.jitterCv else cv + a * (e.jitterCv - cv)
            vfr = if (updates < 3) e.vfr else (vfr && e.vfr)
            if (presentedFps != null && ok(presentedFps) && presentedFps > 0.0 && fps > 0.0) {
                val r = min(1.5, presentedFps / fps)
                if (ok(r)) presentRatio = if (updates == 0) r else presentRatio + a * (r - presentRatio)
            }
            updates++
            return this
        }
        fun plan(panelHz: Double = 60.0): Plan {
            val p = panelPlan(fps, panelHz, vfr)
            return p.copy(presentRatio = rnd(presentRatio, 3), bottleneck = bottleneck())
        }
        fun bottleneck(): String = when {
            !ok(presentRatio) -> "render"
            presentRatio < 0.75 -> "render"
            cv > 0.25 -> "network"
            else -> "none"
        }
    }

    /** Ventana rodante (LongArray fija). cap<=0 -> 90 (nunca lanza). Ignora marcas no positivas. */
    class Window(cap: Int = 90) {
        private val cap: Int = if (cap > 0) cap else 90
        private val buf = LongArray(this.cap)
        private var n = 0; private var head = 0
        fun push(t: Long) {
            if (t <= 0L) return
            buf[head] = t; head = (head + 1) % this.cap; if (n < this.cap) n++
        }
        fun snapshot(): LongArray {
            val out = LongArray(n)
            for (i in 0 until n) out[i] = buf[(head - n + i + this.cap) % this.cap]
            return out
        }
        fun size() = n
        fun clear() { n = 0; head = 0 }
    }

    @Volatile private var lastLogNs = 0L
    private val winPts = Window()
    private val winPresented = Window()
    val adn = Adn()
    @Volatile var last: String = ""
    @Volatile var presentedFps: Double = 0.0
    @Volatile var lastBottleneck: String = "none"

    /** fps presentados (proporcion de fuente); NaN/inf/negativos se ignoran. */
    fun setPresented(f: Double) { if (ok(f) && f >= 0.0) presentedFps = f }

    /** PTS en MICROSEGUNDOS (MediaCodec). Conversion explicita a ns con saturacion. */
    @Volatile var lastFluency: Fluency? = null
    @Volatile private var lastPtsUs = 0L
    @Volatile private var dupCount = 0
    @Volatile private var gpuPasses = 0
    /** Cada llamada de etapa GPU (una por cuadro de entrada). Sirve para contar pasadas por PTS. */
    fun noteGpuPass() { gpuPasses++ }

    /** Reglas de fluidez desde assets/metadata/fluency.json (krystal.fluency/1); default integrado si falla. */
    @Volatile var gtRel = 1.5
    @Volatile var geRel = 3.0
    @Volatile var refreshOwner = "media3_only_if_seamless"
    fun loadFluency(ctx: android.content.Context) {
        runCatching {
            val txt = ctx.assets.open("metadata/fluency.json").bufferedReader().use { it.readText() }
            val o = org.json.JSONObject(txt)
            val j = o.optJSONObject("judder")
            if (j != null) {
                val a = j.optDouble("threshold_gt_ms_relative", gtRel); if (a.isFinite() && a > 1.0 && a < 10.0) gtRel = a
                val b = j.optDouble("threshold_ge_ms_relative", geRel); if (b.isFinite() && b > a && b < 20.0) geRel = b
            }
            refreshOwner = o.optString("single_refresh_owner", refreshOwner)
        }
    }

    private fun fluency(e: Est): Fluency {
        val a = e.intervalsNs.copyOf().also { it.sort() }
        val n = a.size
        val p95 = if (n == 0) 0.0 else a[(n * 95 / 100).coerceAtMost(n - 1)] / 1e6
        val med = if (n == 0) 0.0 else a[n / 2]
        val th30 = if (med > 0) med * gtRel else 30e6
        val th60 = if (med > 0) med * geRel else 60e6
        var g30 = 0; var g60 = 0
        for (x in a) { if (x > th30) g30++; if (x > th60) g60++ }
        return Fluency(n, rnd(p95, 3), if (n == 0) 0.0 else rnd(a[n - 1] / 1e6, 3), g30, g60, dupCount, gpuPasses)
    }

    @Volatile private var dbgLeft = 14
    @Volatile private var lastDbgUs = 0L
    fun onPtsUs(ptsUs: Long) {
        if (lastPtsUs != 0L && ptsUs == lastPtsUs) dupCount++
        lastPtsUs = ptsUs
        if (dbgLeft > 0) { dbgLeft--; Log.i(TAG, "ptsUs=" + ptsUs + " d=" + (if (lastDbgUs == 0L) 0L else ptsUs - lastDbgUs)); lastDbgUs = ptsUs }
        if (ptsUs <= 0L) return
        val ns = try { Math.multiplyExact(ptsUs, 1000L) } catch (_: ArithmeticException) { return }
        if (ns <= 0L) return
        onMark(winPts, ns)
    }

    /** Alias de compatibilidad: onPts = onPtsUs (microsegundos). */
    fun onPts(ptsUs: Long) = onPtsUs(ptsUs)
    /** Alias de compatibilidad: onPresented(ms, fps) -> conversion explicita ms->ns y setPresented(fps). */
    fun onPresented(nowMs: Long, presentedFps: Double) {
        setPresented(presentedFps)
        if (nowMs <= 0L) return
        val ns = try { Math.multiplyExact(nowMs, 1_000_000L) } catch (_: ArithmeticException) { return }
        onPresentedNs(ns)
    }
    /** Reloj monotonico en NANOSEGUNDOS (System.nanoTime / elapsedRealtimeNanos). */
    fun onPresentedNs(nowNs: Long) {
        if (nowNs <= 0L) return
        onMark(winPresented, nowNs)
    }

    private fun onMark(win: Window, tNs: Long) {
        win.push(tNs)
        if (win.size() < 6) return
        val now = System.nanoTime()
        if (lastLogNs != 0L && now - lastLogNs < 1_000_000_000L) return
        lastLogNs = now
        val e = estimate(win.snapshot()) ?: return
        adn.feed(e, presentedFps)
        val p = adn.plan()
        val fl = fluency(e); lastFluency = fl
        lastBottleneck = p.bottleneck
        val line = "fps=" + e.fps + " cv=" + e.jitterCv + (if (e.vfr) " VFR" else "") + " adn=" + r2(adn.fps) +
            " med=" + e.medianMs + "ms n=" + e.n + " present=" + r2(adn.presentRatio) + " hz=" + p.displayHz + " k=" + p.k + " judder=" + p.judder +
            " profile=" + p.profile + " bottleneck=" + p.bottleneck + " p95=" + fl.p95Ms + "ms max=" + fl.maxMs + "ms gt30=" + fl.gt30 + " gt60=" + fl.gt60 + " dup=" + fl.dupFrames + " gpu=" + fl.gpuPasses
        last = line
        Log.i(TAG, line)
    }

    /** Limpia TODO el estado (cambio de canal/stop). Determinista: tras reset el objeto es como nuevo. */
    fun reset() {
        winPts.clear(); winPresented.clear()
        lastLogNs = 0L; last = ""; dbgLeft = 14; lastDbgUs = 0L; lastPtsUs = 0L; dupCount = 0; gpuPasses = 0; lastFluency = null; lastBottleneck = "none"; presentedFps = 0.0
        adn.fps = 0.0; adn.cv = 0.0; adn.vfr = false; adn.presentRatio = 1.0; adn.updates = 0
    }
    private fun r2(x: Double) = if (ok(x)) Math.rint(x * 100) / 100 else Double.NaN
}
