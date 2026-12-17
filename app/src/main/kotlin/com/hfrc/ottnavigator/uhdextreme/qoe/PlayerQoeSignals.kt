package com.hfrc.ottnavigator.uhdextreme.qoe

/**
 * The player-callback surface the QoE observer translates.
 *
 * It mirrors the real Media3 transitions without importing Media3: the thin
 * [Media3PlayerQoeListener] adapter implements `Player.Listener`/`AnalyticsListener` and calls
 * these methods, while unit tests drive a fake engine over exactly the same surface. This keeps
 * the mapping, lifecycle, dedupe and redaction logic pure Kotlin/JVM testable.
 *
 * Every method is called on the player thread (main looper for Media3). Implementations must only
 * enqueue; none of them may block or throw.
 */
interface PlayerQoeSignals {

    /**
     * A new channel/URL was selected. If a session is already open, it ends with [endReason]
     * before the new session starts.
     */
    fun onChannelSelected(
        assetName: String,
        isLive: Boolean,
        streamType: String,
        drmType: String,
        endReason: String = "zap",
    )

    /** The first frame was rendered: playback really started for [variant] at [bitrateKbps]. */
    fun onPlaybackStarted(variant: String, bitrateKbps: Int)

    /** The selected video variant changed (ABR, manual preset, thermal step). */
    fun onVariantChanged(variant: String, bitrateKbps: Int, reason: String)

    /** One buffer-level sample in milliseconds. */
    fun onBufferLevel(ms: Long)

    /** Playback entered buffering after it had already started (a rebuffer). */
    fun onRebufferingStarted()

    /** Playback left buffering; [ms] is how long the rebuffer lasted. */
    fun onRebufferingEnded(ms: Long)

    /** Cumulative dropped-frame counter from the decoder. */
    fun onDroppedFrames(cumulative: Long)

    /** A playback error; [fatal] means the session cannot continue and must end. */
    fun onError(code: String, category: String, fatal: Boolean)

    /** The user/player seeked from [fromMs] to [toMs]. */
    fun onSeek(fromMs: Long, toMs: Long)

    /** Playback stopped (zap/stop/force-stop/release/ended); idempotent. */
    fun onPlaybackStopped(reason: String)
}
