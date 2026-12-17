package com.hfrc.ottnavigator.uhdextreme.qoe.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Full-session sequence: one of each event, dispatched through the real dispatcher, asserted
 * exactly (order and payload) by the [FakeSink].
 */
class QoeSessionSequenceTest {

    @Test
    fun `a full session produces the exact ordered FakeSink sequence`() {
        val meta = ContentMeta("BBC One HD", true, 0L, "hls", "none")
        val expected = listOf(
            QoeEvent.SessionStart("session-1", meta),
            QoeEvent.PlaybackStart("1080p50", 9_000),
            QoeEvent.VariantChanged("720p25", 3_500, "thermal"),
            QoeEvent.BufferLevel(12_000L),
            QoeEvent.RebufferStart,
            QoeEvent.RebufferEnd(1_800L),
            QoeEvent.DroppedFrames(3L),
            QoeEvent.Seek(0L, 60_000L),
            QoeEvent.Error("ERROR_CODE_DECODER_INIT_FAILED", "decoder", true),
            QoeEvent.SessionEnd("error", 42_000L),
        )

        val sink = FakeSink()
        QoeDispatcher(QoeSinkRegistry.of(sink)).use { dispatcher ->
            expected.forEach(dispatcher::dispatch)

            assertTrue("the full session was not delivered", sink.awaitEvents(expected))
            assertEquals(expected, sink.events)
            assertEquals(expected.size.toLong(), dispatcher.stats.emitted)
            assertEquals(0L, dispatcher.stats.dropped)
            assertEquals(0L, dispatcher.stats.timeouts)
            assertEquals(0L, dispatcher.stats.failures)
        }
    }
}
