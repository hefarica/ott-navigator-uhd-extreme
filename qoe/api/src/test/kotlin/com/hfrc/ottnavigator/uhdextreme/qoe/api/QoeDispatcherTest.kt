package com.hfrc.ottnavigator.uhdextreme.qoe.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Dispatcher contract: non-blocking enqueue, FIFO ordering, drop-oldest on the 256-slot queue,
 * the 250 ms per-sink deadline, per-sink failure isolation and the counters.
 */
class QoeDispatcherTest {

    private val meta = ContentMeta("BBC One HD", true, 0L, "hls", "none")

    @Test
    fun `events are delivered in order under normal load`() {
        val sink = FakeSink()
        QoeDispatcher(QoeSinkRegistry.of(sink)).use { dispatcher ->
            val expected = (1..200).map { QoeEvent.BufferLevel(it.toLong()) }
            expected.forEach(dispatcher::dispatch)

            assertTrue("timed out waiting for 200 events", sink.awaitCount(200))
            assertEquals(expected, sink.events)
            assertEquals(200L, dispatcher.stats.emitted)
            assertEquals(0L, dispatcher.stats.dropped)
            assertEquals(0L, dispatcher.stats.timeouts)
            assertEquals(0L, dispatcher.stats.failures)
        }
    }

    @Test
    fun `the producing thread never blocks beyond enqueue`() {
        val slow = SlowSink(2_000L)
        QoeDispatcher(QoeSinkRegistry.of(slow)).use { dispatcher ->
            val start = System.nanoTime()
            var maxSingleNanos = 0L
            repeat(300) { index ->
                val singleStart = System.nanoTime()
                dispatcher.dispatch(QoeEvent.BufferLevel(index.toLong()))
                maxSingleNanos = maxOf(maxSingleNanos, System.nanoTime() - singleStart)
            }
            val elapsedMs = (System.nanoTime() - start) / 1_000_000L

            assertTrue(
                "a single dispatch took " + (maxSingleNanos / 1_000_000L) + " ms",
                maxSingleNanos < 100_000_000L,
            )
            assertTrue("300 dispatches took " + elapsedMs + " ms", elapsedMs < 1_000L)
            // The consumer is at most 250 ms per event, so a 300-event flood must overflow.
            assertTrue(
                "expected dropped > 0 under the flood",
                awaitUntil(3_000L) { dispatcher.stats.dropped > 0L },
            )
        }
    }

    @Test
    fun `a slow sink is timed out and does not stop the next sink`() {
        val slow = SlowSink(2_000L)
        val fast = FakeSink()

        QoeDispatcher(QoeSinkRegistry.of(slow, fast)).use { dispatcher ->
            val start = System.nanoTime()
            dispatcher.dispatch(QoeEvent.SessionStart("session-1", meta))

            assertTrue(
                "expected a timeout for the slow sink",
                awaitUntil(3_000L) { dispatcher.stats.timeouts >= 1L },
            )
            assertTrue("the fast sink must still receive the event", fast.awaitCount(1))
            val elapsedMs = (System.nanoTime() - start) / 1_000_000L
            assertTrue("elapsed " + elapsedMs + " ms; the 250 ms deadline was not enforced", elapsedMs < 1_500L)
            assertEquals(listOf<QoeEvent>(QoeEvent.SessionStart("session-1", meta)), fast.events)
        }
    }

    @Test
    fun `a broken sink cannot prevent another sink from receiving the event`() {
        val broken = ThrowingSink()
        val good = FakeSink()

        QoeDispatcher(QoeSinkRegistry.of(broken, good)).use { dispatcher ->
            dispatcher.dispatch(QoeEvent.BufferLevel(1_000L))

            assertTrue("the good sink must receive the event", good.awaitCount(1))
            assertTrue(
                "expected the broken sink to be counted as a failure",
                awaitUntil(3_000L) { dispatcher.stats.failures >= 1L },
            )
            assertEquals(listOf<QoeEvent>(QoeEvent.BufferLevel(1_000L)), good.events)
        }
    }

    @Test
    fun `drop-oldest keeps the newest 256 events and drops the oldest`() {
        val blocking = BlockingSink()

        // The long deadline is internal test-only: it holds the single consumer still so the
        // queue state is deterministic while the test floods it.
        QoeDispatcher(
            QoeSinkRegistry.of(blocking),
            QOE_QUEUE_CAPACITY,
            5_000L,
        ).use { dispatcher ->
            dispatcher.dispatch(QoeEvent.SessionStart("session-1", meta))
            assertTrue("the consumer must be blocked on the first event", blocking.awaitEntered())

            // 1 event is being consumed, 256 fit in the queue, so 43 of the 300 look oldest.
            for (index in 1..299) {
                dispatcher.dispatch(QoeEvent.BufferLevel(index.toLong()))
            }

            assertEquals("drop-oldest must drop exactly the 43 oldest", 43L, dispatcher.stats.dropped)
            assertEquals("only the first event was consumed", 1L, dispatcher.stats.emitted)

            blocking.release()
            assertTrue("the remaining 256 events must reach the sink", blocking.awaitCount(257))

            val delivered = blocking.events
            assertEquals(257, delivered.size)
            assertEquals(QoeEvent.SessionStart("session-1", meta), delivered.first())
            assertEquals("the oldest queued event (1..43) must be the dropped one", QoeEvent.BufferLevel(44L), delivered[1])
            assertEquals(QoeEvent.BufferLevel(299L), delivered.last())
            assertEquals(257L, dispatcher.stats.emitted)
        }
    }

    @Test
    fun `exactly one dispatcher consumer thread runs and it is a daemon`() {
        val before = Thread.getAllStackTraces().keys.count { it.name == "qoe-dispatcher" }

        val dispatcher = QoeDispatcher(QoeSinkRegistry.of(FakeSink()))
        try {
            val threads = Thread.getAllStackTraces().keys.filter { it.name == "qoe-dispatcher" }
            assertEquals(before + 1, threads.size)
            assertTrue(threads.all { it.isDaemon })
        } finally {
            dispatcher.close()
        }
    }
}
