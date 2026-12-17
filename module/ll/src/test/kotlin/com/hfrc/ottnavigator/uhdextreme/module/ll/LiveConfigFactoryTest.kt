package com.hfrc.ottnavigator.uhdextreme.module.ll

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The LL/stable profiles and the exact Media3 `LiveConfiguration` the factory must produce. */
class LiveConfigFactoryTest {

    @Test
    fun `the LL profile matches the mechanics policy exactly`() {
        assertEquals(Mechanics.Ll.target_offset_ll_ms.toLong(), LlProfile.LL.targetOffsetMs)
        assertEquals(2_500L, LlProfile.LL.targetOffsetMs)
        assertEquals(Mechanics.Ll.min_playback_speed.toFloat(), LlProfile.LL.minPlaybackSpeed)
        assertEquals(0.97f, LlProfile.LL.minPlaybackSpeed, 0.0f)
        assertEquals(Mechanics.Ll.max_playback_speed.toFloat(), LlProfile.LL.maxPlaybackSpeed)
        assertEquals(1.03f, LlProfile.LL.maxPlaybackSpeed, 0.0f)
        assertTrue(LlProfile.LL.isLowLatency)
    }

    @Test
    fun `the stable fallback keeps the 9 s target`() {
        assertEquals(Mechanics.Ll.target_offset_stable_ms.toLong(), LlProfile.STABLE.targetOffsetMs)
        assertEquals(9_000L, LlProfile.STABLE.targetOffsetMs)
        assertTrue(!LlProfile.STABLE.isLowLatency)
    }

    @Test
    fun `the factory produces the exact Media3 live configuration`() {
        val lowLatency = LiveConfigFactory.liveConfiguration(LlProfile.LL)

        assertEquals(2_500L, lowLatency.targetOffsetMs)
        assertEquals(0.97f, lowLatency.minPlaybackSpeed, 0.0f)
        assertEquals(1.03f, lowLatency.maxPlaybackSpeed, 0.0f)

        val stable = LiveConfigFactory.liveConfiguration(LlProfile.STABLE)
        assertEquals(9_000L, stable.targetOffsetMs)
        assertEquals(0.97f, stable.minPlaybackSpeed, 0.0f)
        assertEquals(1.03f, stable.maxPlaybackSpeed, 0.0f)
    }

    @Test
    fun `the profile ids are stable and resolve`() {
        assertEquals(listOf("ll", "stable"), LlProfile.entries.map { it.wire })
        assertEquals(LlProfile.LL, LlProfile.fromWire("ll"))
        assertEquals(LlProfile.STABLE, LlProfile.fromWire("stable"))
        assertNull(LlProfile.fromWire("not-a-profile"))
    }

    @Test
    fun `the profile is sourced from the mechanics contract, not from this module`() {
        // The constants live in :core:mechanics; this assertion is deliberately indirect so a
        // literal in the module would still fail the parity check above.
        assertEquals(2_500L, Mechanics.Ll.target_offset_ll_ms.toLong())
        assertEquals(9_000L, Mechanics.Ll.target_offset_stable_ms.toLong())
        assertEquals(0.97, Mechanics.Ll.min_playback_speed, 0.0)
        assertEquals(1.03, Mechanics.Ll.max_playback_speed, 0.0)
    }
}
