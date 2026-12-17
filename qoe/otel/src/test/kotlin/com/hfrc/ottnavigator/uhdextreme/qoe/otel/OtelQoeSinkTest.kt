package com.hfrc.ottnavigator.uhdextreme.qoe.otel

import com.hfrc.ottnavigator.uhdextreme.qoe.api.ContentMeta
import io.opentelemetry.api.trace.SpanKind
import io.opentelemetry.api.trace.StatusCode
import io.opentelemetry.sdk.trace.data.SpanData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One test per QoeSink callback: the event maps to exactly one span with exact attributes.
 * The span model is the task's: `media.session` for the session, `media.segment` for events.
 */
class OtelQoeSinkTest {

    private val meta = ContentMeta(
        assetName = "BBC One HD",
        isLive = true,
        durationMs = 1_800_000L,
        streamType = "hls",
        drmType = "none",
    )

    private fun eventSpan(fire: (OtelQoeSink) -> Unit): SpanData {
        val pipeline = newOtelTestPipeline()
        try {
            pipeline.sink.onSessionStart("session-1", meta)
            fire(pipeline.sink)
            pipeline.sink.onSessionEnd("stop", 1_000L)
        } finally {
            pipeline.close()
        }
        return pipeline.exporter.exported.single { span -> span.name == OtelQoeSink.SPAN_SEGMENT }
    }

    @Test
    fun `onSessionStart maps to a media session span`() {
        val pipeline = newOtelTestPipeline()
        try {
            pipeline.sink.onSessionStart("session-1", meta)
            pipeline.sink.onSessionEnd("stop", 60_000L)
        } finally {
            pipeline.close()
        }

        val spans = pipeline.exporter.exported
        val session = spans.single { span -> span.name == OtelQoeSink.SPAN_SESSION }
        assertEquals(SpanKind.INTERNAL, session.kind)
        assertTrue(session.hasEnded())
        assertEquals(
            mapOf(
                "media.session.id" to "session-1",
                "media.asset.name" to "BBC One HD",
                "media.stream.type" to "hls",
                "media.asset.live" to true,
                "media.asset.duration.ms" to 1_800_000L,
                "media.drm.type" to "none",
                "media.watched.ms" to 60_000L,
                "media.session.end.reason" to "stop",
                "media.rebuffered" to false,
                "media.rebuffer.ms" to 0L,
                "media.dropped.frames" to 0L,
            ),
            session.attrs(),
        )
    }

    @Test
    fun `onPlaybackStart maps to a media segment span`() {
        val span = eventSpan { sink -> sink.onPlaybackStart("1080p50", 9_000) }
        assertEquals(
            mapOf(
                "media.event" to "playback.start",
                "media.variant" to "1080p50",
                "media.bitrate.kbps" to 9_000L,
            ),
            span.attrs(),
        )
    }

    @Test
    fun `onVariantChanged maps to a media segment span`() {
        val span = eventSpan { sink -> sink.onVariantChanged("720p25", 3_500, "abr") }
        assertEquals(
            mapOf(
                "media.event" to "variant.changed",
                "media.variant" to "720p25",
                "media.bitrate.kbps" to 3_500L,
                "media.variant.reason" to "abr",
            ),
            span.attrs(),
        )
    }

    @Test
    fun `onBufferLevel maps to a media segment span`() {
        val span = eventSpan { sink -> sink.onBufferLevel(12_000L) }
        assertEquals(
            mapOf("media.event" to "buffer.level", "media.buffer.ms" to 12_000L),
            span.attrs(),
        )
    }

    @Test
    fun `onRebufferStart maps to a media segment span and marks the session`() {
        val pipeline = newOtelTestPipeline()
        try {
            pipeline.sink.onSessionStart("session-1", meta)
            pipeline.sink.onRebufferStart()
            pipeline.sink.onSessionEnd("stop", 1_000L)
        } finally {
            pipeline.close()
        }
        val spans = pipeline.exporter.exported
        val segment = spans.single { span -> span.name == OtelQoeSink.SPAN_SEGMENT }
        assertEquals(
            mapOf("media.event" to "rebuffer.start", "media.rebuffered" to true),
            segment.attrs(),
        )
        val session = spans.single { span -> span.name == OtelQoeSink.SPAN_SESSION }
        assertEquals(true, session.attrs()["media.rebuffered"])
    }

    @Test
    fun `onRebufferEnd maps to a media segment span`() {
        val span = eventSpan { sink -> sink.onRebufferEnd(1_800L) }
        assertEquals(
            mapOf("media.event" to "rebuffer.end", "media.rebuffer.ms" to 1_800L),
            span.attrs(),
        )
    }

    @Test
    fun `onDroppedFrames maps to a media segment span and totals on the session`() {
        val pipeline = newOtelTestPipeline()
        try {
            pipeline.sink.onSessionStart("session-1", meta)
            pipeline.sink.onDroppedFrames(3L)
            pipeline.sink.onDroppedFrames(2L)
            pipeline.sink.onSessionEnd("stop", 1_000L)
        } finally {
            pipeline.close()
        }
        val spans = pipeline.exporter.exported
        val segments = spans.filter { span -> span.name == OtelQoeSink.SPAN_SEGMENT }
        assertEquals(
            listOf(
                mapOf("media.event" to "dropped.frames", "media.dropped.frames" to 3L),
                mapOf("media.event" to "dropped.frames", "media.dropped.frames" to 2L),
            ),
            segments.map { span -> span.attrs() },
        )
        val session = spans.single { span -> span.name == OtelQoeSink.SPAN_SESSION }
        assertEquals(5L, session.attrs()["media.dropped.frames"])
    }

    @Test
    fun `onError maps to a media segment span and sets the session error status`() {
        val pipeline = newOtelTestPipeline()
        try {
            pipeline.sink.onSessionStart("session-1", meta)
            pipeline.sink.onError("ERROR_CODE_DECODER_INIT_FAILED", "decoder", true)
            pipeline.sink.onSessionEnd("error", 42_000L)
        } finally {
            pipeline.close()
        }
        val spans = pipeline.exporter.exported
        val segment = spans.single { span -> span.name == OtelQoeSink.SPAN_SEGMENT }
        assertEquals(
            mapOf(
                "media.event" to "error",
                "media.error.code" to "ERROR_CODE_DECODER_INIT_FAILED",
                "media.error.category" to "decoder",
                "media.error.fatal" to true,
            ),
            segment.attrs(),
        )
        val session = spans.single { span -> span.name == OtelQoeSink.SPAN_SESSION }
        assertEquals(StatusCode.ERROR, session.status.statusCode)
        assertEquals("ERROR_CODE_DECODER_INIT_FAILED", session.attrs()["media.error.code"])
        assertEquals("decoder", session.attrs()["media.error.category"])
        assertEquals(true, session.attrs()["media.error.fatal"])
    }

    @Test
    fun `onSeek maps to a media segment span`() {
        val span = eventSpan { sink -> sink.onSeek(0L, 60_000L) }
        assertEquals(
            mapOf("media.event" to "seek", "media.seek.from" to 0L, "media.seek.to" to 60_000L),
            span.attrs(),
        )
    }

    @Test
    fun `onSessionEnd closes the media session span with the watched time and reason`() {
        val pipeline = newOtelTestPipeline()
        try {
            pipeline.sink.onSessionStart("session-1", meta)
            pipeline.sink.onSessionEnd("zap", 90_000L)
        } finally {
            pipeline.close()
        }
        val session = pipeline.exporter.exported.single { span ->
            span.name == OtelQoeSink.SPAN_SESSION
        }
        assertTrue(session.hasEnded())
        assertEquals(90_000L, session.attrs()["media.watched.ms"])
        assertEquals("zap", session.attrs()["media.session.end.reason"])
    }

    @Test
    fun `the session span records watched time, rebuffers and dropped frames on end`() {
        val pipeline = newOtelTestPipeline()
        try {
            pipeline.sink.onSessionStart("session-1", meta)
            pipeline.sink.onRebufferStart()
            pipeline.sink.onRebufferEnd(1_500L)
            pipeline.sink.onDroppedFrames(7L)
            pipeline.sink.onSessionEnd("zap", 90_000L)
        } finally {
            pipeline.close()
        }
        val session = pipeline.exporter.exported.single { span -> span.name == OtelQoeSink.SPAN_SESSION }
        val attrs = session.attrs()
        assertEquals(90_000L, attrs["media.watched.ms"])
        assertEquals("zap", attrs["media.session.end.reason"])
        assertEquals(true, attrs["media.rebuffered"])
        assertEquals(1_500L, attrs["media.rebuffer.ms"])
        assertEquals(7L, attrs["media.dropped.frames"])
    }

    @Test
    fun `content metadata is redacted before it becomes attributes`() {
        val pipeline = newOtelTestPipeline()
        try {
            pipeline.sink.onSessionStart(
                "http://alice:s3cret@10.0.0.5/session",
                ContentMeta(
                    assetName = "http://alice:s3cret@10.0.0.5:8080/live/bbc.ts",
                    isLive = true,
                    durationMs = 0L,
                    streamType = "hls",
                    drmType = "none",
                ),
            )
            pipeline.sink.onVariantChanged("1080p", 6_000, "http://bob:hunter2@host/reason")
            pipeline.sink.onSessionEnd("http://carol:pw@host/stop", 1_000L)
        } finally {
            pipeline.close()
        }

        val rendered = pipeline.exporter.exported.joinToString(" ") { span -> span.attrs().toString() }
        assertFalse("credentials leaked: $rendered", rendered.contains("alice"))
        assertFalse(rendered.contains("s3cret"))
        assertFalse(rendered.contains("hunter2"))
        assertFalse(rendered.contains("carol"))
        assertFalse(rendered.contains("http://"))
        val session = pipeline.exporter.exported.single { span -> span.name == OtelQoeSink.SPAN_SESSION }
        assertEquals("bbc.ts", session.attrs()["media.asset.name"])
    }
}
