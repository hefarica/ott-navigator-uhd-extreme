package com.hfrc.ottnavigator.uhdextreme.qoe.conviva

import com.hfrc.ottnavigator.uhdextreme.qoe.api.ContentMeta
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeRedactor
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeSink
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Thin, fail-safe [QoeSink] wrapper over [ConvivaSensor].
 *
 * Mapping (one sensor call per QoE callback):
 * - [onSessionStart] -> `createSession(sessionId, ConvivaContent(...), customerKey)` (the SDK
 *   adapter turns that into Conviva `ContentMetadata` + `CustomerKey`);
 * - [onPlaybackStart] -> `reportPlaybackStarted(variant, bitrateKbps)`;
 * - [onVariantChanged] -> `reportVariantChanged(variant, bitrateKbps, reason)`;
 * - [onBufferLevel] -> `reportBufferLevel(ms)`;
 * - [onRebufferStart] -> `reportRebufferStarted()`;
 * - [onRebufferEnd] -> `reportRebufferEnded(ms)`;
 * - [onDroppedFrames] -> `reportDroppedFrames(n)`;
 * - [onError] -> fatal: `reportPlaybackFailed(message, ConvivaError(...))`; non-fatal:
 *   `reportError(code, category, false)`;
 * - [onSeek] -> `reportSeek(fromMs, toMs)`;
 * - [onSessionEnd] -> `reportPlaybackEnded(reason, watchedMs)`.
 *
 * Privacy: every string is passed through [QoeRedactor.safeAssetName] before it reaches the
 * sensor, so a URL carrying `user:password@` cannot be reported.
 *
 * Failure isolation: any `Throwable` thrown by the sensor is caught, counted and logged at FINE;
 * it never reaches the player/dispatcher. The wrapper is only constructed by [ConvivaQoe] after
 * the key and AAR checks passed.
 */
class ConvivaQoeSink(
    private val sensor: ConvivaSensor,
    private val customerKey: String,
) : QoeSink, AutoCloseable {

    private val lock = Any()
    private val failures = AtomicLong()
    private val released = AtomicBoolean(false)

    /** How many sensor calls failed and were swallowed. */
    val failureCount: Long
        get() = failures.get()

    override fun onSessionStart(sessionId: String, contentMeta: ContentMeta) {
        val safeSessionId = QoeRedactor.safeAssetName(sessionId)
        val content = ConvivaContent(
            assetName = QoeRedactor.safeAssetName(contentMeta.assetName),
            isLive = contentMeta.isLive,
            durationMs = contentMeta.durationMs,
            streamType = QoeRedactor.safeAssetName(contentMeta.streamType),
            drmType = QoeRedactor.safeAssetName(contentMeta.drmType),
        )
        guard("createSession") { sensor.createSession(safeSessionId, content, customerKey) }
    }

    override fun onPlaybackStart(variant: String, bitrateKbps: Int) {
        guard("reportPlaybackStarted") {
            sensor.reportPlaybackStarted(QoeRedactor.safeAssetName(variant), bitrateKbps)
        }
    }

    override fun onVariantChanged(variant: String, bitrateKbps: Int, reason: String) {
        guard("reportVariantChanged") {
            sensor.reportVariantChanged(
                QoeRedactor.safeAssetName(variant),
                bitrateKbps,
                QoeRedactor.safeAssetName(reason),
            )
        }
    }

    override fun onBufferLevel(ms: Long) {
        guard("reportBufferLevel") { sensor.reportBufferLevel(ms) }
    }

    override fun onRebufferStart() {
        guard("reportRebufferStarted") { sensor.reportRebufferStarted() }
    }

    override fun onRebufferEnd(ms: Long) {
        guard("reportRebufferEnded") { sensor.reportRebufferEnded(ms) }
    }

    override fun onDroppedFrames(n: Long) {
        guard("reportDroppedFrames") { sensor.reportDroppedFrames(n) }
    }

    override fun onError(code: String, category: String, fatal: Boolean) {
        val safeCode = QoeRedactor.safeAssetName(code)
        val safeCategory = QoeRedactor.safeAssetName(category)
        guard("reportError") {
            if (fatal) {
                sensor.reportPlaybackFailed(
                    "fatal error: " + safeCode + " (" + safeCategory + ")",
                    ConvivaError(code = safeCode, category = safeCategory, fatal = true),
                )
            } else {
                sensor.reportError(safeCode, safeCategory, false)
            }
        }
    }

    override fun onSeek(fromMs: Long, toMs: Long) {
        guard("reportSeek") { sensor.reportSeek(fromMs, toMs) }
    }

    override fun onSessionEnd(reason: String, watchedMs: Long) {
        guard("reportPlaybackEnded") {
            sensor.reportPlaybackEnded(QoeRedactor.safeAssetName(reason), watchedMs)
        }
    }

    /** Releases the underlying sensor exactly once; safe to call more than once. */
    override fun close() {
        if (released.compareAndSet(false, true)) {
            guard("release") { sensor.release() }
        }
    }

    private fun guard(call: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            failures.incrementAndGet()
            LOG.log(Level.FINE, "Conviva sensor call " + call + " failed; isolated", t)
        }
    }

    private companion object {
        val LOG: Logger = Logger.getLogger("ConvivaQoeSink")
    }
}
