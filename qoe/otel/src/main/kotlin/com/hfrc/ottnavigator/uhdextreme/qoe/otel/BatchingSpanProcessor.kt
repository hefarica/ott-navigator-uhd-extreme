package com.hfrc.ottnavigator.uhdextreme.qoe.otel

import io.opentelemetry.context.Context
import io.opentelemetry.sdk.common.CompletableResultCode
import io.opentelemetry.sdk.trace.ReadWriteSpan
import io.opentelemetry.sdk.trace.ReadableSpan
import io.opentelemetry.sdk.trace.SpanProcessor
import io.opentelemetry.sdk.trace.data.SpanData
import io.opentelemetry.sdk.trace.export.SpanExporter
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Batched, asynchronous [SpanProcessor] used by the QoE OpenTelemetry pipeline.
 *
 * - [onEnd] only appends the span to a bounded in-memory queue; it never blocks and never calls
 *   the exporter on the caller (QoE dispatcher) thread. When the queue is full the oldest span is
 *   dropped and counted.
 * - One daemon thread (`qoe-otel-batch`) accumulates up to [batchSize] spans or up to
 *   [scheduleDelayMs] and hands the batch to the [SpanExporter]. Export failures are counted and
 *   logged, never thrown.
 * - [forceFlush] drains the queue; [shutdown] drains, stops the thread and shuts the exporter
 *   down. Both are idempotent.
 *
 * This replaces the SDK's `BatchSpanProcessor` on purpose: the SDK builder takes
 * `java.time.Duration`, which is not available below Android API 26 without desugaring, and this
 * module must stay loadable on the API 21 floor of the app.
 */
class BatchingSpanProcessor(
    private val exporter: SpanExporter,
    private val batchSize: Int,
    private val scheduleDelayMs: Long,
    private val queueCapacity: Int = DEFAULT_QUEUE_CAPACITY,
) : SpanProcessor, AutoCloseable {

    private val queue = ArrayBlockingQueue<ReadableSpan>(queueCapacity)
    private val lock = Any()

    @Volatile
    private var running = true

    private val exportedSpans = AtomicLong()
    private val batches = AtomicLong()
    private val failedExports = AtomicLong()
    private val droppedSpans = AtomicLong()
    private val rejectedSpans = AtomicLong()

    private val worker = Thread({ runLoop() }, "qoe-otel-batch").apply {
        isDaemon = true
        start()
    }

    /** Processor counters for diagnostics and tests. */
    val stats: BatchProcessorStats
        get() = BatchProcessorStats(
            exportedSpans = exportedSpans.get(),
            batches = batches.get(),
            failedExports = failedExports.get(),
            droppedSpans = droppedSpans.get(),
            rejectedSpans = rejectedSpans.get(),
        )

    override fun onStart(parentContext: Context, span: ReadWriteSpan) = Unit

    override fun isStartRequired(): Boolean = false

    override fun onEnd(span: ReadableSpan) {
        if (!running) {
            rejectedSpans.incrementAndGet()
            return
        }
        synchronized(lock) {
            if (queue.offer(span)) return
            // Bounded: drop the oldest span so the player-side call never blocks.
            queue.poll()
            droppedSpans.incrementAndGet()
            if (!queue.offer(span)) {
                droppedSpans.incrementAndGet()
            }
        }
    }

    override fun isEndRequired(): Boolean = true

    override fun forceFlush(): CompletableResultCode {
        drainAndExport()
        return CompletableResultCode.ofSuccess()
    }

    override fun shutdown(): CompletableResultCode {
        if (!running) return CompletableResultCode.ofSuccess()
        running = false
        worker.interrupt()
        try {
            worker.join(SHUTDOWN_JOIN_MS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        drainAndExport()
        exporter.flush()
        exporter.shutdown()
        return CompletableResultCode.ofSuccess()
    }

    override fun close() {
        shutdown()
    }

    private fun runLoop() {
        while (running) {
            val first = try {
                queue.poll(scheduleDelayMs, TimeUnit.MILLISECONDS)
            } catch (e: InterruptedException) {
                if (!running) break else continue
            } ?: continue
            exportBatch(collectBatch(first))
        }
    }

    /**
     * Collects the first span plus as many queued spans as fit until the batch is full or the
     * schedule delay deadline is reached.
     */
    private fun collectBatch(first: ReadableSpan): List<SpanData> {
        val batch = ArrayList<SpanData>(batchSize)
        batch.add(first.toSpanData())
        val deadline = System.nanoTime() + scheduleDelayMs * 1_000_000L
        while (batch.size < batchSize) {
            val remainingNanos = deadline - System.nanoTime()
            if (remainingNanos <= 0L) break
            val next = try {
                queue.poll(remainingNanos, TimeUnit.NANOSECONDS)
            } catch (e: InterruptedException) {
                if (!running) break else continue
            } ?: break
            batch.add(next.toSpanData())
        }
        return batch
    }

    private fun drainAndExport() {
        while (true) {
            val first = queue.poll() ?: break
            exportBatch(collectBatch(first))
        }
    }

    private fun exportBatch(batch: List<SpanData>) {
        if (batch.isEmpty()) return
        try {
            val result = exporter.export(batch)
            batches.incrementAndGet()
            exportedSpans.addAndGet(batch.size.toLong())
            result.whenComplete {
                if (!result.isSuccess) failedExports.incrementAndGet()
            }
        } catch (t: Throwable) {
            failedExports.incrementAndGet()
            LOG.log(Level.FINE, "OTel batch export failed; batch dropped", t)
        }
    }

    companion object {
        /** Default span queue bound. */
        const val DEFAULT_QUEUE_CAPACITY: Int = 2_048

        private const val SHUTDOWN_JOIN_MS = 2_000L
        private val LOG: Logger = Logger.getLogger("BatchingSpanProcessor")
    }
}

/**
 * Counters of [BatchingSpanProcessor].
 *
 * @property exportedSpans spans handed to the exporter.
 * @property batches export calls made.
 * @property failedExports batches whose export result failed or threw.
 * @property droppedSpans spans dropped because the span queue was full.
 * @property rejectedSpans spans arriving after shutdown.
 */
data class BatchProcessorStats(
    val exportedSpans: Long,
    val batches: Long,
    val failedExports: Long,
    val droppedSpans: Long,
    val rejectedSpans: Long,
)
