package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Assert.*
import org.junit.Test

class LiveResumeTest {
    @Test fun replayBothXiaomiCutsAndFutureProfiles() {
        val r = LiveReserve(60000,3000,2000000)
        for (resume in listOf(1200,2000,3000,4200,6000)) {
            val start = minOf(resume,1500)
            r.configure(start,resume,30000)
            for (rebuffer in listOf(true,false)) {
                r.reset(true)
                for (ms in listOf(0L,187L,350L,465L,491L,resume-1L))
                    assertFalse(r.ready(ms,rebuffer,0))
                assertTrue(r.ready(resume.toLong(),rebuffer,0))
                assertEquals(resume.toLong(),r.lastReturnMinimumMs)
                assertFalse(r.lastReturnAtCap)
            }
            r.reset(false)
            assertFalse(r.ready(start-1L,false,0))
            assertTrue(r.ready(start.toLong(),false,0))
            assertEquals(-1L,r.lastReturnBufferMs)
        }
    }

    @Test fun capIsExplicitAndNeverStartsAnEmptyStream() {
        val r=LiveReserve(30000,1500,8192)
        r.configure(1500,3000,24000)
        r.reset(true)
        assertFalse(r.ready(465,false,8192))
        assertFalse(r.load(1200,8192))
        assertFalse(r.ready(0,false,8192))
        assertTrue(r.ready(1200,false,8192))
        assertTrue(r.lastReturnAtCap)
        assertEquals(3000L,r.lastReturnMinimumMs)
        assertEquals(1200L,r.lastReturnBufferMs)
    }

    @Test fun zappingAndChangesUseTheLatestProfileOnly() {
        val r=LiveReserve(60000,1500,8192)
        r.reset(true)
        r.configure(1500,3000,30000)
        assertFalse(r.ready(491,false,256))
        r.configure(2000,4500,30000)
        assertFalse(r.ready(3000,false,256))
        assertTrue(r.ready(4500,false,256))
        r.reset(false)
        r.configure(1000,1900,8000)
        assertTrue(r.ready(1000,false,256))
    }
}
