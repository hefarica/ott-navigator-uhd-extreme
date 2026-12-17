package com.hfrc.ottnavigator.uhdextreme.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PipPolicyTest {

    @Test
    fun `pip false blocks manual and user-leave even with profile and playback`() {
        val decision = PipPolicy.decide(
            pipSettingEnabled = false,
            profileAllowsPip = true,
            playbackActive = true,
        )
        assertFalse(decision.allowed)
        assertEquals(PipBlockReason.SETTING_OFF, decision.reason)
    }

    @Test
    fun `profile without pip blocks even when the setting is on`() {
        val decision = PipPolicy.decide(
            pipSettingEnabled = true,
            profileAllowsPip = false,
            playbackActive = true,
        )
        assertFalse(decision.allowed)
        assertEquals(PipBlockReason.PROFILE_DISALLOWS, decision.reason)
    }

    @Test
    fun `no active playback blocks pip entry`() {
        val decision = PipPolicy.decide(
            pipSettingEnabled = true,
            profileAllowsPip = true,
            playbackActive = false,
        )
        assertFalse(decision.allowed)
        assertEquals(PipBlockReason.NO_PLAYBACK, decision.reason)
    }

    @Test
    fun `pip is allowed only when all three conditions hold`() {
        val decision = PipPolicy.decide(
            pipSettingEnabled = true,
            profileAllowsPip = true,
            playbackActive = true,
        )
        assertTrue(decision.allowed)
        assertNull(decision.reason)
    }
}
