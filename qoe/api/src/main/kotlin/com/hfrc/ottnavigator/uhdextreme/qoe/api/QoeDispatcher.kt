package com.hfrc.ottnavigator.uhdextreme.qoe.api

import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicLong
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Capacity of the dispatcher's bounded queue: 256 events.
 *
 * This is a normative value of the QoE contract (256), not a tunable. The queue is bounded so a
 * dead or slow sink can never grow the player process without limit; when it is full the
 * dispatcher drops the oldest queued event (drop-oldest) and counts it.
 */
const val QOE_QUEUE_CAPACITY: Int = 256

/**
 * Per-sink emission deadline: 250 ms.
 *
 * This is a normative value of the QoE contract (250 ms), not a tunable. A sink call that takes
 * longer is cancelled, counted as a timeout, and the dispatcher moves on to the next sink.
 */
const val QOE_SINK_TIMEOUT_MS: Long = 250L

/**
 * Counters for the dispatcher, in contract order.
 *
 * @property emitted events taken off the queue and fanned out to the sinks.
 * @property dropped events discarded because the 256-slot queue was full (drop-oldest).
 * @property timeouts per-sink calls that exceeded [QOE_SINK_TIMEOUT_MS].
 * @property failures per-sink calls that threw.
 */
data class QoeDispatchStats(
    val emitted: Long,
    val dropped: Long,
    val timeouts: Long,
    val failures: Long,
)

/**
 * Non-blocking QoE dispatcher: the player thread only enqueues, never calls a sink.
 *
 * Design:
 * - [dispatch] offers the event to an [ArrayBlockingQueue] of [QOE_QUEUE_CAPACITY]; when the
 *   queue is full the oldest queued event is dropped and counted (`dropped`), so the caller is
 *   never blocked by a slow or dead sink.
 * - Exactly one consumer thread (`qoe-dispatcher`) drains the queue. It increments `emitted`
 *   once per dequeued event and fans the event out to every registered sink.
 * - Each sink call is submitted to a daemon worker only so the consumer can enforce the
 *   [QOE_SINK_TIMEOUT_MS] deadline with [Future.get]; a call that exceeds it is cancelled,
 *   counted as a timeout, and the next sink still runs. A sink that throws is counted as a
 *   failure and never propagates.
 * - [close] stops the consumer and the sink-call workers; it is idempotent.
 *
 * The public constructor always uses the contract's two normative values; the `internal`
 * constructor exists only so the module's own tests can use a long deadline to make the
 * drop-oldest test deterministic. Callers cannot tune the contract values.
 */
class QoeDispatcher internal constructor(
    private val registry: QoeSinkRegistry,
    queueCapacity: Int,
    private val sinkTimeoutMs: Long,
) : AutoCloseable {

    /** The production dispatcher: bounded at 256 events, 250 ms per sink. */
    constructor(registry: QoeSinkRegistry) : this(registry, QOE_QUEUE_CAPACITY, QOE_SINK_TIMEOUT_MS)

    private val queue = ArrayBlockingQueue<QoeEvent>(queueCapacity)
    private val enqueueLock = Any()
    private val emittedCount = AtomicLong()
    private val droppedCount = AtomicLong()
    private val timeoutCount = AtomicLong()
    private val failureCount = AtomicLong()

    @Volatile
    private var running = true

    private val sinkCalls = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "qoe-sink-call").apply { isDaemon = true }
    }

    private val worker = Thread({ drain() }, "qoe-dispatcher").apply {
        isDaemon = true
        start()
    }

    /** Current counters; read it while the dispatcher runs for diagnostics and tests. */
    val stats: QoeDispatchStats
        get() = QoeDispatchStats(
            emitted = emittedCount.get(),
            dropped = droppedCount.get(),
            timeouts = timeoutCount.get(),
            failures = failureCount.get(),
        )

    /**
     * Enqueues one event. Never blocks on a sink; the only lock taken is the tiny one that
     * implements drop-oldest, and it is never held across a sink call.
     */
    fun dispatch(event: QoeEvent) {
        if (!running) return
        synchronized(enqueueLock) {
            if (queue.offer(event)) return
            // Full: drop the oldest queued event and make room for the newest.
            queue.poll()
            droppedCount.incrementAndGet()
            // The consumer may have freed another slot; if not, count the enqueue failure too.
            if (!queue.offer(event)) droppedCount.incrementAndGet()
        }
    }

    private fun drain() {
        while (running) {
            val event = try {
                queue.poll(POLL_INTERVAL_MS, TimeUnit.MILLISECONDS)
            } catch (e: InterruptedException) {
                if (!running) break else continue
            } ?: continue
            fanOut(event)
        }
    }

    private fun fanOut(event: QoeEvent) {
        emittedCount.incrementAndGet()
        for (sink in registry.rawSinks) {
            if (!running) return
            val call: Future<*> = try {
                sinkCalls.submit { sink.accept(event) }
            } catch (e: RejectedExecutionException) {
                failureCount.incrementAndGet()
                return
            }
            try {
                call.get(sinkTimeoutMs, TimeUnit.MILLISECONDS)
            } catch (e: TimeoutException) {
                call.cancel(true)
                timeoutCount.incrementAndGet()
                LOG.log(Level.FINE, "QoE sink " + sink.javaClass.name + " exceeded the deadline")
            } catch (e: ExecutionException) {
                failureCount.incrementAndGet()
                LOG.log(Level.FINE, "QoE sink " + sink.javaClass.name + " failed; isolated", e.cause)
            } catch (e: InterruptedException) {
                call.cancel(true)
                Thread.currentThread().interrupt()
                return
            }
        }
    }

    /** Stops the consumer and the sink-call workers; safe to call more than once. */
    override fun close() {
        if (!running) return
        running = false
        worker.interrupt()
        try {
            worker.join(CLOSE_JOIN_MS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        synchronized(enqueueLock) { queue.clear() }
        sinkCalls.shutdownNow()
    }

    private companion object {
        const val POLL_INTERVAL_MS = 50L
        const val CLOSE_JOIN_MS = 1000L
        val LOG: Logger = Logger.getLogger("QoeDispatcher")
    }
}
