package com.hfrc.ottnavigator.uhdextreme.qoe.api

/**
 * Immutable content metadata for one QoE playback session.
 *
 * PRIVACY CONTRACT: this type deliberately has no URL, MAC address, IP address or device
 * identifier field. [assetName] is the human-readable asset/channel name (for example
 * "BBC One HD"); when the caller only has a URL it must go through [QoeRedactor.safeAssetName]
 * first. The QoE contract's wording is: never a URL with user and password; it is redacted
 * before emission.
 *
 * @property assetName human-readable asset/channel name, never a URL with credentials.
 * @property isLive whether the asset is a live stream.
 * @property durationMs declared duration in milliseconds; 0 for live or unknown.
 * @property streamType stream kind reported by the player, e.g. `progressive` or `hls`.
 * @property drmType DRM system reported by the player, e.g. `none` or `widevine`.
 */
data class ContentMeta(
    val assetName: String,
    val isLive: Boolean,
    val durationMs: Long,
    val streamType: String,
    val drmType: String,
)

/**
 * The SDK-free QoE sink contract: exactly ten callbacks, no external SDK types.
 *
 * An implementation only depends on the Kotlin stdlib and the JDK types named here, so every
 * backend (OpenTelemetry, Conviva, a fake in a test) can implement it without leaking its own
 * SDK types into the player.
 *
 * Threading: all callbacks are invoked from the QoE dispatcher, never from the player thread.
 * An implementation may block until [QOE_SINK_TIMEOUT_MS] elapses; after that the
 * dispatcher cancels it, counts a timeout and moves on to the next sink. An implementation must
 * not throw: [QoeSinkRegistry] isolates and counts failures, and a failing sink never makes the
 * player fail.
 */
interface QoeSink {
    fun onSessionStart(sessionId: String, contentMeta: ContentMeta)

    fun onPlaybackStart(variant: String, bitrateKbps: Int)

    fun onVariantChanged(variant: String, bitrateKbps: Int, reason: String)

    fun onBufferLevel(ms: Long)

    fun onRebufferStart()

    fun onRebufferEnd(ms: Long)

    fun onDroppedFrames(n: Long)

    fun onError(code: String, category: String, fatal: Boolean)

    fun onSeek(fromMs: Long, toMs: Long)

    fun onSessionEnd(reason: String, watchedMs: Long)
}
