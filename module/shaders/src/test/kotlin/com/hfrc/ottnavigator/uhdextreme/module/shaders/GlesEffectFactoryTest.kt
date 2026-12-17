package com.hfrc.ottnavigator.uhdextreme.module.shaders

import androidx.media3.common.Effect
import androidx.media3.effect.GaussianBlur
import androidx.media3.effect.LanczosResample
import androidx.media3.effect.RgbMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Media3 effect plan: ordered, guarded, never a broken list. */
class GlesEffectFactoryTest {

    private val chain = ShaderChains.forProfile(ShaderProfileId.TIER_1080P)
    private val supported = GlesSupportCheck.evaluate(30, 0x00030000)

    @Test
    fun `the API guard rejects an old API and an old GLES level`() {
        assertFalse(GlesSupportCheck.evaluate(19, 0x00030000).supported)
        assertFalse(GlesSupportCheck.evaluate(30, 0x00010000).supported)
        assertTrue(GlesSupportCheck.evaluate(30, 0x00020000).supported)
        assertTrue(GlesSupportCheck.evaluate(30, 0x00020000).reason == null)
        assertFalse(GlesSupportCheck.evaluate(30, 0x00010000).reason.isNullOrBlank())
    }

    @Test
    fun `a supported plan has one ordered effect per pass`() {
        val plan = GlesEffectFactory.plan(chain, 1920, 1080, supported)

        assertTrue(plan.supported)
        assertNull(plan.reason)
        assertEquals(chain.passes.size, plan.effects.size)
        assertTrue(plan.effects[0] is LanczosResample)
        assertTrue(plan.effects[1] is SharpenConvolution)
        assertTrue(plan.effects[2] is SharpenConvolution)
        assertEquals(emptyList<ShaderPass>(), plan.passthroughPasses)
    }

    @Test
    fun `the 2160 chain keeps its order and marks dither as an explicit passthrough`() {
        val chain2160 = ShaderChains.forProfile(ShaderProfileId.TIER_2160P)
        val plan = GlesEffectFactory.plan(chain2160, 1920, 1080, supported)

        assertEquals(4, plan.effects.size)
        assertTrue(plan.effects[0] is LanczosResample)
        assertTrue(plan.effects[1] is GaussianBlur)
        assertTrue(plan.effects[2] is RgbMatrix)
        assertTrue(plan.effects[3] is PassthroughGlEffect)
        assertEquals(listOf(chain2160.passes[3]), plan.passthroughPasses)
    }

    @Test
    fun `an unsupported device gets an empty no-op list with a reason`() {
        val unsupported = GlesSupportCheck.evaluate(19, 0x00020000)
        val plan = GlesEffectFactory.plan(chain, 1920, 1080, unsupported)

        assertFalse(plan.supported)
        assertTrue(plan.effects.isEmpty())
        assertNotNull(plan.reason)
        assertEquals("every pass is reported, none is hidden", chain.passes, plan.passthroughPasses)
    }

    @Test
    fun `an unknown input size falls back instead of building a broken upscale`() {
        val plan = GlesEffectFactory.plan(chain, 0, 0, supported)

        assertFalse(plan.supported)
        assertTrue(plan.effects.isEmpty())
        assertNotNull(plan.reason)
    }

    @Test
    fun `the hot switch applies the exact ordered list`() {
        val applied = mutableListOf<List<Effect>>()
        val logs = mutableListOf<String>()
        val switcher = Media3EffectSwitcher(
            sink = VideoEffectsSink { applied += it },
            support = supported,
            inputWidth = 1920,
            inputHeight = 1080,
            log = { logs += it },
        )

        val plan = switcher.switchTo(chain)

        assertEquals(1, applied.size)
        assertEquals(plan.effects, applied[0])
        assertEquals(chain.passes.size, applied[0].size)
        assertTrue(logs.single().contains("tier-1080p"))
    }

    @Test
    fun `the hot switch falls back to an empty no-op list and never throws`() {
        val applied = mutableListOf<List<Effect>>()
        val switcher = Media3EffectSwitcher(
            sink = VideoEffectsSink { applied += it },
            support = GlesSupportCheck.evaluate(19, 0),
            inputWidth = 1920,
            inputHeight = 1080,
        )

        val plan = switcher.switchTo(chain)

        assertFalse(plan.supported)
        assertEquals(1, applied.size)
        assertTrue("the sink must receive a no-op list", applied[0].isEmpty())
    }

    @Test
    fun `effectFor maps each kind and refuses a scale-less upscale`() {
        assertTrue(GlesEffectFactory.effectFor(ShaderPass(ShaderPassKind.SHARPEN_CAS), 1920, 1080) is SharpenConvolution)
        assertTrue(GlesEffectFactory.effectFor(ShaderPass(ShaderPassKind.SHARPEN_RCAS), 1920, 1080) is SharpenConvolution)
        assertTrue(GlesEffectFactory.effectFor(ShaderPass(ShaderPassKind.DEBAND), 1920, 1080) is GaussianBlur)
        assertTrue(GlesEffectFactory.effectFor(ShaderPass(ShaderPassKind.TONE_MAP_PQ_TO_HLG), 1920, 1080) is RgbMatrix)
        assertTrue(GlesEffectFactory.effectFor(ShaderPass(ShaderPassKind.DETAIL_SYNTHESIS), 1920, 1080) is SharpenConvolution)
        assertNull("dither has no Media3 effect", GlesEffectFactory.effectFor(ShaderPass(ShaderPassKind.DITHER), 1920, 1080))
        assertNull("an upscale without a scale is refused", GlesEffectFactory.effectFor(ShaderPass(ShaderPassKind.SR_UPSCALE), 1920, 1080))
    }
}
