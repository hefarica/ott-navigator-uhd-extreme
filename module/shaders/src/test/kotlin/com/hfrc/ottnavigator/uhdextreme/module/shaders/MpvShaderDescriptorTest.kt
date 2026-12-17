package com.hfrc.ottnavigator.uhdextreme.module.shaders

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The mpv/libplacebo descriptor: glsl-shaders list + vf chain, existing filters preserved. */
class MpvShaderDescriptorTest {

    @Test
    fun `the 1080 chain maps to the anime4k upscale, the rcas shader and the cas filter`() {
        val plan = MpvShaderDescriptor.describe(ShaderChains.forProfile(ShaderProfileId.TIER_1080P))

        assertEquals(
            listOf(
                ShaderAssets.assetPath(ShaderAssets.ANIME4K_UPSCALE),
                ShaderAssets.assetPath(ShaderAssets.MPV_RCAS),
            ),
            plan.glslShaders,
        )
        assertEquals(listOf("lavfi=[cas=strength=0.5:planes=1]"), plan.vfChain)
        assertEquals(emptyMap<String, String>(), plan.options)
        assertEquals(emptyList<ShaderPass>(), plan.unrepresentablePasses)
    }

    @Test
    fun `the 1440 chain adds deband and targets HLG`() {
        val plan = MpvShaderDescriptor.describe(ShaderChains.forProfile(ShaderProfileId.TIER_1440P))

        assertEquals(listOf(ShaderAssets.assetPath(ShaderAssets.ANIME4K_UPSCALE)), plan.glslShaders)
        assertEquals(listOf("deband"), plan.vfChain)
        assertEquals("bt.2446a", plan.options["tone-mapping"])
        assertEquals("hlg", plan.options["target-trc"])
    }

    @Test
    fun `the 2160 chain targets HDR10 and asks for dithering`() {
        val plan = MpvShaderDescriptor.describe(ShaderChains.forProfile(ShaderProfileId.TIER_2160P))

        assertEquals(listOf(ShaderAssets.assetPath(ShaderAssets.ANIME4K_UPSCALE)), plan.glslShaders)
        assertEquals(listOf("deband"), plan.vfChain)
        assertEquals("bt.2446a", plan.options["tone-mapping"])
        assertEquals("pq", plan.options["target-trc"])
        assertEquals("auto", plan.options["dither-depth"])
    }

    @Test
    fun `the 6k chain uses the restore shader and the dither option`() {
        val plan = MpvShaderDescriptor.describe(ShaderChains.forProfile(ShaderProfileId.TIER_6K))

        assertEquals(
            listOf(
                ShaderAssets.assetPath(ShaderAssets.ANIME4K_UPSCALE),
                ShaderAssets.assetPath(ShaderAssets.ANIME4K_RESTORE),
            ),
            plan.glslShaders,
        )
        assertEquals(emptyList<String>(), plan.vfChain)
        assertEquals("auto", plan.options["dither-depth"])
    }

    @Test
    fun `existing FFmpeg filters are preserved ahead of the chain filters`() {
        val existing = listOf("format=yuv420p", "scale=trunc(iw/2)*2:trunc(ih/2)*2")

        val plan = MpvShaderDescriptor.describe(
            ShaderChains.forProfile(ShaderProfileId.TIER_2160P),
            existingVf = existing,
        )

        assertEquals(existing + listOf("deband"), plan.vfChain)
        assertEquals(existing, plan.vfChain.take(existing.size))
    }

    @Test
    fun `an existing deband filter is not duplicated`() {
        val plan = MpvShaderDescriptor.describe(
            ShaderChains.forProfile(ShaderProfileId.TIER_2160P),
            existingVf = listOf("deband"),
        )

        assertEquals(listOf("deband"), plan.vfChain)
    }

    @Test
    fun `every glsl shader path in the plan exists in the vendored assets`() {
        for (chain in ShaderChains.all()) {
            for (path in MpvShaderDescriptor.describe(chain).glslShaders) {
                val relative = path.removePrefix(ShaderAssets.ROOT + "/")
                val file = java.io.File("src/main/assets/shaders", relative)
                assertTrue("missing mpv shader asset " + path, file.isFile)
            }
        }
    }
}
