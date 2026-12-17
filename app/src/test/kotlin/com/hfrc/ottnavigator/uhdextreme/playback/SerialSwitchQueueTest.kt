package com.hfrc.ottnavigator.uhdextreme.playback

import java.util.ArrayDeque
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SerialSwitchQueueTest {

    @Test
    fun `twenty rapid changes execute one at a time and the latest pending wins`() {
        val tasks = ArrayDeque<Runnable>()
        val queue = SerialSwitchQueue { runnable -> tasks.addLast(runnable) }
        val applied = mutableListOf<String>()
        var live = 0
        var maxLive = 0
        for (index in 0 until 20) {
            queue.submit("switch-" + index) {
                live++
                maxLive = maxOf(maxLive, live)
                applied += "switch-" + index
                Thread.sleep(1L)
                live--
            }
        }
        // First request was queued; the other 19 coalesced into one pending latest request.
        assertEquals(1, tasks.size)
        while (tasks.isNotEmpty()) tasks.removeFirst().run()
        assertEquals("no overlapping switch actions", 1, maxLive)
        assertEquals(listOf("switch-0", "switch-19"), applied)
        assertEquals("switch-19", queue.lastApplied())
        assertEquals("switch-19", queue.lastSubmitted())
        assertEquals(2, queue.executed())
        assertTrue(!queue.isBusy())
    }

    @Test
    fun `synchronous executor runs every change in order without overlap`() {
        val queue = SerialSwitchQueue()
        val applied = mutableListOf<Int>()
        var live = 0
        var maxLive = 0
        for (index in 0 until 20) {
            queue.submit("q-" + index) {
                live++
                maxLive = maxOf(maxLive, live)
                applied += index
                live--
            }
        }
        assertEquals((0 until 20).toList(), applied)
        assertEquals(1, maxLive)
        assertEquals(20, queue.executed())
        assertEquals("q-19", queue.lastApplied())
        assertTrue(!queue.isBusy())
    }
}
