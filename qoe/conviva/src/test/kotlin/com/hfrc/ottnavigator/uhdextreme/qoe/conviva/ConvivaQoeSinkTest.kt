package com.hfrc.ottnavigator.uhdextreme.qoe.conviva

import com.hfrc.ottnavigator.uhdextreme.qoe.api.ContentMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The QoeSink -> ConvivaSensor mapping, asserted call-by-call with the FakeSensor (no AAR).
 */
class ConvivaQoeSinkTest {

    private val customerKey = "test-customer-key"
    private val meta = ContentMeta(
        assetName = "BBC One HD",
        isLive = true,
        durationMs = 1_800_000L,
        streamType = "hls",
        drmType = "none",
    )

    @Test
    fun `session start creates a session with ContentMetadata and CustomerKey`() {
        val sensor = FakeConvivaSensor()
        ConvivaQoeSink(sensor, customerKey).onSessionStart("session-1", meta)

        assertEquals(
            listOf(
                SensorCall(
                    method = "createSession",
                    args = listOf(
                        "session-1",
                        ConvivaContent("BBC One HD", true, 1_800_000L, "hls", "none"),
                        customerKey,
                    ),
                ),
            ),
            sensor.calls,
        )
    }

    @Test
    fun `playback start is reported with variant and bitrate`() {
        val sensor = FakeConvivaSensor()
        ConvivaQoeSink(sensor, customerKey).onPlaybackStart("1080p50", 9_000)
        assertEquals(
            listOf(SensorCall("reportPlaybackStarted", listOf("1080p50", 9_000))),
            sensor.calls,
        )
    }

    @Test
    fun `variant change is reported with variant, bitrate and reason`() {
        val sensor = FakeConvivaSensor()
        ConvivaQoeSink(sensor, customerKey).onVariantChanged("720p25", 3_500, "abr")
        assertEquals(
            listOf(SensorCall("reportVariantChanged", listOf("720p25", 3_500, "abr"))),
            sensor.calls,
        )
    }

    @Test
    fun `buffer level is reported`() {
        val sensor = FakeConvivaSensor()
        ConvivaQoeSink(sensor, customerKey).onBufferLevel(12_000L)
        assertEquals(listOf(SensorCall("reportBufferLevel", listOf(12_000L))), sensor.calls)
    }

    @Test
    fun `rebuffer start and end are reported`() {
        val sensor = FakeConvivaSensor()
        val sink = ConvivaQoeSink(sensor, customerKey)
        sink.onRebufferStart()
        sink.onRebufferEnd(1_800L)
        assertEquals(
            listOf(
                SensorCall("reportRebufferStarted", emptyList()),
                SensorCall("reportRebufferEnded", listOf(1_800L)),
            ),
            sensor.calls,
        )
    }

    @Test
    fun `dropped frames are reported`() {
        val sensor = FakeConvivaSensor()
        ConvivaQoeSink(sensor, customerKey).onDroppedFrames(3L)
        assertEquals(listOf(SensorCall("reportDroppedFrames", listOf(3L))), sensor.calls)
    }

    @Test
    fun `a fatal error is reported as playback failure`() {
        val sensor = FakeConvivaSensor()
        ConvivaQoeSink(sensor, customerKey)
            .onError("ERROR_CODE_DECODER_INIT_FAILED", "decoder", true)

        val call = sensor.calls.single()
        assertEquals("reportPlaybackFailed", call.method)
        val message = call.args[0] as String
        assertTrue("message must name the code: " + message, message.contains("ERROR_CODE_DECODER_INIT_FAILED"))
        assertEquals(
            ConvivaError("ERROR_CODE_DECODER_INIT_FAILED", "decoder", true),
            call.args[1],
        )
    }

    @Test
    fun `a non-fatal error is reported as a recoverable error`() {
        val sensor = FakeConvivaSensor()
        ConvivaQoeSink(sensor, customerKey)
            .onError("ERROR_CODE_IO_UNSPECIFIED", "network", false)
        assertEquals(
            listOf(SensorCall("reportError", listOf("ERROR_CODE_IO_UNSPECIFIED", "network", false))),
            sensor.calls,
        )
    }

    @Test
    fun `seek is reported with from and to`() {
        val sensor = FakeConvivaSensor()
        ConvivaQoeSink(sensor, customerKey).onSeek(0L, 60_000L)
        assertEquals(listOf(SensorCall("reportSeek", listOf(0L, 60_000L))), sensor.calls)
    }

    @Test
    fun `session end is reported as playback ended`() {
        val sensor = FakeConvivaSensor()
        ConvivaQoeSink(sensor, customerKey).onSessionEnd("zap", 42_000L)
        assertEquals(
            listOf(SensorCall("reportPlaybackEnded", listOf("zap", 42_000L))),
            sensor.calls,
        )
    }

    @Test
    fun `a full session produces the exact ordered sensor sequence`() {
        val sensor = FakeConvivaSensor()
        val sink = ConvivaQoeSink(sensor, customerKey)
        sink.onSessionStart("session-1", meta)
        sink.onPlaybackStart("1080p50", 9_000)
        sink.onVariantChanged("720p25", 3_500, "thermal")
        sink.onBufferLevel(12_000L)
        sink.onRebufferStart()
        sink.onRebufferEnd(1_800L)
        sink.onDroppedFrames(3L)
        sink.onSeek(0L, 60_000L)
        sink.onError("ERROR_CODE_DECODER_INIT_FAILED", "decoder", true)
        sink.onSessionEnd("error", 42_000L)

        assertEquals(
            listOf(
                "createSession",
                "reportPlaybackStarted",
                "reportVariantChanged",
                "reportBufferLevel",
                "reportRebufferStarted",
                "reportRebufferEnded",
                "reportDroppedFrames",
                "reportSeek",
                "reportPlaybackFailed",
                "reportPlaybackEnded",
            ),
            sensor.calls.map { call -> call.method },
        )
    }

    @Test
    fun `URLs with credentials are redacted before the sensor sees them`() {
        val sensor = FakeConvivaSensor()
        val sink = ConvivaQoeSink(sensor, customerKey)

        sink.onSessionStart(
            "http://alice:s3cret@10.0.0.5/session",
            ContentMeta(
                assetName = "http://alice:s3cret@10.0.0.5:8080/live/bbc.ts",
                isLive = true,
                durationMs = 0L,
                streamType = "hls",
                drmType = "none",
            ),
        )
        sink.onVariantChanged("http://bob:hunter2@host/reason", 6_000, "http://carol:pw@host/why")
        sink.onSessionEnd("http://dave:pw@host/stop", 1_000L)

        val rendered = sensor.calls.toString()
        assertFalse("credentials leaked: " + rendered, rendered.contains("alice"))
        assertFalse(rendered.contains("s3cret"))
        assertFalse(rendered.contains("hunter2"))
        assertFalse(rendered.contains("carol"))
        assertFalse(rendered.contains("http://"))

        val created = sensor.calls.first().args[1] as ConvivaContent
        assertEquals("bbc.ts", created.assetName)
        assertEquals(
            "session",
            sensor.calls.first().args[0],
        )
    }

    @Test
    fun `a throwing sensor never propagates and is counted`() {
        val sensor = FakeConvivaSensor(failOn = setOf("reportBufferLevel"))
        val sink = ConvivaQoeSink(sensor, customerKey)

        sink.onBufferLevel(1_000L)
        assertEquals(1L, sink.failureCount)

        // The pipeline keeps working after the failure.
        sink.onDroppedFrames(2L)
        assertEquals(1L, sink.failureCount)
        assertEquals(
            listOf(SensorCall("reportDroppedFrames", listOf(2L))),
            sensor.calls,
        )
    }

    @Test
    fun `close releases the sensor exactly once`() {
        val sensor = FakeConvivaSensor()
        val sink = ConvivaQoeSink(sensor, customerKey)
        sink.close()
        sink.close()
        assertEquals(
            listOf(SensorCall("release", emptyList())),
            sensor.calls,
        )
    }
}
