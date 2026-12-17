package com.hfrc.ottnavigator.uhdextreme.qoe

import com.hfrc.ottnavigator.uhdextreme.qoe.api.ContentMeta
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeDispatcher
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeEvent
import com.hfrc.ottnavigator.uhdextreme.qoe.api.QoeSinkRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Player -> QoE mapping, lifecycle, dedupe, redaction and non-blocking emission, driven by the
 * fake engine over the same [PlayerQoeSignals] surface the Media3 bridge uses.
 */
class QoePlayerObserverTest {

    private val meta = ContentMeta("BBC One HD", true, 0L, "hls", "none")

    private fun newObserver(
        emitter: QoeEventEmitter,
        clock: () -> Long = { 0L },
    ): QoePlayerObserver {
        var counter = 0
        return QoePlayerObserver(
            emitter = emitter,
            sessionIdFactory = { "session-" + (++counter) },
            clockMs = clock,
        )
    }

    @Test
    fun `a full session produces the exact ordered event sequence`() {
        val emitter = FakeQoeEmitter()
        var now = 1_000L
        val observer = newObserver(emitter) { now }
        val engine = FakePlayerEngine(observer)

        engine.tune("BBC One HD")
        now = 2_000L
        engine.ready("1080p50", 9_000)
        now = 2_500L
        engine.variant("720p25", 3_500, "abr")
        now = 3_000L
        engine.buffer(12_000L)
        now = 3_500L
        engine.rebufferStart()
        now = 4_000L
        engine.rebufferEnd(500L)
        engine.dropped(3L)
        engine.seek(0L, 60_000L)
        engine.fail("ERROR_CODE_IO_UNSPECIFIED", "network", false)
        now = 5_000L
        engine.stop("zap")

        assertEquals(
            listOf(
                QoeEvent.SessionStart("session-1", meta),
                QoeEvent.PlaybackStart("1080p50", 9_000),
                QoeEvent.VariantChanged("720p25", 3_500, "abr"),
                QoeEvent.BufferLevel(12_000L),
                QoeEvent.RebufferStart,
                QoeEvent.RebufferEnd(500L),
                QoeEvent.DroppedFrames(3L),
                QoeEvent.Seek(0L, 60_000L),
                QoeEvent.Error("ERROR_CODE_IO_UNSPECIFIED", "network", false),
                QoeEvent.SessionEnd("zap", 4_000L),
            ),
            emitter.events,
        )
        assertFalse(observer.isSessionActive)
        assertEquals(0L, observer.failureCount)
    }

    @Test
    fun `repeated player notifications are deduped to one event per transition`() {
        val emitter = FakeQoeEmitter()
        var now = 10L
        val observer = newObserver(emitter) { now }
        val engine = FakePlayerEngine(observer)

        engine.tune("BBC One HD")
        engine.ready("1080p50", 9_000)
        engine.ready("1080p50", 9_000) // duplicate first frame
        engine.variant("1080p50", 9_000, "tracks") // same variant as playback start
        engine.variant("720p25", 3_500, "tracks")
        engine.variant("720p25", 3_500, "tracks") // duplicate track notification
        engine.buffer(5_000L)
        engine.buffer(5_000L) // duplicate sample
        engine.buffer(6_000L)
        engine.rebufferStart()
        engine.rebufferStart() // already rebuffering
        now = 20L
        engine.rebufferEnd(400L)
        engine.rebufferEnd(400L) // not rebuffering anymore
        engine.dropped(3L)
        engine.dropped(3L) // no new dropped frames
        engine.dropped(5L) // delta 2
        engine.fail("ERROR_CODE_IO_UNSPECIFIED", "network", false)
        engine.fail("ERROR_CODE_IO_UNSPECIFIED", "network", false) // duplicate error
        engine.fail("ERROR_CODE_DECODER_INIT_FAILED", "decoder", false)
        now = 30L
        engine.stop("stop")
        engine.stop("stop") // duplicate stop

        assertEquals(
            listOf(
                QoeEvent.SessionStart("session-1", meta),
                QoeEvent.PlaybackStart("1080p50", 9_000),
                QoeEvent.VariantChanged("720p25", 3_500, "tracks"),
                QoeEvent.BufferLevel(5_000L),
                QoeEvent.BufferLevel(6_000L),
                QoeEvent.RebufferStart,
                QoeEvent.RebufferEnd(400L),
                QoeEvent.DroppedFrames(3L),
                QoeEvent.DroppedFrames(2L),
                QoeEvent.Error("ERROR_CODE_IO_UNSPECIFIED", "network", false),
                QoeEvent.Error("ERROR_CODE_DECODER_INIT_FAILED", "decoder", false),
                QoeEvent.SessionEnd("stop", 20L),
            ),
            emitter.events,
        )
    }

    @Test
    fun `two consecutive zaps end the previous session and start a new one`() {
        val emitter = FakeQoeEmitter()
        var now = 100L
        val observer = newObserver(emitter) { now }
        val engine = FakePlayerEngine(observer)

        engine.tune("BBC One HD")
        now = 200L
        engine.ready("1080p50", 9_000)
        now = 1_100L
        engine.tune("BBC Two HD") // zap from channel 1 to channel 2
        now = 1_200L
        engine.ready("720p25", 3_500)
        now = 2_100L
        engine.tune("BBC Three HD") // zap from channel 2 to channel 3

        val events = emitter.events
        assertEquals(7, events.size)
        assertEquals(QoeEvent.SessionStart("session-1", meta), events[0])
        assertEquals(QoeEvent.PlaybackStart("1080p50", 9_000), events[1])
        assertEquals(QoeEvent.SessionEnd("zap", 1_000L), events[2])
        assertEquals(
            QoeEvent.SessionStart(
                "session-2",
                ContentMeta("BBC Two HD", true, 0L, "hls", "none"),
            ),
            events[3],
        )
        assertEquals(QoeEvent.PlaybackStart("720p25", 3_500), events[4])
        assertEquals(QoeEvent.SessionEnd("zap", 1_000L), events[5])
        assertEquals(
            QoeEvent.SessionStart(
                "session-3",
                ContentMeta("BBC Three HD", true, 0L, "hls", "none"),
            ),
            events[6],
        )
        assertEquals("session-3", observer.currentSessionId)
    }

    @Test
    fun `a fatal error emits the error then ends the session with reason error`() {
        val emitter = FakeQoeEmitter()
        var now = 0L
        val observer = newObserver(emitter) { now }
        val engine = FakePlayerEngine(observer)

        engine.tune("BBC One HD")
        now = 500L
        engine.ready("1080p50", 9_000)
        now = 2_000L
        engine.fail("ERROR_CODE_DECODER_INIT_FAILED", "decoder", true)
        engine.buffer(1_000L) // session is over: must be ignored
        engine.stop("stop") // duplicate end: must be ignored
        now = 3_000L
        engine.tune("BBC Two HD")

        assertEquals(
            listOf(
                QoeEvent.SessionStart("session-1", meta),
                QoeEvent.PlaybackStart("1080p50", 9_000),
                QoeEvent.Error("ERROR_CODE_DECODER_INIT_FAILED", "decoder", true),
                QoeEvent.SessionEnd("error", 2_000L),
                QoeEvent.SessionStart(
                    "session-2",
                    ContentMeta("BBC Two HD", true, 0L, "hls", "none"),
                ),
            ),
            emitter.events,
        )
    }

    @Test
    fun `force-stop then resume starts a fresh session and duplicate stops are ignored`() {
        val emitter = FakeQoeEmitter()
        var now = 0L
        val observer = newObserver(emitter) { now }
        val engine = FakePlayerEngine(observer)

        engine.tune("BBC One HD")
        now = 400L
        engine.ready("1080p50", 9_000)
        now = 9_000L
        engine.stop("force-stop")
        engine.stop("force-stop") // duplicate
        now = 10_000L
        engine.tune("BBC One HD") // resume after the forced stop
        now = 10_500L
        engine.ready("720p25", 3_500)

        assertEquals(
            listOf(
                QoeEvent.SessionStart("session-1", meta),
                QoeEvent.PlaybackStart("1080p50", 9_000),
                QoeEvent.SessionEnd("force-stop", 9_000L),
                QoeEvent.SessionStart("session-2", meta),
                QoeEvent.PlaybackStart("720p25", 3_500),
            ),
            emitter.events,
        )
    }

    @Test
    fun `URLs with credentials are redacted before emission`() {
        val emitter = FakeQoeEmitter()
        val observer = newObserver(emitter) { 0L }
        val engine = FakePlayerEngine(observer)

        engine.tune("http://alice:s3cret@10.0.0.5:8080/live/bbc.ts")
        engine.ready("http://bob:hunter2@host/variant", 6_000)
        engine.variant("http://carol:pw@host/variant2", 4_000, "http://dave:pw@host/why")
        engine.fail("http://erin:pw@host/error", "http://frank:pw@host/network", false)

        val rendered = emitter.events.toString()
        assertFalse("credentials leaked: " + rendered, rendered.contains("alice"))
        assertFalse(rendered.contains("s3cret"))
        assertFalse(rendered.contains("hunter2"))
        assertFalse(rendered.contains("carol"))
        assertFalse(rendered.contains("http://"))

        val start = emitter.events.first() as QoeEvent.SessionStart
        assertEquals("bbc.ts", start.contentMeta.assetName)
    }

    @Test
    fun `the player path only enqueues and a slow sink adds no latency`() {
        val dispatcher = QoeDispatcher(QoeSinkRegistry.of(SlowQoeSink(2_000L)))
        try {
            val observer = newObserver(QoeDispatcherEmitter(dispatcher))
            val engine = FakePlayerEngine(observer)

            val startedAt = System.nanoTime()
            engine.tune("BBC One HD")
            engine.ready("1080p50", 9_000)
            engine.buffer(12_000L)
            engine.stop("stop")
            val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000L

            assertTrue("player path blocked for " + elapsedMs + " ms", elapsedMs < 500L)
            assertTrue(
                "the dispatcher never received an event",
                awaitUntil(3_000L) { dispatcher.stats.emitted >= 1L },
            )
        } finally {
            dispatcher.close()
        }
    }

    @Test
    fun `a throwing sink never surfaces to the player`() {
        val recording = RecordingQoeSink()
        val dispatcher = QoeDispatcher(QoeSinkRegistry.of(ThrowingQoeSink(), recording))
        try {
            val observer = newObserver(QoeDispatcherEmitter(dispatcher)) { 0L }
            val engine = FakePlayerEngine(observer)

            engine.tune("BBC One HD")
            engine.ready("1080p50", 9_000)
            engine.stop("stop")

            assertTrue("the good sink did not receive all events", recording.awaitCount(3))
            assertEquals(
                listOf(
                    QoeEvent.SessionStart("session-1", meta),
                    QoeEvent.PlaybackStart("1080p50", 9_000),
                    QoeEvent.SessionEnd("stop", 0L),
                ),
                recording.events,
            )
            assertTrue(
                "the broken sink was not counted as a failure",
                awaitUntil(3_000L) { dispatcher.stats.failures >= 1L },
            )
        } finally {
            dispatcher.close()
        }
    }

    @Test
    fun `a broken dispatcher never throws into the player and is counted`() {
        val observer = newObserver(FakeQoeEmitter(failOnEmit = true))
        val engine = FakePlayerEngine(observer)

        engine.tune("BBC One HD")
        engine.ready("1080p50", 9_000)
        engine.stop("stop")

        assertEquals(3L, observer.failureCount)
        assertFalse(observer.isSessionActive)
    }

    @Test
    fun `observer events reach a registered sink through the real dispatcher`() {
        val sink = RecordingQoeSink()
        val runtime = QoeRuntime(QoeDispatcher(QoeSinkRegistry.of(sink)))
        try {
            val observer = runtime.newObserver(
                sessionIdFactory = { "session-1" },
                clockMs = { 0L },
            )
            val engine = FakePlayerEngine(observer)
            engine.tune("BBC One HD")
            engine.ready("1080p50", 9_000)
            engine.stop("stop")

            assertTrue("events did not reach the sink", sink.awaitCount(3))
            assertEquals(
                listOf(
                    QoeEvent.SessionStart("session-1", meta),
                    QoeEvent.PlaybackStart("1080p50", 9_000),
                    QoeEvent.SessionEnd("stop", 0L),
                ),
                sink.events,
            )
        } finally {
            runtime.close()
        }
    }

    @Test
    fun `runtime discovery with no sink module stays a working no-op pipeline`() {
        val runtime = QoeRuntime.create()
        try {
            val observer = runtime.newObserver(
                sessionIdFactory = { "session-1" },
                clockMs = { 0L },
            )
            val engine = FakePlayerEngine(observer)
            engine.tune("BBC One HD")
            engine.ready("1080p50", 9_000)
            engine.stop("stop")
            assertTrue(
                "the NoopSink pipeline did not run",
                awaitUntil(3_000L) { runtime.stats.emitted >= 1L },
            )
            assertEquals(0L, runtime.stats.failures)
        } finally {
            runtime.close()
        }
    }
}
