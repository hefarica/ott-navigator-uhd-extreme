package com.hfrc.ottnavigator.uhdextreme.qoe.conviva

/**
 * The narrow sensor abstraction the wrapper calls.
 *
 * It is deliberately Conviva-type-free: `ConvivaQoeSink` (and its tests' fake) only know this
 * interface, so the wrapper and every unit test compile and run without the proprietary AAR.
 * The production implementation, [ConvivaSdkSensorAdapter], is the only class that references
 * the proprietary Conviva classes and it is loaded only after [ConvivaQoe.isSensorPresent] confirms the real
 * classes are on the runtime classpath.
 */
interface ConvivaSensor {

    fun createSession(sessionId: String, content: ConvivaContent, customerKey: String)

    fun reportPlaybackStarted(variant: String, bitrateKbps: Int)

    fun reportVariantChanged(variant: String, bitrateKbps: Int, reason: String)

    fun reportBufferLevel(bufferMs: Long)

    fun reportRebufferStarted()

    fun reportRebufferEnded(rebufferMs: Long)

    fun reportDroppedFrames(droppedFrames: Long)

    fun reportError(code: String, category: String, fatal: Boolean)

    fun reportPlaybackFailed(message: String, error: ConvivaError)

    fun reportSeek(fromMs: Long, toMs: Long)

    fun reportPlaybackEnded(reason: String, watchedMs: Long)

    fun release()
}

/**
 * Content metadata in the wrapper's own vocabulary (no SDK types).
 *
 * @property assetName human-readable asset/channel name; already redacted by the wrapper.
 * @property isLive live flag.
 * @property durationMs declared duration; 0 for live/unknown.
 * @property streamType stream kind reported by the player.
 * @property drmType DRM system reported by the player.
 */
data class ConvivaContent(
    val assetName: String,
    val isLive: Boolean,
    val durationMs: Long,
    val streamType: String,
    val drmType: String,
)

/** Error metadata in the wrapper's own vocabulary (no SDK types). */
data class ConvivaError(
    val code: String,
    val category: String,
    val fatal: Boolean,
)
