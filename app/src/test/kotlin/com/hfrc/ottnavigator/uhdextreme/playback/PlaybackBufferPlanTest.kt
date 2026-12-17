package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.TestFacts
import com.hfrc.ottnavigator.uhdextreme.compat.PlaybackBudget
import com.hfrc.ottnavigator.uhdextreme.compat.RamClass
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackBufferPlanTest {

    private val twoGigabyte = PlaybackBudget(
        maxWidth = 1920,
        maxHeight = 1080,
        maxFps = 60,
        allowTunneled = false,
        thermalCeiling = ThermalStatus.SEVERE,
        ramClass = RamClass.TWO_GB,
        cacheBudgetBytes = 32L * 1024L * 1024L,
        targetBufferBytes = 32L * 1024L * 1024L,
        panicBufferSeconds = 15,
        maxPanels = 2,
        allowPip = true,
        allowSixK = false,
    )

    @Test
    fun `two gigabyte plan is explicit and inside the contract bounds`() {
        val plan = PlaybackBufferPlan.forProfile(twoGigabyte, 24_000_000L)
        assertEquals(30_000, plan.minBufferMs)
        assertEquals(30_000, plan.maxBufferMs)
        assertEquals(15_000, plan.bufferForPlaybackMs)
        assertEquals(15_000, plan.bufferForPlaybackAfterRebufferMs)
        assertTrue("targetBufferBytes must be explicit and positive", plan.targetBufferBytes > 0)
        assertNotEquals("Media3 -1 is forbidden", -1, plan.targetBufferBytes)
        assertTrue(plan.maxBufferMs <= 90_000)
        assertTrue(plan.maxBufferMs >= 30_000)
    }

    @Test
    fun `ninety second intent is honoured when the cache and bitrate allow it`() {
        val fourGigabytes = twoGigabyte.copy(
            ramClass = RamClass.FOUR_GB_PLUS,
            cacheBudgetBytes = 64L * 1024L * 1024L,
            targetBufferBytes = 64L * 1024L * 1024L,
        )
        // 64 MiB cache at 4 Mbps is > 90 s, so the mechanics cap (90 s) applies.
        val plan = PlaybackBufferPlan.forProfile(fourGigabytes, 4_000_000L)
        assertEquals(90_000, plan.maxBufferMs)
        assertEquals(30_000, plan.minBufferMs)
        assertEquals(15_000, plan.bufferForPlaybackMs)
        assertTrue(plan.targetBufferBytes > 0)
    }

    @Test
    fun `profile from the real policy stays safe`() {
        val plan = PlaybackBufferPlan.forProfile(
            TestFacts.twoGigabyteProfile().budget,
            24_000_000L,
        )
        assertTrue(plan.targetBufferBytes > 0)
        assertTrue(plan.maxBufferMs in 30_000..90_000)
        assertEquals(plan.bufferForPlaybackMs, plan.bufferForPlaybackAfterRebufferMs)
        assertTrue(plan.bufferForPlaybackMs <= plan.minBufferMs)
    }

    @Test
    fun `persisted buffer seconds 30 60 90 drive maxBufferMs`() {
        for (seconds in listOf(30, 60, 90)) {
            val plan = PlaybackBufferPlan.forProfile(twoGigabyte, 24_000_000L, seconds)
            assertEquals(seconds * 1000, plan.maxBufferMs)
            assertEquals(30_000, plan.minBufferMs)
            assertEquals(15_000, plan.bufferForPlaybackMs)
            assertEquals(15_000, plan.bufferForPlaybackAfterRebufferMs)
            assertTrue("targetBufferBytes must stay positive", plan.targetBufferBytes > 0)
            assertNotEquals("Media3 -1 is forbidden", -1, plan.targetBufferBytes)
        }
    }

    @Test
    fun `missing invalid and out-of-range values use default or clamp`() {
        val defaultPlan = PlaybackBufferPlan.forProfile(twoGigabyte, 24_000_000L)
        assertEquals(
            defaultPlan.maxBufferMs,
            PlaybackBufferPlan.forProfile(twoGigabyte, 24_000_000L, null).maxBufferMs,
        )
        assertEquals(30_000, PlaybackBufferPlan.forProfile(twoGigabyte, 24_000_000L, 10).maxBufferMs)
        assertEquals(90_000, PlaybackBufferPlan.forProfile(twoGigabyte, 24_000_000L, 120).maxBufferMs)

        assertEquals(null, PlaybackBufferPlan.parsePersistedSeconds(null))
        assertEquals(null, PlaybackBufferPlan.parsePersistedSeconds(""))
        assertEquals(null, PlaybackBufferPlan.parsePersistedSeconds("UNKNOWN"))
        assertEquals(null, PlaybackBufferPlan.parsePersistedSeconds("abc"))
        assertEquals(60, PlaybackBufferPlan.parsePersistedSeconds(" 60 "))
    }

    @Test
    fun `requested seconds are honoured on a four gigabyte plan`() {
        val fourGigabytes = twoGigabyte.copy(
            ramClass = RamClass.FOUR_GB_PLUS,
            cacheBudgetBytes = 64L * 1024L * 1024L,
            targetBufferBytes = 64L * 1024L * 1024L,
        )
        val plan = PlaybackBufferPlan.forProfile(fourGigabytes, 4_000_000L, 60)
        assertEquals(60_000, plan.maxBufferMs)
        assertTrue(plan.targetBufferBytes > 0)
    }
}
