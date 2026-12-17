package com.hfrc.ottnavigator.uhdextreme.qoe.api

import java.util.concurrent.CountDownLatch
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/** A sink whose every callback throws; used to prove per-sink failure isolation. */
internal class ThrowingSink : QoeSink {
    private fun boom(): Nothing = throw IllegalStateException("broken sink")

    override fun onSessionStart(sessionId: String, contentMeta: ContentMeta) = boom()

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

/** A sink that sleeps longer than the dispatcher deadline on every callback. */
internal class SlowSink(private val delayMs: Long) : QoeSink {
    private fun slow() {
        try {
            Thread.sleep(delayMs)
        } catch (e: InterruptedException) {
            // The dispatcher cancels a timed-out sink call; that interruption is expected and
            // must not leak the interrupt flag back into the shared sink-call worker.
        }
    }

    override fun onSessionStart(sessionId: String, contentMeta: ContentMeta) = slow()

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

/**
 * A [QoeSink] whose first `onSessionStart` blocks until [release] is called.
 *
 * The dispatcher test uses it to hold the single consumer thread still while it floods the queue,
 * which makes the drop-oldest assertion exact (43 of 300 events dropped, newest 256 kept).
 */
internal class BlockingSink : QoeSink {
    private val recorded = CopyOnWriteArrayList<QoeEvent>()
    private val entered = CountDownLatch(1)
    private val released = CountDownLatch(1)

    val events: List<QoeEvent>
        get() = recorded.toList()

    fun awaitEntered(timeoutMs: Long = 5_000L): Boolean =
        entered.await(timeoutMs, TimeUnit.MILLISECONDS)

    fun release() {
        released.countDown()
    }

    fun awaitCount(count: Int, timeoutMs: Long = 5_000L): Boolean =
        awaitUntil(timeoutMs) { recorded.size >= count }

    override fun onSessionStart(sessionId: String, contentMeta: ContentMeta) {
        recorded.add(QoeEvent.SessionStart(sessionId, contentMeta))
        entered.countDown()
        try {
            released.await(30L, TimeUnit.SECONDS)
        } catch (e: InterruptedException) {
            // The dispatcher may cancel a timed-out call; that is expected.
        }
    }

    override fun onPlaybackStart(variant: String, bitrateKbps: Int) {
        recorded.add(QoeEvent.PlaybackStart(variant, bitrateKbps))
    }

    override fun onVariantChanged(variant: String, bitrateKbps: Int, reason: String) {
        recorded.add(QoeEvent.VariantChanged(variant, bitrateKbps, reason))
    }

    override fun onBufferLevel(ms: Long) {
        recorded.add(QoeEvent.BufferLevel(ms))
    }

    override fun onRebufferStart() {
        recorded.add(QoeEvent.RebufferStart)
    }

    override fun onRebufferEnd(ms: Long) {
        recorded.add(QoeEvent.RebufferEnd(ms))
    }

    override fun onDroppedFrames(n: Long) {
        recorded.add(QoeEvent.DroppedFrames(n))
    }

    override fun onError(code: String, category: String, fatal: Boolean) {
        recorded.add(QoeEvent.Error(code, category, fatal))
    }

    override fun onSeek(fromMs: Long, toMs: Long) {
        recorded.add(QoeEvent.Seek(fromMs, toMs))
    }

    override fun onSessionEnd(reason: String, watchedMs: Long) {
        recorded.add(QoeEvent.SessionEnd(reason, watchedMs))
    }
}
