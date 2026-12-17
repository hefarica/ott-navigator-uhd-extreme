package com.hfrc.ottnavigator.uhdextreme.playback

import java.util.ArrayDeque
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ZapQueueTest {
    @Test fun newestChannelAndLatestQualitySurviveMixedBurst() {
        val jobs = ArrayDeque<Runnable>()
        val queue = SerialSwitchQueue { jobs.addLast(it) }
        var generation = 0L
        val applied = mutableListOf<String>()
        repeat(100) {
            val current = ++generation
            queue.submit("play:url@$current") {
                if (generation == current) applied.add("channel$current")
            }
            queue.submit("quality@$it") { applied.add("quality$it") }
        }
        while (jobs.isNotEmpty()) jobs.removeFirst().run()
        assertEquals(listOf("channel100", "quality99"),applied)
        assertFalse(queue.isBusy())
    }
    @Test fun stopInvalidatesUnopenedRequests() {
        val jobs = ArrayDeque<Runnable>()
        val queue = SerialSwitchQueue { jobs.addLast(it) }
        var generation = 0L
        var opens = 0
        repeat(20) {
            val token = ++generation
            queue.submit("play:url@$token") { if (token == generation) opens++ }
        }
        generation++
        while(jobs.isNotEmpty()) jobs.removeFirst().run()
        assertEquals(0,opens)
        assertFalse(queue.isBusy())
    }
    @Test fun reentrantQualityCannotSuppressNewerChannel() {
        val jobs = ArrayDeque<Runnable>()
        val queue = SerialSwitchQueue { jobs.addLast(it) }
        val applied = mutableListOf<String>()
        queue.submit("play:url@0") {
            applied.add("initial")
            queue.submit("play:url@1") { applied.add("obsolete") }
            queue.submit("play:url@2") { applied.add("current") }
            queue.submit("quality@3") { applied.add("quality") }
        }
        while(jobs.isNotEmpty()) jobs.removeFirst().run()
        assertEquals(listOf("initial","current","quality"),applied)
        assertFalse(queue.isBusy())
    }
}
