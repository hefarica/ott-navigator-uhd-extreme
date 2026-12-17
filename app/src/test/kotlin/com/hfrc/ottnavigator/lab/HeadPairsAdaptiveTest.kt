package com.hfrc.ottnavigator.lab

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The window must cover a slow (GPU-limited) presentation cadence, not only 60 fps. */
class HeadPairsAdaptiveTest {

    @Test
    fun `window is widened to 400 ms`() {
        assertEquals(400_000_000L, HeadPairs.MAX_AGE)
    }

    @Test
    fun `frame 300 ms old still pairs with the interpolated audio head`() {
        var pairs = 0
        val p = HeadPairs { _, _, _, _, _ -> pairs++ }
        for (k in 1..5) p.head(k * 100_000_000L, k * 100_000L)
        p.frame(500_000_000L, 500_000L, 4, 800_000_000L)
        assertEquals(1, pairs)
        assertEquals(0, p.rejected)
    }

    @Test
    fun `frame older than the window is rejected`() {
        var pairs = 0
        val p = HeadPairs { _, _, _, _, _ -> pairs++ }
        for (k in 1..5) p.head(k * 100_000_000L, k * 100_000L)
        p.frame(0L, 0L, 4, 500_000_000L)
        assertEquals(0, pairs)
        assertTrue(p.rejected > 0)
    }
}
