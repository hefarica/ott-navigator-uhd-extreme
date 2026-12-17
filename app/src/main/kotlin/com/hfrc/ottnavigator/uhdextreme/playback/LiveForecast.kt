package com.hfrc.ottnavigator.uhdextreme.playback

import kotlin.math.roundToInt

/** Per-player, per-LAB statistics. No account, address, pictures or per-packet allocation. */
internal class LiveForecast {
    data class Decision(val goal: Int, val reads: Int, val urgent: Boolean, val prepare: Boolean,
        val kbps: Long, val silent: Long, val drainMs: Long, val caution: Int, val paced: Boolean)
    private class History(var timeToPicture: Long = 3500, var variation: Long = 0)
    private val history = mutableMapOf<String,History>()
    private var time = -1L
    private var prevBytes = 0L
    private var prevLevel = 0L
    private var prevPosition = 0L
    private var loadingSince = -1L
    private var riskSince = -1L
    private var pacedSince = -1L
    private var rate = 0L
    private var loss = 0L
    private var panic = false
    private var lastEvent = -1L

    fun reset() {
        time = -1L
        loadingSince = -1L
        riskSince = -1L
        pacedSince = -1L
        lastEvent = -1L
        panic = false
        rate = 0L
        loss = 0L
    }

    fun recovered(key: String, ms: Long) {
        val h = history.getOrPut(key) { History() }
        val sample = ms.coerceIn(300,45_000)
        h.timeToPicture = if (sample > h.timeToPicture) (h.timeToPicture + 3*sample)/4
            else (7*h.timeToPicture+sample)/8
    }

    fun sample(key: String, b: BufferPolicy, now: Long, bytes: Long, lastByte: Long, pos: Long,
               level: Long, loading: Boolean, playing: Boolean, returning: Boolean,
               filtered: Boolean, dropped: Boolean, limit: Int, segmented: Boolean): Decision {
        val h = history.getOrPut(key) { History() }
        val dt = now - time
        val fresh = time < 0 || dt !in 100..3000 || bytes < prevBytes || pos < prevPosition
        if (!loading || fresh) {
            loadingSince = -1
            riskSince = -1
            loss = 0
        }
        if (loading && loadingSince < 0) loadingSince = now
        val quiet = if (!loading || segmented) 0L else (now - maxOf(loadingSince,lastByte)).coerceIn(0,60000)
        if (!fresh && loading) {
            val instant = ((bytes-prevBytes)*8000/dt).coerceIn(0,b.maxBps*2)
            rate = if (rate == 0L) instant else (rate*3+instant)/4
            val decline = ((prevLevel-level)*1000/dt).coerceIn(-2000,1500)
            loss = (loss*2+decline)/3
            if (playing && !returning && pos > prevPosition) {
                val debt = (prevLevel-level).coerceIn(0,b.jitterMs.toLong())
                h.variation = maxOf(debt,(h.variation*31+debt)/32)
            }
        }
        val horizon = (b.segmentMs.toLong()*b.prefetchSegments).coerceAtMost(b.maxMs.toLong())
        val overhead = (if (filtered) b.stallMs else 0) + (if (dropped) b.stallMs else 0)
        val extra = minOf(b.jitterMs.toLong(),h.variation+overhead)
        val margin = maxOf(b.minMs.toLong(),h.timeToPicture+extra+b.stallMs)
        val desired = if (!b.adaptive || b.lowLatency) b.targetMs else maxOf(b.targetMs.toLong(),
            margin+b.segmentMs, minOf(horizon,b.targetMs.toLong())+extra).toInt()
        val goal = minOf(limit,b.maxMs,desired).coerceAtLeast(3000)
        val caution = maxOf(goal*b.floorPct/100,margin.toInt()).coerceAtMost(goal)
        val pct = (100*level/goal).toInt().coerceIn(0,100)
        val slow = loading && !fresh && (quiet >= b.stallMs ||
            loss > 320 && (segmented || rate < minOf(b.floorBps,b.targetBps)))
        if (!slow) riskSince = -1L else if (riskSince < 0L) riskSince = now
        val eta = if (loss > 100) level*1000/loss else Long.MAX_VALUE
        val danger = slow && (now-riskSince >= 400 || quiet >= b.stallMs + 400L)
        val prepare = b.prediction && danger && !returning && playing &&
            (level <= caution || eta <= horizon || quiet >= b.stallMs*2L)
        if (returning || danger || level < caution || dropped) panic = true
        else if (pct >= b.recoveryPct) panic = false
        val urgent = returning || ((panic || ApeLocal.replenish(now)) && level < goal) || !playing
        val reads = when {
            !b.continuous || segmented -> 1
            returning -> 12
            level >= goal -> 1
            else -> ((if (urgent) b.prefetchSegments else minOf(3,b.prefetchSegments)) *
                b.pressure(pct)).roundToInt().coerceIn(1,12)
        }
        // A paced linear server often delivers only one second per second, even with
        // a healthy link. Allow a small reserve to accrue, without another request.
        val flowing = !segmented && b.adaptive && !b.lowLatency && playing && !returning && loading &&
            !fresh && pos > prevPosition && level in 1500L until caution.toLong() &&
            quiet < b.stallMs && rate > 0L
        if (!flowing) { if (!playing || level >= caution || !loading || returning) pacedSince = -1L }
        else if (pacedSince < 0) pacedSince = now
        if (fresh || level >= goal || !playing) lastEvent = -1L
        if (flowing && pacedSince >= 0 && now-pacedSince >= 10_000L && level < b.minMs &&
            lastEvent < 0) lastEvent = now
        if (level >= maxOf(b.minMs,goal*b.recoveryPct/100) || returning || !playing || !loading ||
            b.lowLatency || !b.adaptive || segmented) lastEvent = -1L
        time = now
        prevPosition = pos
        prevLevel = level
        prevBytes = bytes
        return Decision(goal,reads,urgent,prepare,rate/1000,quiet,eta,caution,lastEvent >= 0)
    }
}
