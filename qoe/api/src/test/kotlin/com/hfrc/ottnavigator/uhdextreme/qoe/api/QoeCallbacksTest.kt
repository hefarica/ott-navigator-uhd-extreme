package com.hfrc.ottnavigator.uhdextreme.qoe.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One test per [QoeSink] callback: each [QoeEvent] reaches its callback exactly once and is
 * recorded as exactly that event by the [FakeSink].
 */
class QoeCallbacksTest {

    private val meta = ContentMeta("BBC One HD", true, 0L, "hls", "none")

    private fun dispatchOne(event: QoeEvent) {
        val sink = FakeSink()
        QoeDispatcher(QoeSinkRegistry.of(sink)).use { dispatcher ->
            dispatcher.dispatch(event)
            assertTrue("callback for " + event::class.simpleName + " was not delivered", sink.awaitCount(1))
            assertEquals(listOf(event), sink.events)
        }
    }

    @Test
    fun `onSessionStart carries the session id and the content metadata`() {
        dispatchOne(QoeEvent.SessionStart("session-42", meta))
    }

    @Test
    fun `onPlaybackStart carries the variant and the bitrate`() {
        dispatchOne(QoeEvent.PlaybackStart("1080p50", 9_000))
    }

    @Test
    fun `onVariantChanged carries the variant, bitrate and reason`() {
        dispatchOne(QoeEvent.VariantChanged("720p25", 3_500, "thermal"))
    }

    @Test
    fun `onBufferLevel carries the buffer level in milliseconds`() {
        dispatchOne(QoeEvent.BufferLevel(12_000L))
    }

    @Test
    fun `onRebufferStart has no payload`() {
        dispatchOne(QoeEvent.RebufferStart)
    }

    @Test
    fun `onRebufferEnd carries the rebuffer duration`() {
        dispatchOne(QoeEvent.RebufferEnd(1_800L))
    }

    @Test
    fun `onDroppedFrames carries the dropped frame count`() {
        dispatchOne(QoeEvent.DroppedFrames(3L))
    }

    @Test
    fun `onError carries code, category and the fatal flag`() {
        dispatchOne(QoeEvent.Error("ERROR_CODE_DECODER_INIT_FAILED", "decoder", true))
    }

    @Test
    fun `onSeek carries from and to`() {
        dispatchOne(QoeEvent.Seek(0L, 60_000L))
    }

    @Test
    fun `onSessionEnd carries the reason and the watched time`() {
        dispatchOne(QoeEvent.SessionEnd("zap", 42_000L))
    }

    @Test
    fun `the NoopSink fallback accepts every callback`() {
        QoeDispatcher(QoeSinkRegistry.empty()).use { dispatcher ->
            val events = listOf(
                QoeEvent.SessionStart("session-1", meta),
                QoeEvent.PlaybackStart("1080p", 6_000),
                QoeEvent.VariantChanged("720p", 3_500, "abr"),
                QoeEvent.BufferLevel(1_000L),
                QoeEvent.RebufferStart,
                QoeEvent.RebufferEnd(500L),
                QoeEvent.DroppedFrames(1L),
                QoeEvent.Error("code", "category", false),
                QoeEvent.Seek(1L, 2L),
                QoeEvent.SessionEnd("stop", 1_000L),
            )
            events.forEach(dispatcher::dispatch)
            assertTrue(awaitUntil(5_000L) { dispatcher.stats.emitted == events.size.toLong() })
            assertEquals(0L, dispatcher.stats.timeouts)
            assertEquals(0L, dispatcher.stats.failures)
            assertFalse(dispatcher.stats.dropped > 0L)
        }
    }
}
