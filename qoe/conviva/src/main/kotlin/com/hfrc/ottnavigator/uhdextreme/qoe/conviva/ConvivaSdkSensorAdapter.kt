package com.hfrc.ottnavigator.uhdextreme.qoe.conviva

import com.conviva.sensor.ContentMetadata
import com.conviva.sensor.ConvivaSensor as ConvivaSdkSensor
import com.conviva.sensor.CustomerKey
import com.conviva.sensor.ErrorMetadata

/**
 * The only class in the whole port that references `com.conviva.*`.
 *
 * It is loaded by [ConvivaQoe.createInternal] only after [ConvivaQoe.isSensorPresent] proves the
 * proprietary classes are on the runtime classpath, so this class is never initialized when the
 * AAR is absent and the module stays a no-op. The `com.conviva.sensor.*` signatures it compiles
 * against are the compile-only stubs in `stubs/src/main/java`; the real AAR (from the gitignored
 * `libs/`) provides the same FQCNs at runtime. Real-SDK verification is BLOCKED until that AAR
 * and a customer key are supplied (see `docs/CONVIVA.md`).
 */
internal class ConvivaSdkSensorAdapter(
    customerKey: String,
    applicationName: String,
) : ConvivaSensor {

    private val sensor = ConvivaSdkSensor(customerKey, applicationName)

    override fun createSession(sessionId: String, content: ConvivaContent, customerKey: String) {
        sensor.createSession(
            sessionId,
            ContentMetadata(
                content.assetName,
                content.isLive,
                content.durationMs,
                content.streamType,
                content.drmType,
            ),
            CustomerKey(customerKey),
        )
    }

    override fun reportPlaybackStarted(variant: String, bitrateKbps: Int) {
        sensor.reportPlaybackStarted(variant, bitrateKbps)
    }

    override fun reportVariantChanged(variant: String, bitrateKbps: Int, reason: String) {
        sensor.reportVariantChanged(variant, bitrateKbps, reason)
    }

    override fun reportBufferLevel(bufferMs: Long) {
        sensor.reportBufferLevel(bufferMs)
    }

    override fun reportRebufferStarted() {
        sensor.reportRebufferStarted()
    }

    override fun reportRebufferEnded(rebufferMs: Long) {
        sensor.reportRebufferEnded(rebufferMs)
    }

    override fun reportDroppedFrames(droppedFrames: Long) {
        sensor.reportDroppedFrames(droppedFrames)
    }

    override fun reportError(code: String, category: String, fatal: Boolean) {
        sensor.reportError(code, category, fatal)
    }

    override fun reportPlaybackFailed(message: String, error: ConvivaError) {
        sensor.reportPlaybackFailed(message, ErrorMetadata(error.code, error.category, error.fatal))
    }

    override fun reportSeek(fromMs: Long, toMs: Long) {
        sensor.reportSeek(fromMs, toMs)
    }

    override fun reportPlaybackEnded(reason: String, watchedMs: Long) {
        sensor.reportPlaybackEnded(reason, watchedMs)
    }

    override fun release() {
        sensor.release()
    }
}
