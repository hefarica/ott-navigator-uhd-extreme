package com.hfrc.ottnavigator.uhdextreme.qoe.otel

import io.opentelemetry.sdk.common.CompletableResultCode
import io.opentelemetry.sdk.trace.SdkTracerProvider
import io.opentelemetry.sdk.trace.export.SpanExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * BatchingSpanProcessor: batched background export, non-blocking onEnd, failure tolerance, a
 * bounded drop-oldest queue and clean shutdown.
 */
class BatchingSpanProcessorTest {

    @Test
    fun `spans are batched by size on a background thread`() {
        val exporter = InMemorySpanExporter()
        val processor = BatchingSpanProcessor(
            exporter = exporter,
            batchSize = 5,
            scheduleDelayMs = 100L,
        )
        val provider = SdkTracerProvider.builder().addSpanProcessor(processor).build()
        try {
            val tracer = provider.get("test")
            repeat(12) { index -> tracer.spanBuilder("span-" + index).startSpan().end() }

            assertTrue(
                "exported=" + processor.stats.exportedSpans,
                awaitUntil(3_000L) { processor.stats.exportedSpans == 12L },
            )
            assertEquals(12, exporter.exported.size)
            assertTrue("batches=" + processor.stats.batches, processor.stats.batches >= 2L)
            assertEquals(0L, processor.stats.failedExports)
            assertEquals(0L, processor.stats.droppedSpans)
        } finally {
            provider.shutdown()
        }
    }

    @Test
    fun `onEnd never blocks on a slow exporter`() {
        val exporter = SlowSpanExporter(500L)
        val processor = BatchingSpanProcessor(
            exporter = exporter,
            batchSize = 20,
            scheduleDelayMs = 10L,
        )
        val provider = SdkTracerProvider.builder().addSpanProcessor(processor).build()
        try {
            val tracer = provider.get("test")
            val start = System.nanoTime()
            repeat(20) { index -> tracer.spanBuilder("slow-" + index).startSpan().end() }
            val elapsedMs = (System.nanoTime() - start) / 1_000_000L
            assertTrue("20 span ends took " + elapsedMs + " ms", elapsedMs < 1_000L)
            assertTrue("exporter never called", awaitUntil(3_000L) { exporter.calls.get() >= 1 })
        } finally {
            provider.shutdown()
        }
    }

    @Test
    fun `an exporter failure is counted and never thrown`() {
        val exporter = FailingSpanExporter()
        val processor = BatchingSpanProcessor(
            exporter = exporter,
            batchSize = 2,
            scheduleDelayMs = 10L,
        )
        val provider = SdkTracerProvider.builder().addSpanProcessor(processor).build()
        try {
            val tracer = provider.get("test")
            repeat(2) { index -> tracer.spanBuilder("fail-" + index).startSpan().end() }
            assertTrue(
                "failedExports=" + processor.stats.failedExports,
                awaitUntil(3_000L) { processor.stats.failedExports >= 1L },
            )
            assertEquals(2L, processor.stats.exportedSpans)
        } finally {
            provider.shutdown()
        }
    }

    @Test
    fun `a full queue drops the oldest spans instead of blocking`() {
        val gate = CountDownLatch(1)
        val blockingExporter = object : SpanExporter {
            override fun export(spans: Collection<io.opentelemetry.sdk.trace.data.SpanData>): CompletableResultCode {
                try {
                    gate.await(5L, TimeUnit.SECONDS)
                } catch (e: InterruptedException) {
                    // Expected when the processor is shut down.
                }
                return CompletableResultCode.ofSuccess()
            }

            override fun flush(): CompletableResultCode = CompletableResultCode.ofSuccess()

            override fun shutdown(): CompletableResultCode = CompletableResultCode.ofSuccess()
        }
        val processor = BatchingSpanProcessor(
            exporter = blockingExporter,
            batchSize = 1,
            scheduleDelayMs = 10L,
            queueCapacity = 8,
        )
        val provider = SdkTracerProvider.builder().addSpanProcessor(processor).build()
        try {
            val tracer = provider.get("test")
            repeat(100) { index -> tracer.spanBuilder("drop-" + index).startSpan().end() }
            assertTrue(
                "droppedSpans=" + processor.stats.droppedSpans,
                processor.stats.droppedSpans > 0L,
            )
        } finally {
            gate.countDown()
            provider.shutdown()
        }
    }
}
