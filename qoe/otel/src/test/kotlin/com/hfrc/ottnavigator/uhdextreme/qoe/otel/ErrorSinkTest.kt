package com.hfrc.ottnavigator.uhdextreme.qoe.otel

import com.hfrc.ottnavigator.uhdextreme.qoe.api.ContentMeta
import com.hfrc.ottnavigator.uhdextreme.qoe.api.NoopSink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ErrorSink: 100% of error sessions, 10% of successful sessions, deterministic by session id.
 */
class ErrorSinkTest {

    private val meta = ContentMeta("BBC One HD", true, 0L, "hls", "none")

    @Test
    fun `session sampling is deterministic for a fixed session id`() {
        val first = ErrorSink(NoopSink, 0.1)
        val second = ErrorSink(NoopSink, 0.1)
        for (id in listOf("session-1", "session-2", "zap-42", "mitv-afmu1-7")) {
            assertEquals(
                "decision for " + id + " must be stable",
                first.shouldExportSession(id),
                second.shouldExportSession(id),
            )
        }
        // Repeated calls on the same instance are also stable.
        val id = "session-1"
        assertEquals(first.shouldExportSession(id), first.shouldExportSession(id))
    }

    @Test
    fun `about ten percent of successful sessions are sampled`() {
        val sink = ErrorSink(NoopSink, 0.1)
        val ids = (0 until 1_000).map { index -> "session-" + index }
        val sampled = ids.count { id -> sink.shouldExportSession(id) }
        assertTrue("sampled=" + sampled + " of 1000", sampled in 60..140)
    }

    @Test
    fun `ratio boundaries are honoured`() {
        val never = ErrorSink(NoopSink, 0.0)
        val always = ErrorSink(NoopSink, 1.0)
        assertFalse(never.shouldExportSession("session-1"))
        assertFalse(never.shouldExportSession("session-2"))
        assertTrue(always.shouldExportSession("session-1"))
        assertTrue(always.shouldExportSession("session-2"))
    }

    @Test
    fun `an error session is exported at 100 percent even when sampling would drop it`() {
        val decision = ErrorSink(NoopSink, 0.1)
        val id = firstRejectedSessionId(decision)
        val pipeline = newOtelTestPipeline()
        val sink = ErrorSink(pipeline.sink, 0.1)
        try {
            sink.onSessionStart(id, meta)
            sink.onPlaybackStart("1080p50", 9_000)
            sink.onError("ERROR_CODE_IO_UNSPECIFIED", "network", false)
            sink.onSessionEnd("error", 10_000L)
        } finally {
            pipeline.close()
        }

        assertEquals(1L, sink.stats.exportedSessions)
        assertEquals(0L, sink.stats.droppedSessions)
        val spans = pipeline.exporter.exported
        assertTrue(spans.any { span -> span.name == OtelQoeSink.SPAN_SESSION })
        assertTrue(
            spans.any { span ->
                span.name == OtelQoeSink.SPAN_SEGMENT && span.attrs()["media.event"] == "error"
            },
        )
    }

    @Test
    fun `a successful session rejected by the sampler is not exported`() {
        val decision = ErrorSink(NoopSink, 0.1)
        val id = firstRejectedSessionId(decision)
        val pipeline = newOtelTestPipeline()
        val sink = ErrorSink(pipeline.sink, 0.1)
        try {
            sink.onSessionStart(id, meta)
            sink.onPlaybackStart("1080p50", 9_000)
            sink.onSessionEnd("stop", 10_000L)
        } finally {
            pipeline.close()
        }

        assertEquals(1L, sink.stats.droppedSessions)
        assertEquals(0L, sink.stats.exportedSessions)
        assertTrue(pipeline.exporter.exported.isEmpty())
    }

    @Test
    fun `a successful session accepted by the sampler is exported`() {
        val decision = ErrorSink(NoopSink, 0.1)
        val id = firstAcceptedSessionId(decision)
        val pipeline = newOtelTestPipeline()
        val sink = ErrorSink(pipeline.sink, 0.1)
        try {
            sink.onSessionStart(id, meta)
            sink.onPlaybackStart("1080p50", 9_000)
            sink.onSessionEnd("stop", 10_000L)
        } finally {
            pipeline.close()
        }

        assertEquals(1L, sink.stats.exportedSessions)
        assertEquals(0L, sink.stats.droppedSessions)
        val spans = pipeline.exporter.exported
        assertTrue(spans.any { span -> span.name == OtelQoeSink.SPAN_SESSION })
        assertTrue(
            spans.any { span ->
                span.name == OtelQoeSink.SPAN_SEGMENT && span.attrs()["media.event"] == "playback.start"
            },
        )
    }

    @Test
    fun `buffer overflow drops the oldest events but the error session still exports`() {
        val pipeline = newOtelTestPipeline()
        val sink = ErrorSink(pipeline.sink, 0.1, maxBufferedEventsPerSession = 4)
        try {
            sink.onSessionStart("session-1", meta)
            repeat(10) { index -> sink.onBufferLevel(index.toLong()) }
            sink.onError("ERROR_CODE_IO_UNSPECIFIED", "network", true)
            sink.onSessionEnd("error", 1_000L)
        } finally {
            pipeline.close()
        }

        assertTrue("overflow=" + sink.stats.overflowEvents, sink.stats.overflowEvents >= 6L)
        val events = pipeline.exporter.exported
            .filter { span -> span.name == OtelQoeSink.SPAN_SEGMENT }
            .mapNotNull { span -> span.attrs()["media.event"] as? String }
        assertTrue(events.contains("error"))
        assertTrue(events.contains("buffer.level"))
        assertTrue(pipeline.exporter.exported.any { span -> span.name == OtelQoeSink.SPAN_SESSION })
    }

    @Test
    fun `events outside a session are forwarded immediately`() {
        val pipeline = newOtelTestPipeline()
        val sink = ErrorSink(pipeline.sink, 0.1)
        try {
            sink.onBufferLevel(500L)
        } finally {
            pipeline.close()
        }
        assertEquals(1L, sink.stats.unbufferedEvents)
        assertTrue(
            pipeline.exporter.exported.any { span ->
                span.name == OtelQoeSink.SPAN_SEGMENT && span.attrs()["media.event"] == "buffer.level"
            },
        )
    }

    private fun firstRejectedSessionId(sink: ErrorSink): String {
        var index = 0
        while (true) {
            val id = "session-" + index
            if (!sink.shouldExportSession(id)) return id
            index++
        }
    }

    private fun firstAcceptedSessionId(sink: ErrorSink): String {
        var index = 0
        while (true) {
            val id = "session-" + index
            if (sink.shouldExportSession(id)) return id
            index++
        }
    }
}
