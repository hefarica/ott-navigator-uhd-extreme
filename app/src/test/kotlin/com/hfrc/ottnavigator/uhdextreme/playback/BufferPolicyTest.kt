package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BufferPolicyTest {
    @Test fun preserveTheTwoCompleteNumericPairsFromTheOriginalFragment() {
        val truncated = """{"thresholds": [{"below_pct": 50, "action": "AGGRESSIVE", "prefetch_multiplier": 1.5, "parallel_multiplier": 1.5}, {"below_pct": 40, "action": "VERY_AGGRESSIVE", "prefetch_multiplier": 2, "parallel_mu..."""
        val pairs = BufferPolicy.levels(truncated)
        assertEquals(listOf(50 to 1.5f,40 to 2f),pairs)
        val b = BufferPolicy(24000,1500,3000,thresholds = pairs)
        assertEquals(1f,b.pressure(50),0f)
        assertEquals(1.5f,b.pressure(49),0f)
        assertEquals(2f,b.pressure(39),0f)
        assertEquals(1f,b.copy(adaptive=false).pressure(0),0f)
    }

    @Test fun incompleteAndOutOfBoundsPairsAreIgnored() {
        assertTrue(BufferPolicy.levels("""{"below_pct": 101, "prefetch_multiplier": 2}""").isEmpty())
        assertTrue(BufferPolicy.levels("""{"below_pct": 10, "prefetch_multiplier": 5}""").isEmpty())
        assertTrue(BufferPolicy.levels("""{"below_pct": 40, "prefetch_multiplier": 1...""").isEmpty())
    }

    @Test fun existingConstructorsRemainCompatible() {
        val r = LabRule("P1",2160,24000,1500,3000,0.1f,2160)
        assertEquals(24000,r.buffer.targetMs)
        assertEquals(15000,r.buffer.minMs)
        assertEquals(48000,r.buffer.maxMs)
        assertEquals(r.startMs,r.buffer.startupMs)
        assertEquals(r.resumeMs,r.buffer.resumeMs)
    }
}
