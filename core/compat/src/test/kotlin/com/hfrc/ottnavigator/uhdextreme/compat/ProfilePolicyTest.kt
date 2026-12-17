package com.hfrc.ottnavigator.uhdextreme.compat

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Contract tests for the [ProfilePolicy] seam `:app` uses.
 *
 * They pin the laws the compatibility layer must keep: unknowns fall back to the conservative
 * 1080p30 profile (never an invented 6K ceiling), tunneled playback is never defaulted on, and
 * measured limits are carried through unchanged.
 */
class ProfilePolicyTest {

    /** Both target sticks are 2 GB API 28/30 television devices; facts are deliberately partial. */
    private fun twoGbStick() = DeviceFacts(
        sdkInt = 30,
        manufacturer = "Xiaomi",
        model = "MiTV-AFMU1",
        isTelevision = true,
        totalRamMb = 2048,
    )

    @Test
    fun `unknown probe falls back to the conservative profile, never to 6K`() {
        val budget = ProbeDrivenProfilePolicy.budget(twoGbStick())
        assertEquals(Mechanics.Probe.fallback_max_width_px, budget.maxWidth)
        assertEquals(Mechanics.Probe.fallback_max_height_px, budget.maxHeight)
        assertEquals(Mechanics.Probe.fallback_max_fps, budget.maxFps)
        assertFalse(budget.allowSixK)
    }

    @Test
    fun `tunneled playback stays off until the probe proves it`() {
        assertFalse(ProbeDrivenProfilePolicy.budget(TestFacts.probed4Gb()).allowTunneled)

        val probed = TestFacts.probed4Gb().copy(
            decode = TestFacts.probed4Gb().decode.copy(tunneled = true),
        )
        assertTrue(ProbeDrivenProfilePolicy.budget(probed).allowTunneled)
    }

    @Test
    fun `measured decode limits are carried through unchanged`() {
        val facts = TestFacts.probed2Gb().copy(
            decode = DecodeFacts(
                hevc = true,
                maxWidth = 1280,
                maxHeight = 720,
                maxFps = 50,
                codecs = listOf(VideoCodecFacts(VideoMime.HEVC, 1280, 720, 50)),
            ),
        )
        val budget = ProbeDrivenProfilePolicy.budget(facts)
        assertEquals(1280, budget.maxWidth)
        assertEquals(720, budget.maxHeight)
        assertEquals(50, budget.maxFps)
    }

    @Test
    fun `thermal ceiling degrades before the device throttles`() {
        assertEquals(
            ThermalStatus.SEVERE,
            ProbeDrivenProfilePolicy.budget(TestFacts.probed2Gb()).thermalCeiling,
        )
        assertEquals(
            ThermalStatus.SEVERE,
            ConservativeProfilePolicy.budget(TestFacts.probed2Gb()).thermalCeiling,
        )
    }

    @Test
    fun `supported api range comes from the mechanics contract`() {
        assertTrue(twoGbStick().isSupportedApi)
        assertTrue(twoGbStick().copy(sdkInt = Mechanics.Conformance.api_min).isSupportedApi)
        assertTrue(twoGbStick().copy(sdkInt = Mechanics.Conformance.api_max).isSupportedApi)
        assertFalse(twoGbStick().copy(sdkInt = Mechanics.Conformance.api_min - 1).isSupportedApi)
        assertFalse(twoGbStick().copy(sdkInt = Mechanics.Conformance.api_max + 1).isSupportedApi)
    }

    @Test
    fun `the conservative policy ignores the facts and keeps the RAM class`() {
        val budget = ConservativeProfilePolicy.budget(TestFacts.probed4Gb())
        assertEquals(Mechanics.Probe.fallback_max_width_px, budget.maxWidth)
        assertEquals(Mechanics.Probe.fallback_max_height_px, budget.maxHeight)
        assertEquals(Mechanics.Probe.fallback_max_fps, budget.maxFps)
        assertFalse(budget.allowTunneled)
        assertFalse(budget.allowSixK)
        // Even the fallback respects the measured RAM: 4 GB keeps the 64 MiB cache budget.
        assertEquals(RamClass.FOUR_GB_PLUS, budget.ramClass)
        assertEquals(
            Mechanics.Budget.cache_budget_4gb_mb.toLong() * Mechanics.Budget.bytes_per_megabyte,
            budget.cacheBudgetBytes,
        )
    }

    @Test
    fun `both implementations satisfy the policy seam`() {
        val policies: List<ProfilePolicy> = listOf(ProbeDrivenProfilePolicy, ConservativeProfilePolicy)
        for (policy in policies) {
            val budget = policy.budget(TestFacts.probed2Gb())
            assertTrue(budget.maxWidth > 0)
            assertTrue(budget.maxHeight > 0)
            assertTrue(budget.maxFps > 0)
            assertTrue(budget.cacheBudgetBytes > 0)
            assertTrue(budget.targetBufferBytes > 0)
        }
    }
}
