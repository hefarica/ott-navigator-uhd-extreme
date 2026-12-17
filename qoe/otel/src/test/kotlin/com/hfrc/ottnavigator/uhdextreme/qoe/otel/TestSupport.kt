package com.hfrc.ottnavigator.uhdextreme.qoe.otel

import io.opentelemetry.sdk.common.CompletableResultCode
import io.opentelemetry.sdk.trace.SdkTracerProvider
import io.opentelemetry.sdk.trace.data.SpanData
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor
import io.opentelemetry.sdk.trace.export.SpanExporter
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** Test exporter that keeps every [SpanData] it receives, in arrival order. */
internal class InMemorySpanExporter : SpanExporter {
    private val spans = CopyOnWriteArrayList<SpanData>()

    val exported: List<SpanData>
        get() = spans.toList()

    override fun export(spans: Collection<SpanData>): CompletableResultCode {
        this.spans.addAll(spans)
        return CompletableResultCode.ofSuccess()
    }

    override fun flush(): CompletableResultCode = CompletableResultCode.ofSuccess()

    override fun shutdown(): CompletableResultCode = CompletableResultCode.ofSuccess()
}

/** Test exporter that sleeps in [export], to prove the batch processor never blocks its caller. */
internal class SlowSpanExporter(private val delayMs: Long) : SpanExporter {
    val calls = AtomicInteger()

    override fun export(spans: Collection<SpanData>): CompletableResultCode {
        calls.incrementAndGet()
        try {
            Thread.sleep(delayMs)
        } catch (e: InterruptedException) {
            // Expected when the processor is shut down mid-export.
        }
        return CompletableResultCode.ofSuccess()
    }

    override fun flush(): CompletableResultCode = CompletableResultCode.ofSuccess()

    override fun shutdown(): CompletableResultCode = CompletableResultCode.ofSuccess()
}

/** Test exporter whose every export fails, to prove failures are counted and swallowed. */
internal class FailingSpanExporter : SpanExporter {
    val calls = AtomicInteger()

    override fun export(spans: Collection<SpanData>): CompletableResultCode {
        calls.incrementAndGet()
        val result = CompletableResultCode()
        result.fail()
        return result
    }

    override fun flush(): CompletableResultCode = CompletableResultCode.ofSuccess()

    override fun shutdown(): CompletableResultCode = CompletableResultCode.ofSuccess()
}

/** A provider + in-memory exporter + real [OtelQoeSink], for mapping tests. */
internal class OtelTestPipeline {
    val exporter = InMemorySpanExporter()
    val provider: SdkTracerProvider = SdkTracerProvider.builder()
        .addSpanProcessor(SimpleSpanProcessor.create(exporter))
        .build()
    val sink = OtelQoeSink(provider.get("qoe-otel-test"))

    fun close() {
        provider.shutdown()
    }
}

internal fun newOtelTestPipeline(): OtelTestPipeline = OtelTestPipeline()

/** Attribute map keyed by the string key, with the raw OTel value (String/Boolean/Long/...). */
internal fun SpanData.attrs(): Map<String, Any> =
    attributes.asMap().entries.associate { entry -> entry.key.key to entry.value }

/** Polls [condition] until true or [timeoutMs] elapses. */
internal fun awaitUntil(timeoutMs: Long, condition: () -> Boolean): Boolean {
    val deadline = System.nanoTime() + timeoutMs * 1_000_000L
    while (System.nanoTime() < deadline) {
        if (condition()) return true
        Thread.sleep(2L)
    }
    return condition()
}
