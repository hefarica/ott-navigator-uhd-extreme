package com.hfrc.ottnavigator.uhdextreme.playback

/** One instance per media item. Presentation timestamps and scheduled release
 * times belong to different domains. Neither is a physical display callback. */
internal class PulsoVideo {
    private var previous = Long.MIN_VALUE
    private var start = Long.MIN_VALUE
    private var end = Long.MIN_VALUE
    private var before = Long.MIN_VALUE
    private var release = Long.MIN_VALUE
    private var n = 0
    private var reversed = 0
    private var repeated = 0
    private var largest = 0L
    private var maxSpacing = 0L
    private var previousNs = Long.MIN_VALUE
    @Synchronized fun accept(ptsUs: Long, scheduledNs: Long, nowNs: Long) {
        if (ptsUs == Long.MIN_VALUE || ptsUs == Long.MIN_VALUE + 1 || nowNs < 0) return
        if (n == 0) start = ptsUs
        if (previous != Long.MIN_VALUE) {
            if (ptsUs == previous) repeated++
            if (ptsUs < previous) reversed++
            else largest = maxOf(largest,ptsUs-previous)
        }
        if (previousNs != Long.MIN_VALUE && nowNs > previousNs)
            maxSpacing = maxOf(maxSpacing, nowNs - previousNs)
        previousNs = nowNs
        previous = ptsUs
        end = ptsUs
        before = nowNs
        release = scheduledNs
        n++
    }

    @Synchronized fun read(): LongArray? {
        if (n == 0) return null
        val value = longArrayOf(n.toLong(),start,end,before,release,reversed.toLong(),repeated.toLong(),largest,maxSpacing)
        n=0
        reversed=0
        repeated=0
        largest=0
        maxSpacing=0
        return value
    }
}
