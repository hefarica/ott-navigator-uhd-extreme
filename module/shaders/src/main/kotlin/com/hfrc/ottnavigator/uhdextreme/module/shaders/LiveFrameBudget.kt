package com.hfrc.ottnavigator.uhdextreme.module.shaders

/** Per-live-session fast loop. Does not replace the profile's long-window P95 controller.
 * Levels are filter costs, not fake video resolutions. Never downscale the output buffer.
 * Feed completed GPU samples only. Missing values cannot promote a level.
 */
class LiveFrameBudget(
    fps: Float = 30f,
    private val changed: (Level, String) -> Unit = { _, _ -> },
) {
    enum class Level { FIT, MOBILE, DETAIL }
    @Volatile var level = Level.MOBILE
        private set
    @Volatile var limitNs = threshold(fps)
        private set
    @Volatile var lastCostNs: Long? = null
        private set
    private var cap = Level.DETAIL
    private var late = 0
    private var stable = 0
    private var thermal = 0
    private var detectRate = false
    private var previousUs = -1L
    private var interval = 0L
    private var intervals = 0

    // MPEG-TS often carries no Format.frameRate. Use eight consistent PTS deltas.
    @Synchronized fun frame(ptsUs: Long) {
        if (!detectRate) return
        val dt = ptsUs - previousUs
        val first = previousUs == -1L
        previousUs = ptsUs
        if (first || dt !in 8_000L..100_000L || kotlin.math.abs(dt - interval) > 1_000L) {
            interval = dt
            intervals = if (!first && dt in 8_000L..100_000L) 1 else 0
            return
        }
        interval = (interval * intervals + dt) / ++intervals
        if (intervals >= 8) {
            limitNs = interval * 800L
            detectRate = false
            stable = 0
            late = 0
        }
    }

    @Synchronized fun newStream(fps: Float) {
        limitNs = threshold(fps)
        detectRate = !fps.isFinite() || fps !in 1f..240f
        previousUs = -1L
        intervals = 0
        late = 0
        stable = 0
        lastCostNs = null
        move(minOf(cap,Level.MOBILE),"stream")
    }

    @Synchronized fun sample(costNs: Long?) {
        if (costNs == null || costNs <= 0L) {
            lastCostNs = null
            stable = 0
            late = 0
            return
        }
        lastCostNs = costNs
        if (costNs > limitNs) {
            stable = 0
            if (++late >= 2) stepDown("over_80")
        } else {
            late = 0
            if (++stable >= 120) {
                stable = 0
                val next = Level.values()[(level.ordinal + 1).coerceAtMost(cap.ordinal)]
                move(next,"stable_120")
            }
        }
    }

    /** External input when the decoder reports an actual burst, distinct from GPU time. */
    @Synchronized fun dropped(count: Int) {
        if (count <= 0) return
        stable = 0
        if (count >= 2) stepDown("renderer_drops")
    }

    @Synchronized fun thermalStatus(raw: Int) {
        if (raw == thermal || raw !in 0..6) return
        thermal = raw
        late = 0
        stable = 0
        cap = when {
            raw >= 4 -> Level.FIT
            raw == 3 -> Level.MOBILE
            else -> Level.DETAIL
        }
        if (raw >= 3) {
            val down = if (raw >= 4) 2 else 1
            move(minOf(cap,Level.values()[(level.ordinal-down).coerceAtLeast(0)]),"thermal_" + raw)
        }
        // Cooling removes the cap. It does not promote before 120 real samples.
    }

    private fun stepDown(reason: String) {
        late = 0
        stable = 0
        move(Level.values()[(level.ordinal-1).coerceAtLeast(0)],reason)
    }
    private fun move(target: Level, reason: String) {
        if (level == target) return
        level = target
        changed(target,reason)
    }
    companion object {
        private fun threshold(fps: Float): Long {
            val rate = fps.takeIf { it.isFinite() && it in 1f..240f } ?: 30f
            return (800_000_000.0 / rate).toLong()
        }
    }
}
