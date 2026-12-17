package com.hfrc.ottnavigator.uhdextreme.compat

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The settings gate: every capability-dependent setting is supported or disabled with a visible
 * reason, and no unsupported option can come out of the gate switched on.
 */
class SettingsGateTest {

    private fun stateOf(profile: DeviceProfile, id: String): SettingState =
        SettingsGate.states(profile).first { it.id == id }

    private fun enabledIds(profile: DeviceProfile): Set<String> =
        SettingsGate.states(profile).filter { it.enabled }.map { it.id }.toSet()

    private fun disabledIds(profile: DeviceProfile): Set<String> =
        SettingsGate.states(profile).filter { !it.enabled }.map { it.id }.toSet()

    // ------------------------------------------------------------------ shape

    @Test
    fun `every capability-dependent setting is supported or disabled with a reason`() {
        for (facts in listOf(TestFacts.probed2Gb(), TestFacts.probed4Gb(), TestFacts.fireTv(), TestFacts.unprobed())) {
            val profile = CompatibilityPolicy.profile(facts)
            val states = SettingsGate.states(profile)
            assertEquals(SettingsGate.knownIds.size, states.size)
            assertEquals(SettingsGate.knownIds, states.map { it.id })
            for (state in states) {
                if (state.enabled) {
                    assertNull("enabled setting " + state.id + " must not carry a reason", state.reason)
                } else {
                    assertFalse("disabled setting " + state.id + " needs a reason", state.reason.isNullOrBlank())
                }
            }
        }
    }

    @Test
    fun `no unsupported option can be enabled`() {
        val profiles = listOf(
            CompatibilityPolicy.profile(TestFacts.probed2Gb()),
            CompatibilityPolicy.profile(TestFacts.probed4Gb()),
            CompatibilityPolicy.profile(TestFacts.fireTv()),
            CompatibilityPolicy.profile(TestFacts.xiaomi()),
            CompatibilityPolicy.profile(TestFacts.unprobed()),
            CompatibilityPolicy.conservativeProfile(TestFacts.probed6kCapable()),
        )
        for (profile in profiles) {
            val all = SettingsGate.knownIds.toSet()
            val result = SettingsGate.resolve(profile, all)
            val supported = enabledIds(profile)
            assertEquals("the gate must return exactly the supported ids", supported, result.enabled)
            assertEquals(emptySet<String>(), result.ungated)
            assertEquals(all, result.enabled + result.disabled.map { it.id }.toSet())
            for (state in result.disabled) {
                assertTrue(state.reason!!.isNotBlank())
                assertFalse(
                    "refused setting " + state.id + " slipped into the enabled set",
                    state.id in result.enabled,
                )
                // Asking for one refused setting on its own must still refuse it.
                assertTrue(
                    "single request for " + state.id + " was granted",
                    SettingsGate.resolve(profile, setOf(state.id)).enabled.isEmpty(),
                )
            }
        }
    }

    @Test
    fun `unknown ids are reported instead of silently enabled`() {
        val profile = CompatibilityPolicy.profile(TestFacts.probed2Gb())
        val result = SettingsGate.resolve(profile, setOf("not_a_capability_setting"))
        assertTrue(result.enabled.isEmpty())
        assertEquals(setOf("not_a_capability_setting"), result.ungated)
    }

    // ------------------------------------------------------------------ 2 GB gating

    @Test
    fun `a 2 GB profile disables 6K, native 4K and tunnel`() {
        val profile = CompatibilityPolicy.profile(TestFacts.probed2Gb())
        assertFalse(stateOf(profile, SettingsGate.RESOLUTION_6K).enabled)
        assertFalse(stateOf(profile, SettingsGate.RESOLUTION_4K).enabled)
        assertTrue(stateOf(profile, SettingsGate.UPSCALE_TO_4K).enabled)
        assertFalse(stateOf(profile, SettingsGate.TUNNELED_PLAYBACK).enabled)
        assertTrue(
            "the 6K refusal must quote the RAM rule",
            stateOf(profile, SettingsGate.RESOLUTION_6K).reason!!
                .contains(Mechanics.Budget.sixk_min_ram_mb.toString()),
        )
    }

    @Test
    fun `a 4 GB profile enables native 4K and refuses 6K until the decoder declares it`() {
        val fourGb = CompatibilityPolicy.profile(TestFacts.probed4Gb())
        assertTrue(stateOf(fourGb, SettingsGate.RESOLUTION_4K).enabled)
        assertFalse(stateOf(fourGb, SettingsGate.UPSCALE_TO_4K).enabled)
        assertFalse(stateOf(fourGb, SettingsGate.RESOLUTION_6K).enabled)

        val sixK = CompatibilityPolicy.profile(TestFacts.probed6kCapable())
        assertTrue(stateOf(sixK, SettingsGate.RESOLUTION_6K).enabled)
    }

    // ------------------------------------------------------------------ codec and HDR gating

    @Test
    fun `HDR and DV settings follow the resolved capabilities`() {
        val fourGb = CompatibilityPolicy.profile(TestFacts.probed4Gb())
        assertTrue(stateOf(fourGb, SettingsGate.HDR10_OUTPUT).enabled)
        assertTrue(stateOf(fourGb, SettingsGate.DOLBY_VISION_OUTPUT).enabled)
        assertFalse(stateOf(fourGb, SettingsGate.HLG_OUTPUT).enabled)

        val twoGb = CompatibilityPolicy.profile(TestFacts.probed2Gb())
        assertTrue(stateOf(twoGb, SettingsGate.HDR10_OUTPUT).enabled)
        assertFalse(stateOf(twoGb, SettingsGate.DOLBY_VISION_OUTPUT).enabled)
        assertFalse(stateOf(twoGb, SettingsGate.AV1_DECODE).enabled)
        assertTrue(stateOf(twoGb, SettingsGate.HEVC_MAIN10).enabled)
    }

    @Test
    fun `passthrough settings follow the sink announcement`() {
        val announced = CompatibilityPolicy.profile(TestFacts.probed2Gb())
        assertTrue(stateOf(announced, SettingsGate.AUDIO_PASSTHROUGH_AC3).enabled)
        assertTrue(stateOf(announced, SettingsGate.AUDIO_PASSTHROUGH_EAC3).enabled)
        assertFalse(stateOf(announced, SettingsGate.AUDIO_PASSTHROUGH_ATMOS).enabled)

        val notAllowed = TestFacts.probed2Gb().copy(
            audio = AudioSinkFacts(
                announced = setOf(AudioEncoding.AC3, AudioEncoding.E_AC3, AudioEncoding.ATMOS),
                passthroughAllowed = false,
            ),
        )
        val profile = CompatibilityPolicy.profile(notAllowed)
        assertFalse(stateOf(profile, SettingsGate.AUDIO_PASSTHROUGH_AC3).enabled)
        assertFalse(stateOf(profile, SettingsGate.AUDIO_PASSTHROUGH_EAC3).enabled)
        assertFalse(stateOf(profile, SettingsGate.AUDIO_PASSTHROUGH_ATMOS).enabled)
    }

    // ------------------------------------------------------------------ quirk-driven gating

    @Test
    fun `the Fire TV quirk switches its own settings off`() {
        val profile = CompatibilityPolicy.profile(TestFacts.fireTv())
        assertFalse(stateOf(profile, SettingsGate.AV1_DECODE).enabled)
        assertFalse(stateOf(profile, SettingsGate.DOLBY_VISION_OUTPUT).enabled)
        assertFalse(stateOf(profile, SettingsGate.CAST_MEDIA_SESSION).enabled)
        assertFalse(stateOf(profile, SettingsGate.TUNNELED_PLAYBACK).enabled)
    }

    @Test
    fun `the Xiaomi quirk disables the operating rate`() {
        val withQuirk = CompatibilityPolicy.profile(TestFacts.xiaomi())
        assertFalse(stateOf(withQuirk, SettingsGate.OPERATING_RATE).enabled)
        assertTrue(disabledIds(withQuirk).contains(SettingsGate.OPERATING_RATE))

        val withoutQuirk = CompatibilityPolicy.profile(
            TestFacts.xiaomi().copy(thermal = ThermalFacts(source = ThermalSource.NONE)),
        )
        assertTrue(stateOf(withoutQuirk, SettingsGate.OPERATING_RATE).enabled)
    }

    @Test
    fun `the 2 GB quirk leaves CAS and RCAS and removes the x4 chain`() {
        val profile = CompatibilityPolicy.profile(TestFacts.probed2Gb())
        assertFalse(stateOf(profile, SettingsGate.ML_CHAIN_X4).enabled)
        assertFalse(stateOf(profile, SettingsGate.ML_MODEL_REAL_ESRGAN_X4).enabled)
        assertTrue(stateOf(profile, SettingsGate.SHARPEN_CHAIN_CAS).enabled)
        assertTrue(stateOf(profile, SettingsGate.SHARPEN_CHAIN_RCAS).enabled)
        assertTrue(stateOf(profile, SettingsGate.MULTIVIEW).enabled)
        assertTrue(stateOf(profile, SettingsGate.PICTURE_IN_PICTURE).enabled)
    }
}
