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
    private val floor = minOf(panicMs, maxMs / 2)
    private val resume = maxMs - minOf(2500, maxMs / 8)
    @Synchronized fun reset() {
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
        val threshold = if (!rebuffer) 550L else if (rebuffers == 1) 1800L else 3200L
        return ms >= threshold || (allocated >= cap && ms > 0L)
    }
    @Synchronized fun load(ms: Long, allocated: Int): Boolean {
        if (ms >= maxMs || allocated >= cap) {
            high = ms
            pumping = false
            phase = Phase.CRUISE
            return false
        }
        if (ms < floor || high - ms >= 2000L) {
            pumping = true
            phase = if (high > 0L || inRebuffer) Phase.RECOVER else if (ms < 550L) Phase.START else Phase.FILL
        } else if (ms <= resume) {
            pumping = true
            if (phase != Phase.RECOVER) phase = Phase.FILL
        }
        if (ms >= floor && inRebuffer) inRebuffer = false
        return pumping
    }
}
