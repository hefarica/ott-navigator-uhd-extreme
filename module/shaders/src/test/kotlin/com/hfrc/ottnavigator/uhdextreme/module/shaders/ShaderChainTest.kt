package com.hfrc.ottnavigator.uhdextreme.module.shaders

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The chain mapping: one pass per mechanics token, explicit failure for anything else. */
class ShaderChainTest {

    @Test
    fun `every mechanics chain text resolves to an ordered pass list`() {
        assertEquals(4, ShaderProfileId.entries.size)
        for (profile in ShaderProfileId.entries) {
            val outcome = ShaderChains.fromText(profile.chainText)
            assertTrue("expected a known chain for " + profile.wire, outcome is ShaderChainOutcome.Known)
            val chain = (outcome as ShaderChainOutcome.Known).chain
            assertEquals(profile, chain.profile)
            assertEquals(profile.chainText, chain.text)
            assertEquals(
                "one pass per token for " + profile.wire,
                profile.chainText.split(" + ").size,
                chain.passes.size,
            )
        }
    }

    @Test
    fun `the tier chains map to the documented ordered kinds`() {
        assertKinds(
            ShaderProfileId.TIER_1080P,
            listOf(ShaderPassKind.SR_UPSCALE, ShaderPassKind.SHARPEN_CAS, ShaderPassKind.SHARPEN_RCAS),
        )
        assertKinds(
            ShaderProfileId.TIER_1440P,
            listOf(ShaderPassKind.SR_UPSCALE, ShaderPassKind.DEBAND, ShaderPassKind.TONE_MAP_PQ_TO_HLG),
        )
        assertKinds(
            ShaderProfileId.TIER_2160P,
            listOf(
                ShaderPassKind.SR_UPSCALE,
                ShaderPassKind.DEBAND,
                ShaderPassKind.TONE_MAP_PQ_TO_HDR10,
                ShaderPassKind.DITHER,
            ),
        )
        assertKinds(
            ShaderProfileId.TIER_6K,
            listOf(ShaderPassKind.SR_UPSCALE, ShaderPassKind.DETAIL_SYNTHESIS, ShaderPassKind.DITHER),
        )
    }

    @Test
    fun `the upscale factors come from the mechanics tokens, not from this module`() {
        assertEquals(2.0, ShaderChains.forProfile(ShaderProfileId.TIER_1080P).passes.first().scale)
        assertEquals(2.7, ShaderChains.forProfile(ShaderProfileId.TIER_1440P).passes.first().scale)
        assertEquals(4.0, ShaderChains.forProfile(ShaderProfileId.TIER_2160P).passes.first().scale)
        assertEquals(1.5, ShaderChains.forProfile(ShaderProfileId.TIER_6K).passes.first().scale)
    }

    @Test
    fun `the 1080 chain keeps CAS and RCAS with their assets`() {
        val passes = ShaderChains.forProfile(ShaderProfileId.TIER_1080P).passes

        assertEquals(ShaderAssets.CAS_HEADER, passes[1].asset)
        assertEquals(ShaderAssets.MPV_RCAS, passes[2].asset)
        assertEquals(ShaderAssets.ANIME4K_UPSCALE, passes[0].asset)
    }

    @Test
    fun `the tone map and dither passes are explicit kinds`() {
        assertTrue(ShaderPassKind.TONE_MAP_PQ_TO_HLG in ShaderChains.forProfile(ShaderProfileId.TIER_1440P).passes.map { it.kind })
        assertTrue(ShaderPassKind.TONE_MAP_PQ_TO_HDR10 in ShaderChains.forProfile(ShaderProfileId.TIER_2160P).passes.map { it.kind })
        assertTrue(ShaderPassKind.DITHER in ShaderChains.forProfile(ShaderProfileId.TIER_2160P).passes.map { it.kind })
        assertTrue(ShaderPassKind.DETAIL_SYNTHESIS in ShaderChains.forProfile(ShaderProfileId.TIER_6K).passes.map { it.kind })
    }

    @Test
    fun `an unknown chain fails closed with a reason`() {
        val outcome = ShaderChains.fromText("x3 SR + sparkle")

        assertTrue(outcome is ShaderChainOutcome.Unknown)
        val unknown = outcome as ShaderChainOutcome.Unknown
        assertEquals("x3 SR + sparkle", unknown.text)
        assertTrue(unknown.reason.contains("not one of the four mechanics ladder chains"))
        val error = runCatching { ShaderChains.requireKnown("x3 SR + sparkle") }.exceptionOrNull()
        assertTrue("requireKnown must refuse the same text", error is IllegalArgumentException)
    }

    @Test
    fun `a near miss of a known chain is still unknown`() {
        val typo = Mechanics.Ladder.chain_1080 + " "

        assertTrue(ShaderChains.fromText(typo) is ShaderChainOutcome.Unknown)
    }

    @Test
    fun `a chain maps to the player contract identity used by setShaderChain`() {
        val chain = ShaderChains.forProfile(ShaderProfileId.TIER_2160P)
        val player = chain.toPlayerChain()

        assertEquals("tier-2160p", player.id)
        assertEquals(chain.passes.map { it.id }, player.passes)
        assertEquals(4, player.passes.size)
    }

    @Test
    fun `the profile ids are stable and only the 6k tier is flagged`() {
        assertEquals(
            listOf("tier-1080p", "tier-1440p", "tier-2160p", "tier-6k"),
            ShaderProfileId.entries.map { it.wire },
        )
        assertTrue(ShaderProfileId.TIER_6K.isSixK)
        assertFalse(ShaderProfileId.TIER_2160P.isSixK)
    }

    @Test
    fun `every chain carries a non-empty pass id`() {
        for (chain in ShaderChains.all()) {
            assertTrue(chain.passes.isNotEmpty())
            for (pass in chain.passes) {
                assertTrue(pass.id.isNotBlank())
            }
        }
    }

    private fun assertKinds(profile: ShaderProfileId, expected: List<ShaderPassKind>) {
        assertEquals(expected, ShaderChains.forProfile(profile).passes.map { it.kind })
    }
}
