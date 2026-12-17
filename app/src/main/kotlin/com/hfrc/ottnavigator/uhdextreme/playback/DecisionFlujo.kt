package com.hfrc.ottnavigator.uhdextreme.playback

/** Pure decision policy. No clock, network, player or image side effects. */
internal object DecisionFlujo {
    fun work(prior: LongArray?, cost: LongArray, running: Boolean): LongArray? {
        if (!running || prior == null || prior[2]!=cost[2] || prior[0]>cost[0] ||
            prior[1]<0 || cost[1]<prior[1]) return null
        return longArrayOf(cost[0]-prior[0],cost[1]-prior[1])
    }

    fun allow(previous: Boolean, candidate: Boolean, play: Boolean, busy: Boolean,
              denied: Boolean, attempts: Int, buffered: Long, playing: Boolean): Boolean {
        if (!play || busy || denied) return false
        // Respect the existing stalled-render watchdog. A new transport alarm
        // must never throw away a usable tail while it is still playing.
        if (previous) return true
        return candidate && attempts in 0..2 && buffered >= 0 && (!playing || buffered <= 750L)
    }

    fun reason(status: Int, imbalance: Long?, lowDisk: Boolean, demand: Boolean,
               stage: String, continuity: String, buffering: Boolean): String = when {
        status in listOf(401,403,407,429) -> "HTTP_REJECTED"
        imbalance != null && imbalance != 0L -> "CHECK_ACCOUNTING"
        stage == "QUEUE_NOT_SERVED" && demand -> "DELIVERY_BLOCKED"
        stage == "SERVED_NO_GROWTH" && demand -> "MEDIA_NOT_ADVANCING"
        stage == "NO_INPUT" && demand -> "NO_INPUT_OBSERVED"
        continuity == "STALL" -> "PLAYBACK_STALLED"
        continuity == "VIDEO_HELD" || continuity == "AUDIO_HELD" || continuity == "POSITION_HELD" -> continuity
        buffering -> "BUFFERING_UNATTRIBUTED"
        lowDisk -> "CACHE_LIMIT"
        continuity == "PROGRESS" -> "PROGRESS"
        else -> "NO_CONCLUSION"
    }

    /** A low-delay budget can only be selected after a real manifest confirms it.
     * Use the native player for edge offsets. An HTTP suffix never implies LL.
     */
    fun target(normal: Int, lowDelay: Boolean, ceiling: Int, partMs: Long, jitterMs: Long): Int {
        val cap = ceiling.coerceIn(3,180)
        if (!lowDelay) return normal.coerceIn(3,cap)
        val part = partMs.coerceIn(100,2000)
        val dynamic = (part * 3 + jitterMs.coerceIn(0,3000)*2 + 999)/1000
        return dynamic.toInt().coerceIn(3,minOf(8,cap))
    }
}
