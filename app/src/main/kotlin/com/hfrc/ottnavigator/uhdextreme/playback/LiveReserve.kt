package com.hfrc.ottnavigator.uhdextreme.playback

/** Pacing policy for one progressive live body. Never opens a parallel prefetch. */
internal class LiveReserve(val maxMs: Int, private val panicMs: Int, private val cap: Int) {
    enum class Phase { START, FILL, CRUISE, RECOVER, MEMORY }
    @Volatile var phase = Phase.START
        private set
    private var rebuffers = 0
    private var inRebuffer = false
    private var high = 0L
    private var pumping = true
    private var returning = false
    @Volatile var target = maxMs
        private set
    @Volatile var usedBytes = 0
        private set
    @Volatile var byteLimit = cap
        private set
    private var gapMs = 2000
    private var leadMs = 0
    // Profile-free playback keeps its own forecast threshold, including an urgent refill.
    private fun refillGap() = if(requested>0) minOf(gapMs,(target/24).coerceIn(250,500)) else gapMs
    @Synchronized fun visualLead(ms: Int): Int {
        leadMs = ms.coerceIn(0,750)
        return minOf(leadMs,(refillGap()-250).coerceAtLeast(0))
    }
    // The selected target must also survive the independent forecast.protect call.
    private var requested = 0
    private var customStart = 0
    private var customResume = 0
    @Synchronized fun profile(goal: Int, start: Int, resume: Int) {
        requested = if (goal > 0) goal.coerceIn(3000,maxMs) else 0
        customStart = start
        customResume = resume
        if (requested > 0) configure(start,resume,requested)
    }
    @Synchronized fun protect(goal: Int, maxBytes: Int, urgent: Boolean, stallMs: Int) {
        val next = if (requested>0) requested else goal.coerceIn(3000,maxMs)
        if (next > target && phase != Phase.MEMORY) pumping = true
        target = next
        byteLimit = minOf(maxBytes,cap)
        gapMs = if (urgent) 250 else stallMs.coerceIn(350,1000)
    }
    private var startMs = 550L
    private var resumeMs = 1800L
    private val floor get() = minOf(panicMs, target / 2)
    private val resume get() = target - minOf(2500, target / 8)
    @Synchronized fun configure(start: Int, resume: Int, goal: Int) {
        val chosen = if (requested>0) requested else goal.coerceIn(3000,maxMs)
        if (chosen > target && phase != Phase.MEMORY) pumping = true
        target = chosen
        startMs = (if (requested>0) customStart else start).toLong().coerceIn(300L,target.toLong()/2)
        resumeMs = (if (requested>0) customResume else resume).toLong().coerceIn(startMs,target.toLong()-500)
    }

    @Synchronized fun reset(reconnecting: Boolean = false) {
        requested = 0
        leadMs = 0
        returning = reconnecting
        lastReturnBufferMs = -1
        lastReturnMinimumMs = -1
        lastReturnAtCap = false
        phase = Phase.START
        high = 0L
        usedBytes = 0
        byteLimit = cap
        gapMs = 2000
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
        // A replacement source is a new MediaPeriod. Media3 can therefore send
        // rebuffer=false even when the viewer has already experienced a cut.
        val threshold = when {
            rebuffer && rebuffers > 1 -> minOf(target.toLong()-500,maxOf(3200L,resumeMs+800))
            returning || rebuffer -> resumeMs
            else -> startMs
        }
        // Normal playback uses the active LAB threshold. At the allocation cap
        // loading must stop. Allow draining there only, or both sides can deadlock.
        val memoryBound = allocated >= byteLimit && ms > 0L && ms < threshold &&
            (!returning || phase == Phase.MEMORY)
        val ready = ms >= threshold || memoryBound
        if (ready) {
            if (returning) {
                lastReturnMinimumMs = threshold
                lastReturnBufferMs = ms
                lastReturnAtCap = memoryBound
            }
            returning = false
        }
        return ready
    }
    var lastReturnMinimumMs: Long = -1
        private set
    var lastReturnBufferMs: Long = -1
        private set
    var lastReturnAtCap: Boolean = false
        private set

    @Synchronized fun load(ms: Long, allocated: Int): Boolean {
        usedBytes = allocated
        if (ms >= target || allocated >= byteLimit) {
            high = ms
            pumping = false
            phase = if (ms >= target) Phase.CRUISE else Phase.MEMORY
            return false
        }
        // Start replenishing early without changing the user's start, resume,
        // target, byte cap or the low-memory guard.
        val threshold = (refillGap()-leadMs).coerceAtLeast(250)
        if (phase == Phase.MEMORY || ms < floor || high - ms >= threshold || ms <= target - threshold && !pumping) {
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
