package com.hfrc.ottnavigator.uhdextreme.qoe.otel

import io.opentelemetry.sdk.trace.SdkTracerProvider
import io.opentelemetry.sdk.trace.data.SpanData
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicReference

/**
 * OtlpHttpSpanExporter: OTLP JSON payload, a real HTTP POST to a local collector, and failure /
 * timeout isolation (a slow or dead endpoint must never block the caller nor throw).
 */
class OtlpHttpSpanExporterTest {

    @Test
    fun `serializer emits an OTLP JSON traces request with project media attributes`() {
        val json = OtlpJsonSerializer.serialize("ottnavigator-uhdextreme", listOf(sampleSpan()))

        assertTrue(json.startsWith("{\"resourceSpans\":[{"))
        assertTrue(json.contains("\"service.name\""))
        assertTrue(json.contains("\"scopeSpans\""))
        assertTrue(json.contains("\"spans\""))
        assertTrue(json.contains("\"media.session.id\""))
        assertTrue(json.contains("\"stringValue\":\"session-1\""))
        assertTrue(json.contains("\"intValue\":\"42000\""))
        assertTrue(json.contains("\"startTimeUnixNano\""))
        assertTrue(json.contains("\"endTimeUnixNano\""))
        assertTrue(json.contains("media.session"))
    }

    @Test
    fun `a real local collector receives the OTLP JSON payload`() {
        val server = ServerSocket(0)
        val received = AtomicReference<String>("")
        val serverThread = Thread {
            try {
                server.accept().use { socket ->
                    val (headers, body) = readHttpRequest(socket.getInputStream())
                    received.set(headers + "\r\n" + body)
                    socket.getOutputStream().apply {
                        write("HTTP/1.1 200 OK\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                        flush()
                    }
                }
            } catch (t: Throwable) {
                received.set("SERVER-ERROR " + t)
            }
        }
        serverThread.isDaemon = true
        serverThread.start()

        val exporter = OtlpHttpSpanExporter(
            OtelConfig(
                endpoint = "http://127.0.0.1:" + server.localPort + "/v1/traces",
                exporterTimeoutMs = 2_000L,
            ),
        )
        try {
            val result = exporter.export(listOf(sampleSpan()))
            assertTrue("export did not complete", awaitUntil(5_000L) { result.isDone })
            assertTrue("export failed: " + received.get(), result.isSuccess)
            assertTrue(awaitUntil(2_000L) { received.get().contains("media.session.id") })
            assertTrue(
                "collector did not receive OTLP body: " + received.get(),
                received.get().contains("\"resourceSpans\""),
            )
        } finally {
            exporter.shutdown()
            server.close()
        }
    }

    @Test
    fun `a refused endpoint fails without throwing or blocking the caller`() {
        val port = closedPort()
        val exporter = OtlpHttpSpanExporter(
            OtelConfig(endpoint = "http://127.0.0.1:" + port + "/v1/traces", exporterTimeoutMs = 300L),
        )
        try {
            val start = System.nanoTime()
            val result = exporter.export(listOf(sampleSpan()))
            val callMs = (System.nanoTime() - start) / 1_000_000L
            assertTrue("export() blocked for " + callMs + " ms", callMs < 100L)
            assertTrue("result did not complete", awaitUntil(5_000L) { result.isDone })
            assertFalse(result.isSuccess)
            assertTrue(awaitUntil(2_000L) { exporter.stats.failures >= 1L })
        } finally {
            exporter.shutdown()
        }
    }

    @Test
    fun `a collector that never answers times out within the configured budget`() {
        val server = ServerSocket(0)
        val serverThread = Thread {
            try {
                server.accept().use { socket ->
                    Thread.sleep(10_000L)
                    socket.getOutputStream().write("HTTP/1.1 200 OK\r\n\r\n".toByteArray())
                }
            } catch (t: Throwable) {
                // The client times out first; the server thread is a daemon and may just end.
            }
        }
        serverThread.isDaemon = true
        serverThread.start()

        val exporter = OtlpHttpSpanExporter(
            OtelConfig(
                endpoint = "http://127.0.0.1:" + server.localPort + "/v1/traces",
                exporterTimeoutMs = 200L,
            ),
        )
        try {
            val start = System.nanoTime()
            val result = exporter.export(listOf(sampleSpan()))
            val callMs = (System.nanoTime() - start) / 1_000_000L
            assertTrue("export() blocked for " + callMs + " ms", callMs < 100L)

            assertTrue("result did not complete", awaitUntil(4_000L) { result.isDone })
            val elapsedMs = (System.nanoTime() - start) / 1_000_000L
            assertFalse("a silent collector must not be a success", result.isSuccess)
            assertTrue(
                "timeout budget not honoured: " + elapsedMs + " ms",
                elapsedMs < 2_500L,
            )
            assertTrue(awaitUntil(2_000L) { exporter.stats.failures >= 1L })
        } finally {
            exporter.shutdown()
            server.close()
        }
    }

    private fun sampleSpan(): SpanData {
        val exporter = InMemorySpanExporter()
        val provider = SdkTracerProvider.builder()
            .addSpanProcessor(SimpleSpanProcessor.create(exporter))
            .build()
        provider.get("test").spanBuilder("media.session")
            .setAttribute(MediaQoeAttributes.SESSION_ID, "session-1")
            .setAttribute(MediaQoeAttributes.WATCHED_MS, 42_000L)
            .startSpan()
            .end()
        provider.shutdown()
        return exporter.exported.single()
    }

    private fun closedPort(): Int = ServerSocket(0).use { socket -> socket.localPort }

    private fun readHttpRequest(input: java.io.InputStream): Pair<String, String> {
        val headerBytes = ByteArrayOutputStream()
        var state = 0
        while (state < 4) {
            val next = input.read()
            if (next == -1) break
            headerBytes.write(next)
            state = when {
                next == '\r'.code && state == 0 -> 1
                next == '\n'.code && state == 1 -> 2
                next == '\r'.code && state == 2 -> 3
                next == '\n'.code && state == 3 -> 4
                else -> 0
            }
        }
        val headers = headerBytes.toString(Charsets.UTF_8.name())
        val contentLength = Regex("(?i)content-length:\\s*(\\d+)")
            .find(headers)
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull() ?: 0
        val body = ByteArray(contentLength)
        var read = 0
        while (read < contentLength) {
            val count = input.read(body, read, contentLength - read)
            if (count <= 0) break
            read += count
        }
        return headers to String(body, 0, read, Charsets.UTF_8)
    }
}
