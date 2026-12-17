package com.hfrc.ottnavigator.uhdextreme.qoe

import android.os.SystemClock
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener

/**
 * Thin Media3 adapter: implements the real `Player.Listener` and `AnalyticsListener` callbacks and
 * forwards them to the pure [PlayerQoeSignals] surface consumed by [QoePlayerObserver].
 *
 * It is deliberately logic-light: every decision (dedupe, lifecycle, redaction, emission) lives in
 * the observer so it can be unit-tested without an Android player. Everything here runs on the
 * player thread and only calls observer methods that enqueue.
 *
 * The adapter is registered by `PlaybackController` on its single `ExoPlayer` instance.
 */
internal class Media3PlayerQoeListener(
    private val player: ExoPlayer,
    private val signals: PlayerQoeSignals,
    private val clockMs: () -> Long = { SystemClock.elapsedRealtime() },
) : Player.Listener, AnalyticsListener {

    private var bufferingSinceMs: Long? = null
    private var cumulativeDroppedFrames = 0L

    override fun onPlaybackStateChanged(playbackState: Int) {
        when (playbackState) {
            Player.STATE_BUFFERING -> {
                if (bufferingSinceMs == null) bufferingSinceMs = clockMs()
                // The observer ignores this until playback has really started, so initial
                // buffering is not reported as a rebuffer.
                signals.onRebufferingStarted()
            }

            Player.STATE_READY -> finishBuffering()

            Player.STATE_ENDED -> {
                bufferingSinceMs = null
                signals.onPlaybackStopped("ended")
            }
        }
    }

    override fun onTracksChanged(tracks: Tracks) {
        val format = player.videoFormat
        signals.onVariantChanged(variantLabel(format), bitrateKbps(format), "tracks")
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK && oldPosition.positionMs != newPosition.positionMs) {
            signals.onSeek(oldPosition.positionMs, newPosition.positionMs)
        }
    }

    override fun onRenderedFirstFrame(
        eventTime: AnalyticsListener.EventTime,
        output: Any,
        renderTimeMs: Long,
    ) {
        val format = player.videoFormat
        signals.onPlaybackStarted(variantLabel(format), bitrateKbps(format))
    }

    override fun onDroppedVideoFrames(
        eventTime: AnalyticsListener.EventTime,
        droppedFrames: Int,
        elapsedMs: Long,
    ) {
        if (droppedFrames <= 0) return
        cumulativeDroppedFrames += droppedFrames.toLong()
        signals.onDroppedFrames(cumulativeDroppedFrames)
    }

    private fun finishBuffering() {
        val since = bufferingSinceMs ?: return
        bufferingSinceMs = null
        signals.onRebufferingEnded((clockMs() - since).coerceAtLeast(0L))
    }
}

/** The ladder label of a Media3 format: `1080p`, or `unknown` when the height is not known. */
internal fun variantLabel(format: Format?): String {
    val height = format?.height ?: 0
    return if (height > 0) height.toString() + "p" else "unknown"
}

/** The format bitrate in kbps, or 0 when the player did not report one. */
internal fun bitrateKbps(format: Format?): Int {
    val bitrate = format?.bitrate ?: 0
    return if (bitrate > 0) bitrate / 1000 else 0
}
