package com.hfrc.ottnavigator.uhdextreme.compat

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Quirk gating and effect: a quirk needs the model identifier AND a probe confirmation, every
 * corridor it opens is corrective, and each one documents itself for `DEVICE_QUIRKS.md`.
 */
class QuirkPolicyTest {

    // ------------------------------------------------------------------ the table

    @Test
    fun `the quirk table is the contract's, with evidence and a test id`() {
        assertEquals(Mechanics.Conformance.quirk_firetv_aftka_id, QuirkPolicy.FIRE_TV.id)
        assertEquals(Mechanics.Conformance.quirk_xiaomi_mitv_id, QuirkPolicy.XIAOMI.id)
        assertEquals(Mechanics.Conformance.quirk_any_2gb_id, QuirkPolicy.ANY_2GB.id)

        assertEquals(
            Mechanics.Conformance.quirk_firetv_aftka_confirms,
            QuirkPolicy.FIRE_TV.confirmationRequirement,
        )
        assertEquals(
            Mechanics.Conformance.quirk_xiaomi_mitv_confirms,
            QuirkPolicy.XIAOMI.confirmationRequirement,
        )
        assertEquals(
            Mechanics.Conformance.quirk_any_2gb_confirms,
            QuirkPolicy.ANY_2GB.confirmationRequirement,
        )

        for (quirk in listOf(QuirkPolicy.FIRE_TV, QuirkPolicy.XIAOMI, QuirkPolicy.ANY_2GB)) {
            assertTrue("blank evidence for " + quirk.id, quirk.evidenceDescription.isNotBlank())
            assertTrue("blank test id for " + quirk.id, quirk.testId.isNotBlank())
        }
        assertTrue(Mechanics.Probe.quirks_require_probe_confirmation)
    }

    @Test
    fun `every applied quirk quotes the two facts that let it in`() {
        for (facts in listOf(TestFacts.fireTv(), TestFacts.xiaomi(), TestFacts.probed2Gb())) {
            val profile = CompatibilityPolicy.profile(facts)
            assertTrue(profile.quirks.isNotEmpty())
            for (applied in profile.quirks) {
                assertTrue(applied.matchEvidence.isNotBlank())
                assertTrue(applied.matchEvidence.contains("matched") || applied.matchEvidence.contains("confirmed"))
                assertTrue(profile.hasQuirk(applied.quirk.id))
            }
        }
    }

    // ------------------------------------------------------------------ Fire TV

    @Test
    fun `the Fire TV quirk needs the no-GMS confirmation and lowers AV1 and DV`() {
        val profile = CompatibilityPolicy.profile(TestFacts.fireTv())
        assertTrue(profile.hasQuirk(Mechanics.Conformance.quirk_firetv_aftka_id))
        assertTrue(profile.capabilities.hevcMain10)
        assertTrue(profile.capabilities.hdr10)
        assertFalse("AV1 is corrected off on Fire TV", profile.capabilities.av1)
        assertFalse("DV is corrected off on Fire TV", profile.capabilities.dolbyVision)
        assertFalse("tunnel stays off on Fire TV", profile.budget.allowTunneled)
        assertTrue("SurfaceView path is required on Fire TV", profile.capabilities.surfaceViewRequired)
        assertFalse("no GMS MediaSession on Fire TV", profile.capabilities.gmsMediaSession)
        assertTrue(Mechanics.Conformance.quirk_firetv_aftka_confirms.contains("gms_available=false"))
    }

    @Test
    fun `the Fire TV quirk stays out when the probe did not confirm the missing GMS`() {
        for (gms in listOf<Boolean?>(null, true)) {
            val facts = TestFacts.fireTv().copy(gmsPresent = gms)
            val profile = CompatibilityPolicy.profile(facts)
            assertFalse(
                "no quirk without the confirmation (gmsPresent=" + gms + ")",
                profile.hasQuirk(Mechanics.Conformance.quirk_firetv_aftka_id),
            )
            assertTrue(profile.capabilities.av1)
            assertTrue(profile.capabilities.dolbyVision)
            assertTrue(profile.budget.allowTunneled)
            assertFalse(profile.capabilities.surfaceViewRequired)
            assertTrue(profile.capabilities.gmsMediaSession)
        }
    }

    @Test
    fun `no Fire TV quirk without the model identifier, even with the confirmation`() {
        val genericNoGms = TestFacts.probed4Gb().copy(gmsPresent = false)
        val profile = CompatibilityPolicy.profile(genericNoGms)
        assertFalse(profile.hasQuirk(Mechanics.Conformance.quirk_firetv_aftka_id))
        assertTrue(profile.capabilities.av1)
        assertTrue(profile.capabilities.gmsMediaSession)
    }

    // ------------------------------------------------------------------ Xiaomi

    @Test
    fun `the Xiaomi quirk needs thermal status and applies the step-down`() {
        val profile = CompatibilityPolicy.profile(TestFacts.xiaomi())
        assertTrue(profile.hasQuirk(Mechanics.Conformance.quirk_xiaomi_mitv_id))
        assertFalse("KEY_OPERATING_RATE must never be set on Xiaomi", profile.capabilities.operatingRateAllowed)
        assertEquals(Mechanics.Decoder.max_instances_quirk_box, profile.capabilities.maxDecoderInstances)
        assertEquals(Mechanics.Thermal.severe_stepdown_seconds, profile.thermal.stepDownSeconds)
        assertEquals(Mechanics.Thermal.severe_stepdown_rungs, profile.thermal.stepDownRungs)
        assertFalse("tunnel stays off on Xiaomi", profile.budget.allowTunneled)
        assertEquals(ThermalStatus.SEVERE, profile.thermal.ceiling)
    }

    @Test
    fun `the Xiaomi quirk stays out when no platform thermal status was read`() {
        val facts = TestFacts.xiaomi().copy(thermal = ThermalFacts(source = ThermalSource.NONE))
        val profile = CompatibilityPolicy.profile(facts)
        assertFalse(profile.hasQuirk(Mechanics.Conformance.quirk_xiaomi_mitv_id))
        assertTrue(profile.capabilities.operatingRateAllowed)
        assertEquals(3, profile.capabilities.maxDecoderInstances)
        assertTrue(profile.budget.allowTunneled)
        assertNull(profile.thermal.stepDownSeconds)
    }

    // ------------------------------------------------------------------ any 2 GB

    @Test
    fun `the 2 GB quirk forbids the x4 chain and real-esrgan-x4`() {
        val profile = CompatibilityPolicy.profile(TestFacts.probed2Gb())
        assertTrue(profile.hasQuirk(Mechanics.Conformance.quirk_any_2gb_id))
        assertFalse(profile.ml.x4Chain)
        assertEquals(
            setOf(QuirkPolicy.SHARPEN_CAS, QuirkPolicy.SHARPEN_RCAS),
            profile.ml.sharpenChains,
        )
        assertEquals(setOf(QuirkPolicy.REAL_ESRGAN_X4), profile.ml.forbiddenModels)
        assertEquals(Mechanics.Decoder.multiview_max_panels_2gb, profile.budget.maxPanels)
        assertFalse(profile.budget.allowSixK)
    }

    @Test
    fun `a 4 GB box keeps the ML x4 chain`() {
        val profile = CompatibilityPolicy.profile(TestFacts.probed4Gb())
        assertFalse(profile.hasQuirk(Mechanics.Conformance.quirk_any_2gb_id))
        assertTrue(profile.ml.upscaling)
        assertTrue(profile.ml.x4Chain)
        assertTrue(profile.ml.forbiddenModels.isEmpty())
        assertEquals(Mechanics.Decoder.multiview_max_panels_default, profile.budget.maxPanels)
    }

    // ------------------------------------------------------------------ corrective, never a ceiling

    @Test
    fun `a quirk never raises or invents a resolution ceiling`() {
        val bigFireTv = TestFacts.fireTv().copy(totalRamMb = 8192)
        val withQuirk = CompatibilityPolicy.profile(bigFireTv)
        val withoutQuirk = CompatibilityPolicy.profile(bigFireTv.copy(gmsPresent = null))
        assertTrue(withQuirk.hasQuirk(Mechanics.Conformance.quirk_firetv_aftka_id))
        assertEquals(withoutQuirk.budget.maxWidth, withQuirk.budget.maxWidth)
        assertEquals(withoutQuirk.budget.maxHeight, withQuirk.budget.maxHeight)
        assertEquals(withoutQuirk.budget.maxFps, withQuirk.budget.maxFps)
        assertEquals(3840, withQuirk.budget.maxWidth)

        val smallFireTv = TestFacts.fireTv().copy(
            totalRamMb = 8192,
            decode = TestFacts.fireTv().decode.copy(
                maxWidth = 1280,
                maxHeight = 720,
                codecs = listOf(VideoCodecFacts(VideoMime.HEVC, 1280, 720, 30, hdr10 = true)),
            ),
            displayWidthPx = 1920,
            displayHeightPx = 1080,
        )
        assertEquals(1280, CompatibilityPolicy.profile(smallFireTv).budget.maxWidth)
    }

    @Test
    fun `quirks only lower, they never lift a capability the probe refused`() {
        // A model match alone must not create AV1 or DV, and no quirk turns a lower probe
        // reading into a higher one.
        val noAv1 = TestFacts.fireTv().copy(
            decode = TestFacts.fireTv().decode.copy(
                av1 = false,
                codecs = listOf(VideoCodecFacts(VideoMime.HEVC, 3840, 2160, 60, hdr10 = true)),
            ),
        )
        val profile = CompatibilityPolicy.profile(noAv1)
        assertFalse(profile.capabilities.av1)
        assertFalse(profile.capabilities.dolbyVision)
        assertTrue(profile.capabilities.hdr10)
        assertTrue(profile.capabilities.hevcMain10)
    }

    @Test
    fun `a failed probe applies no quirk at all`() {
        val failed = TestFacts.fireTv().copy(
            probeFailures = listOf(ProbeFailure("thermal", "no reading")),
        )
        val profile = CompatibilityPolicy.profile(failed)
        assertTrue(profile.quirks.isEmpty())
        assertFalse(profile.capabilities.surfaceViewRequired)
        assertFalse(profile.budget.allowTunneled)
    }

    // ------------------------------------------------------------------ model spelling variants

    /** The separator a vendor build happens to use must not decide whether a quirk applies. */
    private val xiaomiSpellings = listOf(
        "MiTV-AFMU1",
        "MiTV_AFMU1",
        "MiTV AFMU1",
        "mitv-afmu1",
        "  MiTV-AFMU1  ",
        "mitvafmu1",
    )

    private val fireTvSpellings = listOf("AFTKA", "aftka", " Aftka ", "aFtKa")

    @Test
    fun `every vendor spelling of the Mi TV Stick 4K applies the Xiaomi quirk`() {
        for (spelling in xiaomiSpellings) {
            val facts = TestFacts.xiaomi().copy(model = spelling, device = "unknown")
            val profile = CompatibilityPolicy.profile(facts)
            assertTrue(
                "model '" + spelling + "' must match the Xiaomi quirk",
                profile.hasQuirk(Mechanics.Conformance.quirk_xiaomi_mitv_id),
            )
            assertFalse(profile.capabilities.operatingRateAllowed)
            assertEquals(Mechanics.Decoder.max_instances_quirk_box, profile.capabilities.maxDecoderInstances)
            assertEquals(Mechanics.Thermal.severe_stepdown_seconds, profile.thermal.stepDownSeconds)
        }
    }

    @Test
    fun `the device field is normalised the same way as the model field`() {
        for (spelling in xiaomiSpellings) {
            val facts = TestFacts.xiaomi().copy(model = "unknown", device = spelling)
            assertTrue(
                "device '" + spelling + "' must match the Xiaomi quirk",
                CompatibilityPolicy.profile(facts).hasQuirk(Mechanics.Conformance.quirk_xiaomi_mitv_id),
            )
        }
        for (spelling in fireTvSpellings) {
            val facts = TestFacts.fireTv().copy(model = "unknown", device = spelling)
            assertTrue(
                "device '" + spelling + "' must match the Fire TV quirk",
                CompatibilityPolicy.profile(facts).hasQuirk(Mechanics.Conformance.quirk_firetv_aftka_id),
            )
        }
    }

    @Test
    fun `every vendor spelling of AFTKA applies the Fire TV quirk`() {
        for (spelling in fireTvSpellings) {
            val facts = TestFacts.fireTv().copy(model = spelling, device = "unknown")
            val profile = CompatibilityPolicy.profile(facts)
            assertTrue(
                "model '" + spelling + "' must match the Fire TV quirk",
                profile.hasQuirk(Mechanics.Conformance.quirk_firetv_aftka_id),
            )
            assertTrue(profile.capabilities.surfaceViewRequired)
            assertFalse(profile.capabilities.av1)
            assertFalse(profile.budget.allowTunneled)
        }
    }

    @Test
    fun `an equivalent model still needs the probe confirmation`() {
        // Xiaomi spelling, but the platform never reported thermal status.
        val xiaomiWithoutThermal = TestFacts.xiaomi().copy(
            model = "MiTV_AFMU1",
            device = "unknown",
            thermal = ThermalFacts(source = ThermalSource.NONE),
        )
        val xiaomiProfile = CompatibilityPolicy.profile(xiaomiWithoutThermal)
        assertFalse(
            "model match alone must not apply the Xiaomi quirk",
            xiaomiProfile.hasQuirk(Mechanics.Conformance.quirk_xiaomi_mitv_id),
        )
        assertTrue(xiaomiProfile.capabilities.operatingRateAllowed)
        assertTrue(xiaomiProfile.budget.allowTunneled)

        // Fire TV spelling, but the probe did not confirm the missing GMS.
        for (gms in listOf<Boolean?>(null, true)) {
            val fireTvWithoutConfirmation = TestFacts.fireTv().copy(
                model = "aftka",
                device = "unknown",
                gmsPresent = gms,
            )
            val profile = CompatibilityPolicy.profile(fireTvWithoutConfirmation)
            assertFalse(
                "model match alone must not apply the Fire TV quirk (gmsPresent=" + gms + ")",
                profile.hasQuirk(Mechanics.Conformance.quirk_firetv_aftka_id),
            )
            assertTrue(profile.capabilities.av1)
            assertTrue(profile.capabilities.dolbyVision)
        }
    }

    @Test
    fun `an unrelated model gets no quirk even when every confirmation holds`() {
        val facts = TestFacts.probed4Gb().copy(
            manufacturer = "Google",
            model = "Pixel 7",
            device = "panther",
            gmsPresent = false,
            thermal = ThermalFacts(status = ThermalStatus.NONE, source = ThermalSource.PLATFORM_STATUS),
        )
        val profile = CompatibilityPolicy.profile(facts)
        assertTrue("no quirk belongs on a generic phone", profile.quirks.isEmpty())
        assertTrue(profile.capabilities.operatingRateAllowed)
        assertFalse(profile.capabilities.surfaceViewRequired)
    }

    @Test
    fun `a near-miss model string does not match`() {
        val xiaomiNearMiss = TestFacts.xiaomi().copy(model = "MiTV-AFMU1X", device = "unknown")
        assertFalse(
            CompatibilityPolicy.profile(xiaomiNearMiss)
                .hasQuirk(Mechanics.Conformance.quirk_xiaomi_mitv_id),
        )

        val fireTvNearMiss = TestFacts.fireTv().copy(model = "AFTKA1", device = "unknown")
        assertFalse(
            CompatibilityPolicy.profile(fireTvNearMiss)
                .hasQuirk(Mechanics.Conformance.quirk_firetv_aftka_id),
        )
    }

    @Test
    fun `the 2 GB quirk applies whatever the model string is`() {
        val unrelatedPhone = TestFacts.probed2Gb().copy(model = "Pixel 7", device = "panther")
        val phoneProfile = CompatibilityPolicy.profile(unrelatedPhone)
        assertTrue(phoneProfile.hasQuirk(Mechanics.Conformance.quirk_any_2gb_id))
        assertFalse(phoneProfile.hasQuirk(Mechanics.Conformance.quirk_xiaomi_mitv_id))
        assertFalse(phoneProfile.hasQuirk(Mechanics.Conformance.quirk_firetv_aftka_id))
        assertFalse(phoneProfile.ml.x4Chain)

        val xiaomiWithoutConfirmation = TestFacts.xiaomi().copy(
            model = "MiTV_AFMU1",
            device = "unknown",
            thermal = ThermalFacts(source = ThermalSource.NONE),
        )
        val xiaomiProfile = CompatibilityPolicy.profile(xiaomiWithoutConfirmation)
        assertTrue(xiaomiProfile.hasQuirk(Mechanics.Conformance.quirk_any_2gb_id))
        assertFalse(xiaomiProfile.hasQuirk(Mechanics.Conformance.quirk_xiaomi_mitv_id))
    }

    @Test
    fun `normalisation never turns a model match into a ceiling`() {
        for (spelling in fireTvSpellings) {
            val withQuirk = CompatibilityPolicy.profile(
                TestFacts.fireTv().copy(totalRamMb = 8192, model = spelling, device = "unknown"),
            )
            val withoutQuirk = CompatibilityPolicy.profile(
                TestFacts.fireTv().copy(totalRamMb = 8192, model = spelling, device = "unknown", gmsPresent = null),
            )
            assertTrue(withQuirk.hasQuirk(Mechanics.Conformance.quirk_firetv_aftka_id))
            assertEquals(withoutQuirk.budget.maxWidth, withQuirk.budget.maxWidth)
            assertEquals(withoutQuirk.budget.maxHeight, withQuirk.budget.maxHeight)
            assertEquals(withoutQuirk.budget.maxFps, withQuirk.budget.maxFps)
            assertEquals(withoutQuirk.budget.cacheBudgetBytes, withQuirk.budget.cacheBudgetBytes)
        }
    }
}
