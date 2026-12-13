package com.hfrc.ottnavigator.uhdextreme.playback

import java.io.IOException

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
    private var skippedBytes = 0L
    @Volatile private var originUs: Long? = null
    @Volatile var skipped = 0
        private set
    @Volatile var discontinuity = false
        private set
    @Volatile private var firstUs: Long? = null
    @Volatile var submittedUs: Long? = null
        private set

    // Called by the loader. The same trim is applied to audio, video and timed metadata.
    fun map(timeUs: Long, offsetUs: Long, video: Boolean, key: Boolean, bytes: Int): Long? {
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
                // A corrupt or permanently frozen source must not fill the allocator while
                // withholding metadata. Releasing this MediaSource also releases the dead bytes.
                if (skippedBytes > MAX_SKIP_BYTES) throw IOException("stale live transport")
                return null
            }
            if (waitingKey) {
                shiftUs = timeUs
                originUs = shiftUs - offsetUs
                waitingKey = false
            }
            if (timeUs < shiftUs) return null
        }
        return timeUs - shiftUs
    }

    @Volatile var lastDispatchNs = 0L
        private set
    @Volatile var firstDispatchNs = 0L
        private set
    @Volatile var longestIntervalMs = 0L
        private set
    fun submitted(localUs: Long, nowNs: Long = 0L) {
        val origin = originUs ?: return
        if (nowNs > 0 && localUs >= 0L) {
            if (firstDispatchNs == 0L) firstDispatchNs = nowNs
            if (lastDispatchNs > 0L) longestIntervalMs = maxOf(longestIntervalMs,(nowNs-lastDispatchNs)/1000000L)
            lastDispatchNs = nowNs
        }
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
    private var attempts = 0
    private var healthySince = -1L
    var startedAt = -1L
        private set
    val recovering get() = startedAt >= 0
    fun reset() {
        attempts = 0
        healthySince = -1L
        startedAt = -1L
    }
    fun retryDelay(now: Long, limit: Int): Long? {
        healthySince = -1L
        if (attempts >= limit) return null
        if (!recovering) startedAt = now
        return when (++attempts) {
            1 -> 0L
            2 -> 250L
            3 -> 750L
            4 -> 2_000L
            5 -> 4_000L
            else -> 8_000L
        }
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

internal object LiveAccess {
    fun refused(status: Int?): Boolean =
        status != null && status in 400..499 && status != 404 && status != 408
}
