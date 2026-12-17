package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.TestFacts
import com.hfrc.ottnavigator.uhdextreme.compat.CompatibilityPolicy
import com.hfrc.ottnavigator.uhdextreme.compat.DeviceFacts
import com.hfrc.ottnavigator.uhdextreme.compat.DecodeFacts
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalFacts
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalSource
import com.hfrc.ottnavigator.uhdextreme.compat.ThermalStatus
import com.hfrc.ottnavigator.uhdextreme.compat.VideoCodecFacts
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderChainSelector
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderPassKind
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderProfileId
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderChains
import com.hfrc.ottnavigator.uhdextreme.player.ShaderChain as PlayerShaderChain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The probe-derived chain selection: 2 GB always gets the 1080p CAS/RCAS chain, the 6K chain is
 * never selected, and a non-coherent profile holds native.
 */
class ShaderChainSelectorTest {

    private fun facts(totalRamMb: Int, height: Int): DeviceFacts {
        val width = height * 16 / 9
        return DeviceFacts(
            sdkInt = 30,
            manufacturer = "Test",
            model = "test-box",
            isTelevision = true,
            totalRamMb = totalRamMb,
            availableRamMb = totalRamMb / 2,
            decode = DecodeFacts(
                hevc = true,
                maxWidth = width,
                maxHeight = height,
                maxFps = 60,
                codecs = listOf(
                    VideoCodecFacts(
                        mime = "video/hevc",
                        maxWidth = width,
                        maxHeight = height,
                        maxFps = 60,
                        maxSupportedInstances = 1,
                    ),
                ),
            ),
            thermal = ThermalFacts(status = ThermalStatus.NONE, source = ThermalSource.PLATFORM_STATUS),
            memoryClassMb = 192,
            displayWidthPx = width,
            displayHeightPx = height,
            wideColorGamut = true,
            device = "test",
            abi = "arm64-v8a",
        )
    }

    private fun profile(totalRamMb: Int, height: Int) =
        CompatibilityPolicy.profile(facts(totalRamMb, height))

    @Test
    fun `2 GB always selects the 1080p chain and never the x4 ML chain`() {
        val selection = ShaderChainSelector.select(profile(totalRamMb = 1997, height = 1080))

        assertTrue(selection.enabled)
        assertEquals(ShaderProfileId.TIER_1080P, selection.tier)
        assertEquals(
            listOf(ShaderPassKind.SR_UPSCALE, ShaderPassKind.SHARPEN_CAS, ShaderPassKind.SHARPEN_RCAS),
            selection.chain!!.passes.map { it.kind },
        )
        assertTrue(selection.reason.contains("2 GB"))
    }

    @Test
    fun `the Xiaomi profile stays on 1080p even when a decoder advertises 4K`() {
        val selection = ShaderChainSelector.select(TestFacts.xiaomiProfile())

        assertEquals(ShaderProfileId.TIER_1080P, selection.tier)
        assertEquals(
            listOf(ShaderPassKind.SR_UPSCALE, ShaderPassKind.SHARPEN_CAS, ShaderPassKind.SHARPEN_RCAS),
            selection.chain!!.passes.map { it.kind },
        )
    }

    @Test
    fun `4 GB tiers follow the resolved budget height`() {
        assertEquals(ShaderProfileId.TIER_1080P, ShaderChainSelector.select(profile(4096, 1080)).tier)
        assertEquals(ShaderProfileId.TIER_1440P, ShaderChainSelector.select(profile(4096, 1440)).tier)
        assertEquals(ShaderProfileId.TIER_2160P, ShaderChainSelector.select(profile(4096, 2160)).tier)
    }

    @Test
    fun `the 6K chain is never selected even on a big budget`() {
        val selection = ShaderChainSelector.select(profile(8192, 4320))

        assertNotNull(selection.chain)
        assertFalse("TIER_6K must never be selected by the app", selection.tier == ShaderProfileId.TIER_6K)
        assertEquals(ShaderProfileId.TIER_2160P, selection.tier)
        assertTrue(selection.reason.contains("6K"))
    }

    @Test
    fun `a non-coherent profile gets the conservative sharpen-only chain`() {
        val conservative = CompatibilityPolicy.conservativeProfile(TestFacts.twoGigabyteFacts())

        val selection = ShaderChainSelector.select(conservative)

        assertTrue(selection.enabled)
        assertEquals(ShaderProfileId.TIER_1080P, selection.tier)
        assertEquals(
            "no SR on an unproven profile",
            listOf(ShaderPassKind.SHARPEN_CAS, ShaderPassKind.SHARPEN_RCAS),
            selection.chain!!.passes.map { it.kind },
        )
        assertTrue(selection.reason.contains("not coherent"))
    }

    @Test
    fun `the player chain identity maps back to the same tier`() {
        val moduleChain = ShaderChains.forProfile(ShaderProfileId.TIER_2160P)
        val playerChain: PlayerShaderChain = moduleChain.toPlayerChain()

        val resolved = ShaderChains.fromPlayerChain(playerChain)

        assertEquals(moduleChain, resolved)
        assertEquals(null, ShaderChains.fromPlayerChain(PlayerShaderChain("unknown-tier", emptyList())))
    }
}
