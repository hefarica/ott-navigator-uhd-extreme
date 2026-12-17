package com.hfrc.ottnavigator.uhdextreme.module.ll

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics

/**
 * The live latency of one player position, or an explicit reason why it cannot be stated.
 *
 * @see LatencyCalculator
 */
sealed class LatencyResult {
    /** The latency could be computed. */
    data class Known(
        /** Player position to live edge, in milliseconds; never negative. */
        val latencyMs: Long,
        /** Whether [latencyMs] is within [LatencyCalculator.targetLatencyMs]. */
        val withinTarget: Boolean,
    ) : LatencyResult()

    /** The manifest or the clock does not carry enough data; [reason] says exactly what. */
    data class Unknown(val reason: String) : LatencyResult()
}

/**
 * Computes live latency from a manifest edge and the player position.
 *
 * The rule is the same for both containers: latency = (manifest live edge in media time) minus
 * (the player position in the same timeline). For HLS the edge is derived from
 * `#EXT-X-MEDIA-SEQUENCE` + `#EXT-X-TARGETDURATION` + the declared segment durations; for DASH it
 * is derived from `availabilityStartTime` and the caller's wall clock. When the manifest lacks
 * the data (no media sequence, no target duration, no availability start, a finished playlist,
 * LL-HLS `#EXT-X-PART` data this calculator does not model, or a position ahead of the edge) the
 * result is an explicit [LatencyResult.Unknown] with a reason, never a guessed number.
 *
 * The <6 s target comes from [Mechanics.Ll.target_latency_ms]; the actual on-device latency
 * stays unmeasured until a device is attached, so this class makes no device claim.
 */
object LatencyCalculator {

    /** Milliseconds in one second; a unit conversion, not a policy value. */
    const val MILLIS_PER_SECOND: Long = 1000L

    /** The latency target from the mechanics contract, in milliseconds. */
    val targetLatencyMs: Int
        get() = Mechanics.Ll.target_latency_ms

    /** Latency for an HLS media playlist, from its media sequence and declared durations. */
    fun fromHls(playlist: HlsPlaylist, playerPositionMs: Long): LatencyResult {
        if (playlist.endList) {
            return LatencyResult.Unknown("the playlist has EXT-X-ENDLIST, so it is a finished list, not live")
        }
        if (playlist.usesPartialSegments) {
            return LatencyResult.Unknown("the playlist uses EXT-X-PART, which the short-segment calculator does not model")
        }
        val sequence = playlist.mediaSequence
            ?: return LatencyResult.Unknown("the playlist has no EXT-X-MEDIA-SEQUENCE")
        val targetSeconds = playlist.targetDurationSeconds
            ?: return LatencyResult.Unknown("the playlist has no EXT-X-TARGETDURATION")
        if (targetSeconds <= 0) {
            return LatencyResult.Unknown("the playlist has a non-positive EXT-X-TARGETDURATION")
        }
        if (playlist.segments.isEmpty()) {
            return LatencyResult.Unknown("the playlist declares no segments")
        }
        if (playerPositionMs < 0L) {
            return LatencyResult.Unknown("the player position is negative")
        }
        val windowMs = playlist.segments.sumOf { (it.durationSeconds * MILLIS_PER_SECOND).toLong() }
        val windowStartMs = sequence * targetSeconds.toLong() * MILLIS_PER_SECOND
        return known(windowStartMs + windowMs - playerPositionMs)
    }

    /** Latency for a DASH MPD from its availability start and the caller's wall clock. */
    fun fromDash(manifest: DashManifest, playerPositionMs: Long, nowEpochMs: Long): LatencyResult {
        val availabilityStart = manifest.availabilityStartTimeMs
            ?: return LatencyResult.Unknown("the MPD has no availabilityStartTime, so the live edge cannot be located")
        if (playerPositionMs < 0L) {
            return LatencyResult.Unknown("the player position is negative")
        }
        val elapsed = nowEpochMs - availabilityStart
        if (elapsed < 0L) {
            return LatencyResult.Unknown("the clock is before the MPD availabilityStartTime")
        }
        return known(elapsed - playerPositionMs)
    }

    private fun known(latencyMs: Long): LatencyResult = if (latencyMs < 0L) {
        LatencyResult.Unknown("the player position is ahead of the manifest live edge")
    } else {
        LatencyResult.Known(
            latencyMs = latencyMs,
            withinTarget = latencyMs <= targetLatencyMs.toLong(),
        )
    }
}
