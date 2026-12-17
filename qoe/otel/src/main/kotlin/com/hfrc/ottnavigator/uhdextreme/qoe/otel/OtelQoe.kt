package com.hfrc.ottnavigator.uhdextreme.qoe.otel

import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeSink
import io.opentelemetry.api.common.AttributeKey
import io.opentelemetry.sdk.resources.Resource
import io.opentelemetry.sdk.trace.SdkTracerProvider

/**
 * Entry point of the OpenTelemetry QoE backend.
 *
 * The app (wiring task) owns the lifecycle: it builds the sink only when an OTLP endpoint is
 * configured, feeds it to the QoE dispatcher, and calls [OtelQoeHandle.close] on shutdown.
 * Nothing here is registered through `ServiceLoader` on purpose: an unconfigured OpenTelemetry
 * sink would have no endpoint and must not activate by itself.
 *
 * The returned [`sink`][OtelQoeHandle.sink] is an [ErrorSink] wrapper: 100% of error sessions,
 * `config.successfulSessionSampleRatio` of successful sessions.
 */
object OtelQoe {

    /** Instrumentation scope name used on every span. */
    const val SCOPE_NAME: String = "com.hfrc.ottnavigator.uhdextreme.qoe"

    /** Instrumentation scope version used on every span. */
    const val SCOPE_VERSION: String = "0.1.0"

    /** Builds the exporter, the batching processor, the provider and the sampling sink. */
    fun open(config: OtelConfig): OtelQoeHandle {
        val exporter = OtlpHttpSpanExporter(config)
        val processor = BatchingSpanProcessor(
            exporter = exporter,
            batchSize = config.batchSize,
            scheduleDelayMs = config.scheduleDelayMs,
            queueCapacity = config.queueCapacity,
        )
        val resource = Resource.getDefault()
            .toBuilder()
            .put(AttributeKey.stringKey("service.name"), config.serviceName)
            .build()
        val provider = SdkTracerProvider.builder()
            .setResource(resource)
            .addSpanProcessor(processor)
            .build()
        val sink: QoeSink = ErrorSink(
            delegate = OtelQoeSink(provider.get(SCOPE_NAME)),
            successfulSessionSampleRatio = config.successfulSessionSampleRatio,
            maxBufferedEventsPerSession = config.maxBufferedEventsPerSession,
        )
        return OtelQoeHandle(sink = sink, provider = provider)
    }
}

/**
 * Live OpenTelemetry QoE pipeline.
 *
 * @property sink the sampling sink to register with the QoE dispatcher/registry.
 */
class OtelQoeHandle internal constructor(
    val sink: QoeSink,
    private val provider: SdkTracerProvider,
) : AutoCloseable {

    /** Flushes pending batches and releases the exporter thread; idempotent. */
    override fun close() {
        provider.shutdown()
    }
}
