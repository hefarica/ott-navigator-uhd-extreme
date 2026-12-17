package com.hfrc.ottnavigator.uhdextreme.qoe.otel

import com.hfrc.ottnavigator.uhdextreme.qoe.api.ContentMeta
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeEvent
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeSink
import java.util.concurrent.atomic.AtomicLong

/**
 * Session-aware sampling wrapper around a [QoeSink] (normally an [OtelQoeSink]).
 *
 * Policy (from the QoE/OTel task):
 * - a session that saw **any** error (fatal or not) is exported at **100%**;
 * - a successful session is exported with [successfulSessionSampleRatio] (default 10%),
 *   deterministically derived from the session id by [SessionSampler].
 *
 * A session is exported as a unit because the decision is only known when it ends (an error can
 * arrive at any point). The wrapper therefore buffers the session events in a bounded deque and
 * replays them, in order, into the delegate at [onSessionEnd] when the session is sampled.
 * Without a session in progress, events are forwarded immediately (nothing is silently lost).
 *
 * The initial `SessionStart` event is pinned: buffer overflow drops the oldest *other* event, so
 * an error session always replays with its session span. The bound is
 * [maxBufferedEventsPerSession]; overflow is counted. The replay happens outside the lock, and
 * each replayed event is a plain sink call, so a slow backend still gets cancelled by the
 * dispatcher deadline.
 *
 * This class never throws and never blocks the caller beyond a short in-memory append.
 */
class ErrorSink(
    private val delegate: QoeSink,
    private val successfulSessionSampleRatio: Double = 0.1,
    private val maxBufferedEventsPerSession: Int = DEFAULT_MAX_BUFFERED_EVENTS,
) : QoeSink {

    private val lock = Any()
    private val sessionBuffers = LinkedHashMap<String, SessionBuffer>()
    private var currentSessionId: String? = null

    private val exportedSessions = AtomicLong()
    private val droppedSessions = AtomicLong()
    private val overflowEvents = AtomicLong()
    private val unbufferedEvents = AtomicLong()

    private class SessionBuffer(val sessionId: String) {
        var startEvent: QoeEvent.SessionStart? = null
        val events = ArrayDeque<QoeEvent>()
        var sawError: Boolean = false
    }

    /** Counters for diagnostics and tests. */
    val stats: ErrorSinkStats
        get() = ErrorSinkStats(
            exportedSessions = exportedSessions.get(),
            droppedSessions = droppedSessions.get(),
            overflowEvents = overflowEvents.get(),
            unbufferedEvents = unbufferedEvents.get(),
        )

    /** The deterministic decision this sink would apply to a successful [sessionId]. */
    fun shouldExportSession(sessionId: String): Boolean =
        SessionSampler.sample(sessionId, successfulSessionSampleRatio)

    override fun onSessionStart(sessionId: String, contentMeta: ContentMeta) {
        synchronized(lock) {
            currentSessionId?.let { previous -> sessionBuffers.remove(previous) }
            val buffer = SessionBuffer(sessionId)
            buffer.startEvent = QoeEvent.SessionStart(sessionId, contentMeta)
            currentSessionId = sessionId
            sessionBuffers[sessionId] = buffer
        }
    }

    override fun onPlaybackStart(variant: String, bitrateKbps: Int) =
        buffer(QoeEvent.PlaybackStart(variant, bitrateKbps))

    override fun onVariantChanged(variant: String, bitrateKbps: Int, reason: String) =
        buffer(QoeEvent.VariantChanged(variant, bitrateKbps, reason))

    override fun onBufferLevel(ms: Long) = buffer(QoeEvent.BufferLevel(ms))

    override fun onRebufferStart() = buffer(QoeEvent.RebufferStart)

    override fun onRebufferEnd(ms: Long) = buffer(QoeEvent.RebufferEnd(ms))

    override fun onDroppedFrames(n: Long) = buffer(QoeEvent.DroppedFrames(n))

    override fun onError(code: String, category: String, fatal: Boolean) =
        buffer(QoeEvent.Error(code, category, fatal))

    override fun onSeek(fromMs: Long, toMs: Long) = buffer(QoeEvent.Seek(fromMs, toMs))

    override fun onSessionEnd(reason: String, watchedMs: Long) {
        var replay: List<QoeEvent>? = null
        synchronized(lock) {
            val id = currentSessionId
            currentSessionId = null
            val buffer = id?.let { sessionBuffers.remove(it) }
            if (buffer == null) {
                // No session was open: forward the end immediately, do not fabricate one.
                unbufferedEvents.incrementAndGet()
            } else {
                val events = ArrayList<QoeEvent>(buffer.events.size + 2)
                buffer.startEvent?.let { start -> events.add(start) }
                events.addAll(buffer.events)
                events.add(QoeEvent.SessionEnd(reason, watchedMs))
                val export = buffer.sawError ||
                    SessionSampler.sample(buffer.sessionId, successfulSessionSampleRatio)
                if (export) {
                    replay = events
                    exportedSessions.incrementAndGet()
                } else {
                    droppedSessions.incrementAndGet()
                }
            }
        }
        if (replay == null) {
            delegate.onSessionEnd(reason, watchedMs)
        } else {
            replay.forEach { event -> delegate.deliver(event) }
        }
    }

    private fun buffer(event: QoeEvent) {
        var forwardNow = false
        synchronized(lock) {
            val id = currentSessionId
            val sessionBuffer = id?.let { sessionBuffers[it] }
            if (sessionBuffer == null) {
                unbufferedEvents.incrementAndGet()
                forwardNow = true
            } else {
                if (sessionBuffer.events.size >= maxBufferedEventsPerSession) {
                    sessionBuffer.events.removeFirst()
                    overflowEvents.incrementAndGet()
                }
                sessionBuffer.events.addLast(event)
                if (event is QoeEvent.Error) sessionBuffer.sawError = true
            }
        }
        if (forwardNow) delegate.deliver(event)
    }

    companion object {
        /** Default per-session event buffer bound. */
        const val DEFAULT_MAX_BUFFERED_EVENTS: Int = 512
    }
}

/**
 * Counters of [ErrorSink].
 *
 * @property exportedSessions sessions whose buffered events were replayed into the delegate.
 * @property droppedSessions successful sessions that were not sampled.
 * @property overflowEvents events dropped because the per-session buffer was full.
 * @property unbufferedEvents events that arrived outside a session and were forwarded directly.
 */
data class ErrorSinkStats(
    val exportedSessions: Long,
    val droppedSessions: Long,
    val overflowEvents: Long,
    val unbufferedEvents: Long,
)

/**
 * Maps one [QoeEvent] to exactly one [QoeSink] callback.
 *
 * `:qoe:api` keeps its own mapping internal; this module mirrors it so the sampling wrapper can
 * replay a buffered session without exposing that helper. The `when` is exhaustive.
 */
internal fun QoeSink.deliver(event: QoeEvent) {
    when (event) {
        is QoeEvent.SessionStart -> onSessionStart(event.sessionId, event.contentMeta)
        is QoeEvent.PlaybackStart -> onPlaybackStart(event.variant, event.bitrateKbps)
        is QoeEvent.VariantChanged ->
            onVariantChanged(event.variant, event.bitrateKbps, event.reason)
        is QoeEvent.BufferLevel -> onBufferLevel(event.ms)
        is QoeEvent.RebufferStart -> onRebufferStart()
        is QoeEvent.RebufferEnd -> onRebufferEnd(event.ms)
        is QoeEvent.DroppedFrames -> onDroppedFrames(event.n)
        is QoeEvent.Error -> onError(event.code, event.category, event.fatal)
        is QoeEvent.Seek -> onSeek(event.fromMs, event.toMs)
        is QoeEvent.SessionEnd -> onSessionEnd(event.reason, event.watchedMs)
    }
}
