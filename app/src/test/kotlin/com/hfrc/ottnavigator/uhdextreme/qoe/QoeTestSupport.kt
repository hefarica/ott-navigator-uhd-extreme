package com.hfrc.ottnavigator.uhdextreme.qoe

import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeEvent
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeSink
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Synchronous fake dispatcher: records the exact event sequence and can simulate a broken
 * dispatcher that throws on every emit.
 */
internal class FakeQoeEmitter(private val failOnEmit: Boolean = false) : QoeEventEmitter {

    private val recorded = CopyOnWriteArrayList<QoeEvent>()

    val events: List<QoeEvent>
        get() = recorded.toList()

    override fun emit(event: QoeEvent) {
        if (failOnEmit) throw IllegalStateException("simulated QoE dispatcher failure")
        recorded.add(event)
    }
}

/** Recording [QoeSink] used through the real dispatcher in end-to-end tests. */
internal class RecordingQoeSink : QoeSink {

    private val recorded = CopyOnWriteArrayList<QoeEvent>()

    val events: List<QoeEvent>
        get() = recorded.toList()

    fun awaitCount(count: Int, timeoutMs: Long = 5_000L): Boolean =
        awaitUntil(timeoutMs) { recorded.size >= count }

    private fun record(event: QoeEvent) {
        recorded.add(event)
    }

    override fun onSessionStart(sessionId: String, contentMeta: com.hfrc.ottnavigator.uhdextreme.qoe.api.ContentMeta) =
        record(QoeEvent.SessionStart(sessionId, contentMeta))

    override fun onPlaybackStart(variant: String, bitrateKbps: Int) =
        record(QoeEvent.PlaybackStart(variant, bitrateKbps))

    override fun onVariantChanged(variant: String, bitrateKbps: Int, reason: String) =
        record(QoeEvent.VariantChanged(variant, bitrateKbps, reason))

    override fun onBufferLevel(ms: Long) = record(QoeEvent.BufferLevel(ms))

    override fun onRebufferStart() = record(QoeEvent.RebufferStart)

    override fun onRebufferEnd(ms: Long) = record(QoeEvent.RebufferEnd(ms))

    override fun onDroppedFrames(n: Long) = record(QoeEvent.DroppedFrames(n))

    override fun onError(code: String, category: String, fatal: Boolean) =
        record(QoeEvent.Error(code, category, fatal))

    override fun onSeek(fromMs: Long, toMs: Long) = record(QoeEvent.Seek(fromMs, toMs))

    override fun onSessionEnd(reason: String, watchedMs: Long) =
        record(QoeEvent.SessionEnd(reason, watchedMs))
}

/** A sink that sleeps much longer than the dispatcher deadline on every callback. */
internal class SlowQoeSink(private val delayMs: Long) : QoeSink {
    private fun slow() {
        try {
            Thread.sleep(delayMs)
        } catch (e: InterruptedException) {
            // The dispatcher cancels timed-out sink calls; that interruption is expected.
        }
    }

    override fun onSessionStart(sessionId: String, contentMeta: com.hfrc.ottnavigator.uhdextreme.qoe.api.ContentMeta) = slow()

    override fun onPlaybackStart(variant: String, bitrateKbps: Int) = slow()

    override fun onVariantChanged(variant: String, bitrateKbps: Int, reason: String) = slow()

    override fun onBufferLevel(ms: Long) = slow()

    override fun onRebufferStart() = slow()

    override fun onRebufferEnd(ms: Long) = slow()

    override fun onDroppedFrames(n: Long) = slow()

    override fun onError(code: String, category: String, fatal: Boolean) = slow()

    override fun onSeek(fromMs: Long, toMs: Long) = slow()

    override fun onSessionEnd(reason: String, watchedMs: Long) = slow()
}

/** A sink whose callbacks always throw, to prove the dispatcher isolates failures. */
internal class ThrowingQoeSink : QoeSink {
    private fun boom(): Nothing = throw IllegalStateException("broken QoE sink")

    override fun onSessionStart(sessionId: String, contentMeta: com.hfrc.ottnavigator.uhdextreme.qoe.api.ContentMeta) = boom()

    override fun onPlaybackStart(variant: String, bitrateKbps: Int) = boom()

    override fun onVariantChanged(variant: String, bitrateKbps: Int, reason: String) = boom()

    override fun onBufferLevel(ms: Long) = boom()

    override fun onRebufferStart() = boom()

    override fun onRebufferEnd(ms: Long) = boom()

    override fun onDroppedFrames(n: Long) = boom()

    override fun onError(code: String, category: String, fatal: Boolean) = boom()

    override fun onSeek(fromMs: Long, toMs: Long) = boom()

    override fun onSessionEnd(reason: String, watchedMs: Long) = boom()
}

/** Test harness that drives the observer exactly as the Media3 bridge would. */
internal class FakePlayerEngine(private val signals: PlayerQoeSignals) {

    fun tune(
        assetName: String,
        isLive: Boolean = true,
        streamType: String = "hls",
        drmType: String = "none",
    ) = signals.onChannelSelected(assetName, isLive, streamType, drmType)

    fun ready(variant: String, bitrateKbps: Int) = signals.onPlaybackStarted(variant, bitrateKbps)

    fun variant(variant: String, bitrateKbps: Int, reason: String = "tracks") =
        signals.onVariantChanged(variant, bitrateKbps, reason)

    fun buffer(ms: Long) = signals.onBufferLevel(ms)

    fun rebufferStart() = signals.onRebufferingStarted()

    fun rebufferEnd(ms: Long) = signals.onRebufferingEnded(ms)

    fun dropped(cumulative: Long) = signals.onDroppedFrames(cumulative)

    fun fail(code: String, category: String, fatal: Boolean) = signals.onError(code, category, fatal)

    fun seek(fromMs: Long, toMs: Long) = signals.onSeek(fromMs, toMs)

    fun stop(reason: String = "stop") = signals.onPlaybackStopped(reason)
}

/** Polls [condition] until true or [timeoutMs] elapses. */
internal fun awaitUntil(timeoutMs: Long, condition: () -> Boolean): Boolean {
    val deadline = System.nanoTime() + timeoutMs * 1_000_000L
    while (System.nanoTime() < deadline) {
        if (condition()) return true
        Thread.sleep(2L)
    }
    return condition()
}
