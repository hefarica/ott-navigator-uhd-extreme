package com.hfrc.ottnavigator.uhdextreme.compat

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Facts to profile: the codec/HDR/audio resolution, the coherence rule and the conservative
 * fallback for a failed, stale or contradictory probe.
 */
class CapabilityPolicyTest {

    // ------------------------------------------------------------------ DeviceFacts shape

    @Test
    fun `DeviceFacts models codec rows, audio sink, RAM, thermal source and build identity`() {
        val facts = TestFacts.probed2Gb()
        val hevc = facts.decode.codec(VideoMime.HEVC)
        assertNotNull(hevc)
        assertEquals(1920, hevc!!.maxWidth)
        assertEquals(60, hevc.maxFps)
        assertTrue(hevc.hdr10)
        assertEquals(2, hevc.maxSupportedInstances)
        assertEquals(2, facts.decode.reportedInstances)

        assertEquals(setOf(AudioEncoding.AC3, AudioEncoding.E_AC3), facts.audio.usablePassthrough)
        assertEquals(RamClass.TWO_GB, BudgetPolicy.ramClassFor(facts.totalRamMb))
        assertEquals(ThermalSource.PLATFORM_STATUS, facts.thermal.source)
        assertTrue(facts.thermal.statusSupported)
        assertEquals("GenericBox2G", facts.model)
        assertEquals("arm64-v8a", facts.abi)
        assertEquals(Mechanics.Probe.probe_version, facts.probeVersion)
        assertTrue(facts.coherence().coherent)
    }

    @Test
    fun `thermal facts declare whether the platform status or the API 28 proxy was used`() {
        val platform = TestFacts.probed2Gb().thermal
        assertTrue(platform.statusSupported)

        val proxy = TestFacts.fireTv()
        assertFalse(proxy.thermal.statusSupported)
        assertTrue(proxy.inThermalProxyWindow)
        assertEquals(ThermalSource.API28_PROXY, proxy.thermal.source)

        // The proxy window is the contract's, not a guess: 21..28 proxy, 29+ platform status.
        assertTrue(TestFacts.probed2Gb().copy(sdkInt = Mechanics.Thermal.proxy_api_min).inThermalProxyWindow)
        assertTrue(TestFacts.probed2Gb().copy(sdkInt = Mechanics.Thermal.proxy_api_max).inThermalProxyWindow)
        assertFalse(
            TestFacts.probed2Gb().copy(sdkInt = Mechanics.Thermal.proxy_api_max + 1).inThermalProxyWindow,
        )
    }

    @Test
    fun `the supported API range comes from the mechanics contract`() {
        val facts = TestFacts.probed2Gb()
        assertTrue(facts.isSupportedApi)
        assertTrue(facts.copy(sdkInt = Mechanics.Conformance.api_min).isSupportedApi)
        assertTrue(facts.copy(sdkInt = Mechanics.Conformance.api_max).isSupportedApi)
        assertFalse(facts.copy(sdkInt = Mechanics.Conformance.api_min - 1).isSupportedApi)
        assertFalse(facts.copy(sdkInt = Mechanics.Conformance.api_max + 1).isSupportedApi)
    }

    // ------------------------------------------------------------------ HDR gating

    @Test
    fun `HDR and DV are only enabled when a codec row and a wide-colour display prove them`() {
        val fourGb = CompatibilityPolicy.profile(TestFacts.probed4Gb())
        assertTrue(fourGb.coherent)
        assertTrue(fourGb.capabilities.hdr10)
        assertTrue(fourGb.capabilities.dolbyVision)
        assertEquals("DOLBY_VISION", fourGb.capabilities.dynamicRange)

        val sdrOnly = TestFacts.probed4Gb().copy(
            decode = TestFacts.probed4Gb().decode.copy(
                codecs = listOf(
                    VideoCodecFacts(VideoMime.HEVC, 3840, 2160, 60, hdr10 = false, dolbyVision = false),
                ),
            ),
        )
        val sdrProfile = CompatibilityPolicy.profile(sdrOnly)
        assertFalse(sdrProfile.capabilities.hdr10)
        assertFalse(sdrProfile.capabilities.hlg)
        assertFalse(sdrProfile.capabilities.dolbyVision)
        assertEquals(Mechanics.Probe.fallback_dynamic_range, sdrProfile.capabilities.dynamicRange)
        assertTrue(sdrProfile.degradationCodes.contains(DegradationCode.HDR_NOT_PROVEN))
        assertTrue(sdrProfile.degradationCodes.contains(DegradationCode.DOLBY_VISION_NOT_PROVEN))
    }

    @Test
    fun `HLG is gated the same way as HDR10`() {
        val hlgOnly = TestFacts.probed4Gb().copy(
            decode = TestFacts.probed4Gb().decode.copy(
                codecs = listOf(
                    VideoCodecFacts(VideoMime.HEVC, 3840, 2160, 60, hlg = true),
                ),
            ),
        )
        val profile = CompatibilityPolicy.profile(hlgOnly)
        assertTrue(profile.capabilities.hlg)
        assertFalse(profile.capabilities.hdr10)
        assertEquals("HLG", profile.capabilities.dynamicRange)
    }

    // ------------------------------------------------------------------ audio passthrough

    @Test
    fun `passthrough is enabled only when the sink announces it`() {
        val announced = TestFacts.probed2Gb()
        assertEquals(
            setOf(AudioEncoding.AC3, AudioEncoding.E_AC3),
            CompatibilityPolicy.profile(announced).capabilities.audioPassthrough,
        )

        val notAllowed = announced.copy(
            audio = AudioSinkFacts(announced = setOf(AudioEncoding.AC3), passthroughAllowed = false),
        )
        assertTrue(CompatibilityPolicy.profile(notAllowed).capabilities.audioPassthrough.isEmpty())

        val nothingAnnounced = announced.copy(
            audio = AudioSinkFacts(announced = emptySet(), passthroughAllowed = true),
        )
        assertTrue(CompatibilityPolicy.profile(nothingAnnounced).capabilities.audioPassthrough.isEmpty())
    }

    // ------------------------------------------------------------------ measured limits

    @Test
    fun `measured decode limits are carried through unchanged`() {
        val facts = TestFacts.probed2Gb().copy(
            displayWidthPx = 1920,
            displayHeightPx = 1080,
            decode = DecodeFacts(
                hevc = true,
                maxWidth = 1280,
                maxHeight = 720,
                maxFps = 50,
                codecs = listOf(VideoCodecFacts(VideoMime.HEVC, 1280, 720, 50)),
            ),
        )
        val profile = CompatibilityPolicy.profile(facts)
        assertTrue(profile.coherent)
        assertEquals(1280, profile.budget.maxWidth)
        assertEquals(720, profile.budget.maxHeight)
        assertEquals(50, profile.budget.maxFps)
    }

    @Test
    fun `an unmeasured decode limit uses the conservative ceiling and says so`() {
        val facts = TestFacts.probed2Gb().copy(decode = DecodeFacts(hevc = true), displayWidthPx = 1920)
        val profile = CompatibilityPolicy.profile(facts)
        assertEquals(Mechanics.Probe.fallback_max_width_px, profile.budget.maxWidth)
        assertEquals(Mechanics.Probe.fallback_max_height_px, profile.budget.maxHeight)
        assertTrue(profile.degradationCodes.contains(DegradationCode.DECODE_LIMITS_UNKNOWN))
    }

    // ------------------------------------------------------------------ fallback

    @Test
    fun `a probe failure yields 1080p30 SDR with no tunnel and no ML`() {
        val failed = TestFacts.unprobed().copy(
            probeFailures = listOf(ProbeFailure("mediacodec", "MediaCodecList read timed out")),
        )
        val profile = CompatibilityPolicy.profile(failed)
        assertFalse(profile.coherent)
        assertEquals(Mechanics.Probe.fallback_max_width_px, profile.budget.maxWidth)
        assertEquals(Mechanics.Probe.fallback_max_height_px, profile.budget.maxHeight)
        assertEquals(Mechanics.Probe.fallback_max_fps, profile.budget.maxFps)
        assertFalse(profile.budget.allowTunneled)
        assertFalse(profile.ml.upscaling)
        assertEquals(Mechanics.Probe.fallback_dynamic_range, profile.capabilities.dynamicRange)
        assertTrue(profile.degradationCodes.contains(DegradationCode.PROBE_FAILED))
        assertTrue(profile.degradationCodes.contains(DegradationCode.TUNNEL_NOT_PROVEN))
        assertTrue(profile.degradationCodes.contains(DegradationCode.ML_UPSCALING_DISABLED))
        assertTrue(profile.quirks.isEmpty())
        assertTrue(profile.degradations.any { it.detail.contains("MediaCodecList") })
    }

    @Test
    fun `incoherent facts fall back and quote the contradiction`() {
        val contradictory = TestFacts.probed2Gb().copy(
            decode = TestFacts.probed2Gb().decode.copy(maxWidth = 3840),
        )
        assertFalse(contradictory.coherence().coherent)
        val profile = CompatibilityPolicy.profile(contradictory)
        assertFalse(profile.coherent)
        assertTrue(profile.degradationCodes.contains(DegradationCode.FACTS_INCOHERENT))
        assertTrue(profile.degradations.any { it.detail.contains("3840") })
        assertEquals(Mechanics.Probe.fallback_max_width_px, profile.budget.maxWidth)
    }

    @Test
    fun `an HDR claim on a non-wide-colour display is incoherent`() {
        val facts = TestFacts.probed2Gb().copy(wideColorGamut = false)
        assertFalse(facts.coherence().coherent)
        assertTrue(
            facts.coherence().findings.any { it.contains("wide colour") },
        )
        assertFalse(CompatibilityPolicy.profile(facts).coherent)
    }

    @Test
    fun `an unsupported API level falls back with the range quoted`() {
        for (sdk in listOf(Mechanics.Conformance.api_min - 1, Mechanics.Conformance.api_max + 1)) {
            val profile = CompatibilityPolicy.profile(TestFacts.probed2Gb().copy(sdkInt = sdk))
            assertFalse(profile.coherent)
            assertTrue(profile.degradationCodes.contains(DegradationCode.UNSUPPORTED_API))
            assertEquals(Mechanics.Probe.fallback_max_fps, profile.budget.maxFps)
        }
    }

    @Test
    fun `a stale probe version falls back instead of being trusted`() {
        val stale = TestFacts.probed2Gb().copy(probeVersion = Mechanics.Probe.probe_version + 1)
        val profile = CompatibilityPolicy.profile(stale)
        assertFalse(profile.coherent)
        assertTrue(profile.degradationCodes.contains(DegradationCode.PROBE_FAILED))
        assertTrue(profile.degradations.any { it.detail.contains("version") })
        assertEquals(
            Mechanics.Probe.fallback_max_width_px,
            profile.budget.maxWidth,
        )
    }

    @Test
    fun `the conservative profile is 1080p30 SDR tunnel-off and ML-off whatever the facts say`() {
        for (facts in listOf(TestFacts.probed4Gb(), TestFacts.probed6kCapable(), TestFacts.fireTv())) {
            val profile = CompatibilityPolicy.conservativeProfile(facts)
            assertFalse(profile.coherent)
            assertEquals(Mechanics.Probe.fallback_max_width_px, profile.budget.maxWidth)
            assertEquals(Mechanics.Probe.fallback_max_height_px, profile.budget.maxHeight)
            assertEquals(Mechanics.Probe.fallback_max_fps, profile.budget.maxFps)
            assertFalse(profile.budget.allowTunneled)
            assertFalse(profile.ml.upscaling)
            assertFalse(profile.budget.allowSixK)
            assertTrue(profile.quirks.isEmpty())
        }
    }

    @Test
    fun `nothing throws on degenerate facts`() {
        val degenerate = DeviceFacts(
            sdkInt = 30,
            manufacturer = "",
            model = "",
            isTelevision = false,
            totalRamMb = -1,
            decode = DecodeFacts(maxWidth = -1, maxHeight = -1, maxFps = -1, codecs = emptyList()),
        )
        val result = runCatching { CompatibilityPolicy.profile(degenerate) }
        assertTrue("the policy must not throw: " + result.exceptionOrNull(), result.isSuccess)
        val profile = result.getOrThrow()
        assertEquals(Mechanics.Probe.fallback_max_width_px, profile.budget.maxWidth)
        assertFalse(profile.coherent)
    }

    // ------------------------------------------------------------------ degradations

    @Test
    fun `every degradation carries a stable code and a readable sentence`() {
        for (facts in listOf(TestFacts.probed2Gb(), TestFacts.probed4Gb(), TestFacts.unprobed())) {
            val profile = CompatibilityPolicy.profile(facts)
            assertTrue("expected at least one degradation", profile.degradations.isNotEmpty())
            for (degradation in profile.degradations) {
                assertTrue("blank code", degradation.code.isNotBlank())
                assertTrue("blank detail for " + degradation.code, degradation.detail.isNotBlank())
            }
            assertEquals(profile.degraded, profile.degradations.isNotEmpty())
            assertEquals(
                profile.degradations.map { it.code }.toSet(),
                profile.degradationCodes,
            )
        }
    }

    @Test
    fun `a 2 GB profile records the RAM ceiling and the 6K refusal`() {
        val profile = CompatibilityPolicy.profile(TestFacts.probed2Gb())
        assertTrue(profile.coherent)
        assertTrue(profile.degradationCodes.contains(DegradationCode.RAM_CLASS_CEILING))
        assertTrue(profile.degradationCodes.contains(DegradationCode.SIX_K_REFUSED))
        assertFalse(profile.budget.allowSixK)
    }

    @Test
    fun `the profile buffer plan delegates to the budget policy`() {
        val profile = CompatibilityPolicy.profile(TestFacts.probed2Gb())
        val plan = profile.bufferPlan(6_000_000L)
        assertEquals(BudgetPolicy.bufferPlan(profile.budget, 6_000_000L), plan)
        assertEquals(profile.budget.targetBufferBytes, plan.targetBufferBytes)
    }
}
