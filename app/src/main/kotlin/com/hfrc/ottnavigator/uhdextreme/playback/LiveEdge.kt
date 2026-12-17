package com.hfrc.ottnavigator.uhdextreme.playback


/** One clock per TS extractor session. Compare in the 33-bit sender clock, never in
 * ExoPlayer's local position (which starts near zero after every reconnect).
 * The floor is a submitted video frame, not the tail of the downloaded buffer.
 */
internal class LiveEdgeClock(private val previousUs: Long? = null) {
    companion object {
        const val WRAP_US = (1L shl 33) * 1_000_000L / 90_000L
        private const val MAX_OVERLAP_US = 90_000_000L
        private const val MAX_SKIP_BYTES = 12L * 1024 * 1024
        fun delta(newUs: Long, oldUs: Long): Long {
            var diff = (newUs - oldUs) % WRAP_US
            if (diff < -WRAP_US / 2) diff += WRAP_US
            if (diff > WRAP_US / 2) diff -= WRAP_US
            return diff
        }
    }
    private var floorUs: Long? = null
    private var shiftUs = 0L
    private var waitingKey = false
    private var initialized = false
    val splicing get() = previousUs != null
    private var skippedBytes = 0L
    private var latestVideo = Long.MIN_VALUE
    private var checkpoint = Long.MIN_VALUE
    @Volatile var discardedBytes = 0L
        private set
    @Volatile var overlapRemainingUs = -1L
        private set
    @Volatile private var originUs: Long? = null
    @Volatile var skipped = 0
        private set
    @Volatile var discontinuity = false
        private set
    @Volatile private var firstUs: Long? = null
    @Volatile var submittedUs: Long? = null
        private set

    // Called by the loader. The same trim is applied to audio, video and timed metadata.
    fun map(timeUs: Long, offsetUs: Long, video: Boolean, key: Boolean, bytes: Int, staged: Boolean = false): Long? {
        if (!initialized) {
            initialized = true
            val base = -offsetUs
            if (previousUs != null) {
                val lead = delta(timeUs + base, previousUs)
                if (lead < -MAX_OVERLAP_US || lead > MAX_OVERLAP_US) {
                    discontinuity = true
                } else {
                    floorUs = timeUs - lead
                    waitingKey = lead <= 0
                }
            }
            if (!waitingKey) originUs = base
        }
        val floor = floorUs
        if (floor != null) {
            if (timeUs <= floor || (waitingKey && !(video && key))) {
                skipped++
                skippedBytes += bytes.coerceAtLeast(0)
                discardedBytes += bytes.coerceAtLeast(0)
                if (video && timeUs > latestVideo) {
                    latestVideo = timeUs
                    overlapRemainingUs = (floor - timeUs).coerceAtLeast(0L)
                    if (checkpoint == Long.MIN_VALUE) checkpoint = timeUs
                }
                // UHD may exceed 12 MiB before reaching the first fresh GOP. Continue
                // only while video PTS advances and rejected data is staged outside
                // the decoder. Frozen or looping bodies still have a hard limit.
                if (skippedBytes > MAX_SKIP_BYTES) {
                    if (!staged || latestVideo == Long.MIN_VALUE || latestVideo - checkpoint < 250_000L ||
                        latestVideo > floor + 10_000_000L) throw StaleLiveTransport()
                    checkpoint = latestVideo
                    skippedBytes = 0
                }
                return null
            }
            if (waitingKey) {
                overlapRemainingUs = -1L
                shiftUs = timeUs
                originUs = shiftUs - offsetUs
                waitingKey = false
            }
            if (timeUs < shiftUs) return null
        }
        return timeUs - shiftUs
    }

    fun submitted(localUs: Long) {
        val origin = originUs ?: return
        val next = origin + localUs
        if (firstUs == null && localUs >= 0) firstUs = next
        if (localUs >= 0 && (submittedUs == null || next > (submittedUs ?: next))) submittedUs = next
    }

    fun firstDeltaUs(): Long? {
        val first = firstUs ?: return null
        return if (discontinuity || previousUs == null) null else delta(first, previousUs)
    }
}

/** One monotonic attempt budget shared by EOF, network errors and a stalled player. */
internal class LiveReturn {
    var attempts = 0
        private set
    private var healthySince = -1L
    var startedAt = -1L
        private set
    val recovering get() = startedAt >= 0
    fun reset() {
        attempts = 0
        healthySince = -1L
        startedAt = -1L
    }
    fun retryDelay(now: Long, limit: Int, persistent: Boolean = false, minimum: Long = 0L): Long? {
        healthySince = -1L
        if (!persistent && attempts >= limit) return null
        if (!recovering) startedAt = now
        if (attempts < Int.MAX_VALUE) attempts++
        return LiveReconnect.delayMs(attempts,minimum)
    }
    fun firstFrame(now: Long): Long? {
        if (!recovering) return null
        val latency = now - startedAt
        startedAt = -1L
        return latency
    }
    fun progress(now: Long, playing: Boolean) {
        if (!playing || recovering) healthySince = -1L
        else if (healthySince < 0) healthySince = now
        else if (now - healthySince >= 15_000L) attempts = 0
    }
}

internal class LiveUnderflow {
    private var since = -1L
    fun reset() { since = -1L }
    fun expired(now: Long, buffering: Boolean): Boolean {
        if (!buffering) { reset(); return false }
        if (since < 0) since = now
        return now - since >= 400L
    }
}
