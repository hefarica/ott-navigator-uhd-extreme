package com.hfrc.ottnavigator.uhdextreme.playback

import kotlin.math.abs
import kotlin.math.roundToInt

/** Observation only: Media3, not this monitor, owns the video-surface rate hint. */
internal class AdaptiveCadence {
    private var previous: Long? = null
    private var track: Any? = null
    private var period = 0.0
    private var count = 0
    private var updatedMs: Long? = null

    @Synchronized fun reset() { track = null; previous = null; period = 0.0; count = 0; updatedMs = null }

    @Synchronized fun onFrame(ptsUs: Long, nowMs: Long, currentTrack: Any? = null) {
        if (ptsUs < 0) { reset(); return }
        if (track != currentTrack || updatedMs?.let { nowMs - it !in 0..1500 } == true) reset()
        track = currentTrack
        val last = previous
        previous = ptsUs
        updatedMs = nowMs
        if (last == null) return
        val d = ptsUs - last
        if (d !in 4000L..100000L) { period = 0.0; count = 0; return }
        if (count == 0 || abs(d - period) > maxOf(1100.0, period * 0.025)) {
            period = d.toDouble(); count = 1
        } else {
            val weight = (count + 1).coerceAtMost(480)
            period += (d - period) / weight
            count = weight
        }
    }

    @Synchronized fun observed(nowMs: Long): Double? = updatedMs?.let {
        if (nowMs - it !in 0..1500 || count < 16 || period * count < 1_000_000.0) null
        else 1_000_000.0 / period
    }

    companion object {
        fun nearMultiple(fps: Double?, hz: Double?): Boolean? {
            if (fps == null || hz == null || !fps.isFinite() || !hz.isFinite() || fps !in 10.0..240.0 || hz <= 0) return null
            val multiple = (hz / fps).roundToInt().coerceAtLeast(1)
            return abs(hz - fps * multiple) < 0.005
        }
    }
}
