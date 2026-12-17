package com.hfrc.ottnavigator.uhdextreme.qoe.otel

import io.opentelemetry.sdk.common.CompletableResultCode
import io.opentelemetry.sdk.trace.data.SpanData
import io.opentelemetry.sdk.trace.export.SpanExporter
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Transport used by [OtlpHttpSpanExporter]; injectable so tests can simulate a slow or broken
 * collector without a network.
 */
fun interface OtlpTransport {
    /** POSTs [body] and returns the HTTP status code; throws on connect/read failure. */
    fun post(
        endpoint: String,
        headers: Map<String, String>,
        body: String,
        timeoutMs: Long,
    ): Int
}

/** Real transport: `java.net.HttpURLConnection` (present on every supported Android API). */
class HttpUrlConnectionTransport : OtlpTransport {
    override fun post(
        endpoint: String,
        headers: Map<String, String>,
        body: String,
        timeoutMs: Long,
    ): Int {
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        try {
            val timeout = timeoutMs.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt()
            connection.requestMethod = "POST"
            connection.connectTimeout = timeout
            connection.readTimeout = timeout
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("User-Agent", "ottnavigator-uhdextreme-qoe/0.1")
            headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            val bytes = body.toByteArray(Charsets.UTF_8)
            connection.setFixedLengthStreamingMode(bytes.size)
            connection.outputStream.use { stream -> stream.write(bytes) }
            return connection.responseCode
        } finally {
            connection.disconnect()
        }
    }
}

/**
 * OTLP/HTTP JSON span exporter.
 *
 * - The endpoint, headers and timeout come from [OtelConfig]; nothing is hardcoded and no
 *   credential is bundled.
 * - [export] serializes the batch on the calling thread and performs the HTTP POST on a single
 *   daemon thread, returning an unfinished [CompletableResultCode] immediately. A slow or
 *   unreachable collector therefore never blocks the caller; failures complete the result as
 *   failed and are counted.
 * - [flush] queues a no-op behind the pending exports, so it completes when they have finished.
 * - [shutdown] stops the worker; it is idempotent.
 */
class OtlpHttpSpanExporter internal constructor(
    private val config: OtelConfig,
    private val transport: OtlpTransport,
) : SpanExporter {

    /** Production exporter. */
    constructor(config: OtelConfig) : this(config, HttpUrlConnectionTransport())

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "qoe-otel-http").apply { isDaemon = true }
    }

    @Volatile
    private var stopped = false

    private val attempts = AtomicLong()
    private val successes = AtomicLong()
    private val failures = AtomicLong()
    private val pending = AtomicInteger()

    /** Exporter counters for diagnostics and tests. */
    val stats: OtlpExporterStats
        get() = OtlpExporterStats(
            attempts = attempts.get(),
            successes = successes.get(),
            failures = failures.get(),
            pending = pending.get(),
        )

    override fun export(spans: Collection<SpanData>): CompletableResultCode {
        val result = CompletableResultCode()
        if (spans.isEmpty()) {
            result.succeed()
            return result
        }
        if (stopped) {
            result.fail()
            return result
        }
        val body = try {
            OtlpJsonSerializer.serialize(config.serviceName, spans)
        } catch (t: Throwable) {
            failures.incrementAndGet()
            LOG.log(Level.FINE, "OTLP serialization failed; batch dropped", t)
            result.fail()
            return result
        }
        try {
            executor.execute {
                pending.incrementAndGet()
                attempts.incrementAndGet()
                try {
                    val status = transport.post(
                        config.endpoint,
                        config.headers,
                        body,
                        config.exporterTimeoutMs,
                    )
                    if (status in 200..299) {
                        successes.incrementAndGet()
                        result.succeed()
                    } else {
                        failures.incrementAndGet()
                        LOG.fine("OTLP collector returned HTTP " + status + "; batch dropped")
                        result.fail()
                    }
                } catch (t: Throwable) {
                    failures.incrementAndGet()
                    LOG.log(Level.FINE, "OTLP export failed; batch dropped", t)
                    result.fail()
                } finally {
                    pending.decrementAndGet()
                }
            }
        } catch (e: RejectedExecutionException) {
            failures.incrementAndGet()
            result.fail()
        }
        return result
    }

    override fun flush(): CompletableResultCode {
        val result = CompletableResultCode()
        try {
            executor.execute { result.succeed() }
        } catch (e: RejectedExecutionException) {
            result.fail()
        }
        return result
    }

    override fun shutdown(): CompletableResultCode {
        stopped = true
        executor.shutdown()
        return CompletableResultCode.ofSuccess()
    }

    /**
     * Waits until no HTTP export is pending. Test/diagnostics helper; the production path never
     * needs it because failures are counted and swallowed.
     */
    fun awaitIdle(timeoutMs: Long = 5_000L): Boolean {
        val deadline = System.nanoTime() + timeoutMs * 1_000_000L
        while (System.nanoTime() < deadline) {
            if (pending.get() == 0) return true
            Thread.sleep(2L)
        }
        return pending.get() == 0
    }

    private companion object {
        val LOG: Logger = Logger.getLogger("OtlpHttpSpanExporter")
    }
}

/**
 * Counters of [OtlpHttpSpanExporter].
 *
 * @property attempts HTTP posts started.
 * @property successes posts that returned 2xx.
 * @property failures posts that failed or returned a non-2xx status.
 * @property pending posts currently in flight.
 */
data class OtlpExporterStats(
    val attempts: Long,
    val successes: Long,
    val failures: Long,
    val pending: Int,
)
