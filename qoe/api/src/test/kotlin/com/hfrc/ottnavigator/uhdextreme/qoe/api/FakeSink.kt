package com.hfrc.ottnavigator.uhdextreme.qoe.api

import java.util.concurrent.CopyOnWriteArrayList

/**
 * Test sink that records the exact ordered sequence of [QoeEvent]s it receives.
 *
 * It is a plain [QoeSink]; the recording is lock-free for readers and the `await*` helpers poll
 * so a test can synchronize on delivery without depending on the dispatcher's internals.
 */
class FakeSink : QoeSink {

    private val recorded = CopyOnWriteArrayList<QoeEvent>()

    /** Snapshot of everything recorded so far, in delivery order. */
    val events: List<QoeEvent>
        get() = recorded.toList()

    private fun record(event: QoeEvent) {
        recorded.add(event)
    }

    /** Waits until at least [count] events were recorded. */
    fun awaitCount(count: Int, timeoutMs: Long = DEFAULT_TIMEOUT_MS): Boolean =
        awaitUntil(timeoutMs) { recorded.size >= count }

    /**
     * Waits until at least [expected] events were recorded and asserts that the first
     * `expected.size` recorded events are exactly [expected], in order.
     */
    fun awaitEvents(expected: List<QoeEvent>, timeoutMs: Long = DEFAULT_TIMEOUT_MS): Boolean =
        awaitCount(expected.size, timeoutMs) && recorded.take(expected.size) == expected

    override fun onSessionStart(sessionId: String, contentMeta: ContentMeta) =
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

    companion object {
        const val DEFAULT_TIMEOUT_MS: Long = 5_000L
    }
}

/**
 * A sink that does nothing, registered through `META-INF/services` in the test resources so the
 * [QoeSinkRegistry] discovery test exercises the real [java.util.ServiceLoader] path.
 */
class FakeRegisteredSink : QoeSink {
    override fun onSessionStart(sessionId: String, contentMeta: ContentMeta) = Unit

    override fun onPlaybackStart(variant: String, bitrateKbps: Int) = Unit

    override fun onVariantChanged(variant: String, bitrateKbps: Int, reason: String) = Unit

    override fun onBufferLevel(ms: Long) = Unit

    override fun onRebufferStart() = Unit

    override fun onRebufferEnd(ms: Long) = Unit

    override fun onDroppedFrames(n: Long) = Unit

    override fun onError(code: String, category: String, fatal: Boolean) = Unit

    override fun onSeek(fromMs: Long, toMs: Long) = Unit

    override fun onSessionEnd(reason: String, watchedMs: Long) = Unit
}

/** Polls [condition] until it is true or [timeoutMs] elapses. */
internal fun awaitUntil(timeoutMs: Long, condition: () -> Boolean): Boolean {
    val deadline = System.nanoTime() + timeoutMs * 1_000_000L
    while (System.nanoTime() < deadline) {
        if (condition()) return true
        Thread.sleep(2L)
    }
    return condition()
}
