package com.hfrc.ottnavigator.uhdextreme.uhd.vpp

import kotlin.math.roundToInt

/** UI counts are intervals between callbacks. Video counts are decoder deltas, never scanout. */
internal data class CadenceSample(
    val durationMs: Long,
    val uiFrames: Int,
    val uiP95Ms: Double?,
    val uiMissed: Int?,
    val refreshHz: Double?,
    val videoRendered: Int?,
    val videoDropped: Int?,
    val videoFps: Double?,
)

/** Single-threaded, fixed storage. Frame timestamps and elapsed realtime have different origins. */
internal class CadenceWindow {
    private val intervalsNs = LongArray(512)
    private var count = 0
    private var discontinuity = false
    private var previousFrameNs = -1L
    private var previousMs = -1L
    private var previousHz: Double? = null
    private var previousRendered: Int? = null
    private var previousDropped: Int? = null

    fun reset() {
        previousFrameNs = -1L
        previousMs = -1L
        previousHz = null
        previousRendered = null
        previousDropped = null
        count = 0
        discontinuity = false
    }

    fun frame(frameTimeNs: Long) {
        if (previousFrameNs >= 0L) {
            val gap = frameTimeNs - previousFrameNs
            if (gap <= 0L || count == intervalsNs.size) discontinuity = true
            else intervalsNs[count++] = gap
        }
        previousFrameNs = frameTimeNs
    }

    fun sample(nowMs: Long, refreshHz: Double?, rendered: Int?, dropped: Int?): CadenceSample {
        val duration = if (previousMs < 0L) 0L else (nowMs - previousMs).coerceAtLeast(0L)
        val hz = refreshHz?.takeIf { it.isFinite() && it > 0 && it <= 1000 }
        val validTime = duration in 1L..3000L // The stats loop ticks once a second.
        val r = rendered?.takeIf { it >= 0 }
        val d = dropped?.takeIf { it >= 0 }
        val dr = delta(r, previousRendered)
        val dd = delta(d, previousDropped)
        // Either counter rolling back indicates a new decoder. A perpetual 0/0 can also
        // mean that a tunnel provides no counters, so don't claim a drop-free interval.
        val validVideo = validTime && dr != null && dd != null && (r != 0 || d != 0)

        var coveredNs = 0L
        var missed = 0
        for (index in 0 until count) {
            val gap = intervalsNs[index]
            coveredNs += gap
            if (hz != null) {
                val periods = (gap * hz / 1_000_000_000.0).roundToInt()
                missed += (periods - 1).coerceAtLeast(0)
            }
        }
        // Withhold UI metrics on partial windows (screen off, callback suspension),
        // timer stalls, overflow or refresh switches. Keep valid independent video data.
        val uiValid = validTime && !discontinuity && count > 0 && hz == previousHz &&
            coveredNs in (duration * 750_000L)..(duration * 1_250_000L)
        val p95Ms = if (uiValid) {
            intervalsNs.sort(0, count)
            intervalsNs[(95 * count - 1) / 100] / 1_000_000.0
        } else null
        val result = CadenceSample(
            durationMs = duration,
            uiFrames = if (uiValid) count else 0,
            uiP95Ms = p95Ms,
            uiMissed = if (uiValid && hz != null) missed else null,
            refreshHz = hz,
            videoRendered = if (validVideo) dr else null,
            videoDropped = if (validVideo) dd else null,
            videoFps = if (validVideo) dr * 1000.0 / duration else null,
        )
        if (!uiValid && previousMs >= 0L) previousFrameNs = -1L
        count = 0
        discontinuity = false
        previousMs = nowMs
        previousHz = hz
        previousRendered = r
        previousDropped = d
        return result
    }

    private fun delta(current: Int?, previous: Int?): Int? =
        if (current == null || previous == null || current < previous) null else current - previous
}
