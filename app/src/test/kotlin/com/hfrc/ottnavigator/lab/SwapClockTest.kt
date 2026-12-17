package com.hfrc.ottnavigator.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fallback output clock used when the firmware has no EGL frame timestamps. */
class SwapClockTest {
    private var now = 1_000_000_000L

    @Test
    fun `swap clock matches the scheduled release and reports cadence`() {
        val c = OutputClocks { now }
        c.begin(1L, false)
        c.playing(true)
        val id = c.videoOpen()
        var last = 0L
        for (k in 1..12) {
            now += 100_000_000L
            val pts = k * 100_000L
            val graphNs = now - 5_000_000L
            c.release(id, pts, graphNs)
            c.swapClock(c.token(), graphNs, now)
            last = k.toLong()
        }
        assertTrue(last == 12L)
        val fps = c.presentedFps()
        assertTrue("fps=$fps", fps in 9.0f..11.0f)
    }

    @Test
    fun `unknown frame is counted as missing, never paired`() {
        val c = OutputClocks { now }
        c.begin(1L, false)
        c.playing(true)
        val id = c.videoOpen()
        now += 100_000_000L
        c.release(id, 5L, now)
        c.swapClock(c.token(), now + 1_000_000L, now)
        assertEquals(0f, c.presentedFps())
    }
}
