package com.hfrc.ottnavigator.uhdextreme.playback

/** Pacing policy for one progressive live body. Never opens a parallel prefetch. */
internal class LiveReserve(val maxMs: Int, private val panicMs: Int, private val cap: Int) {
    enum class Phase { START, FILL, CRUISE, RECOVER }
    @Volatile var phase = Phase.START
        private set
    private var rebuffers = 0
    private var inRebuffer = false
    private var high = 0L
    private var pumping = true
    private var returning = false
    private var baseTarget = maxMs
    private var target = maxMs
    @Synchronized fun demand(level: Int, ceilingMs: Int) {
        target = if (level >= 2) ceilingMs.coerceIn(baseTarget,maxMs) else baseTarget
        if (level > 0) pumping = true
    }
    private var startMs = 550L
    private var resumeMs = 1800L
    private val floor get() = minOf(panicMs, target / 2)
    private val resume get() = target - minOf(2500, target / 8)
    @Synchronized fun configure(start: Int, resume: Int, goal: Int) {
        baseTarget = goal.coerceIn(3000,maxMs)
        target = baseTarget
        startMs = start.toLong().coerceIn(300L,target.toLong()/2)
        resumeMs = resume.toLong().coerceIn(startMs,target.toLong()-500)
    }

    @Synchronized fun reset(reconnecting: Boolean = false) {
        target = baseTarget
        returning = reconnecting
        phase = Phase.START
        high = 0L
        inRebuffer = false
        rebuffers = 0
        pumping = true
    }
    @Synchronized fun ready(ms: Long, rebuffer: Boolean, allocated: Int): Boolean {
        if (rebuffer && !inRebuffer) {
            rebuffers++
            inRebuffer = true
            phase = Phase.RECOVER
            pumping = true
        }
        // Refill normally immediately after the first playable body. Do not make a
        // reconnect pay the full profile startup or post-rebuffer threshold.
        val threshold = if (returning) minOf(startMs,350L) else if (!rebuffer) startMs else if (rebuffers == 1) resumeMs else minOf(target.toLong()-500,maxOf(3200L,resumeMs+800))
        val ready = ms >= threshold || (allocated >= cap && ms > 0L)
        if (ready) returning = false
        return ready
    }
    @Synchronized fun load(ms: Long, allocated: Int): Boolean {
        if (ms >= target || allocated >= cap) {
            high = ms
            pumping = false
            phase = Phase.CRUISE
            return false
        }
        if (ms < floor || high - ms >= 2000L) {
            pumping = true
            phase = if (high > 0L || inRebuffer) Phase.RECOVER else if (ms < startMs) Phase.START else Phase.FILL
        } else if (ms <= resume) {
            pumping = true
            if (phase != Phase.RECOVER) phase = Phase.FILL
        }
        if (ms >= floor && inRebuffer) inRebuffer = false
        return pumping
    }
}
