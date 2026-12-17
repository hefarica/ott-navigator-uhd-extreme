package com.hfrc.ottnavigator.uhdextreme.playback

import com.hfrc.ottnavigator.uhdextreme.uhd.policy.ColorClass
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.SourceBand
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPolicyInput
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPolicy
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresented
import com.hfrc.ottnavigator.uhdextreme.module.shaders.GlesEffectPlan
import com.hfrc.ottnavigator.uhdextreme.module.shaders.GlesSupport
import com.hfrc.ottnavigator.uhdextreme.TestFacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The tunnel route is the policy's output, never a second decision: >=1080 SDR and HDR request
 * the public API and hold the GL chain; <=720 stays GL; hook off is FALLBACK_GL with the cause.
 */
class TunnelRoutingTest {

    private fun decision(width: Int, height: Int, hdr: Boolean, hook: Boolean) =
        UhdPresentationPolicy.decide(TunnelRouting.inputFor(width, height, hdr, hook))

    @Test
    fun `1080 SDR with the hook requests the tunnel and holds GL`() {
        val route = TunnelRouting.fromDecision(decision(1920, 1080, hdr = false, hook = true))

        assertTrue(route.requestTunneling)
        assertTrue(route.disableGlChain)
        assertTrue(route.reason.contains("TUNNEL"))
    }

    @Test
    fun `720 SDR keeps the GL chain even with the hook`() {
        val route = TunnelRouting.fromDecision(decision(1280, 720, hdr = false, hook = true))

        assertFalse(route.requestTunneling)
        assertFalse(route.disableGlChain)
        assertTrue(route.reason.contains("GL_CHAIN"))
    }

    @Test
    fun `1080 SDR without the hook is FALLBACK_GL with the recorded cause`() {
        val policy = decision(1920, 1080, hdr = false, hook = false)
        val route = TunnelRouting.fromDecision(policy)

        assertEquals(UhdPresentationPath.FALLBACK_GL, policy.path)
        assertEquals(UhdPresentationPolicy.CAUSE_TUNNEL_UNAVAILABLE, policy.routeCause)
        assertFalse(route.requestTunneling)
        assertFalse(route.disableGlChain)
        assertTrue(route.reason.contains(UhdPresentationPolicy.CAUSE_TUNNEL_UNAVAILABLE))
    }

    @Test
    fun `HDR at 720 requests the tunnel`() {
        val policy = decision(1280, 720, hdr = true, hook = true)
        val route = TunnelRouting.fromDecision(policy)

        assertEquals(UhdPresentationPath.TUNNEL, policy.path)
        assertTrue(route.requestTunneling)
        assertTrue(route.disableGlChain)
    }

    @Test
    fun `band mapping follows the spec boundaries`() {
        assertEquals(SourceBand.B480, TunnelRouting.bandForHeight(480))
        assertEquals(SourceBand.B576, TunnelRouting.bandForHeight(576))
        assertEquals(SourceBand.B720, TunnelRouting.bandForHeight(720))
        assertEquals(SourceBand.B1080, TunnelRouting.bandForHeight(1080))
        assertEquals(SourceBand.B1440, TunnelRouting.bandForHeight(1440))
        assertEquals(SourceBand.GE2160, TunnelRouting.bandForHeight(2160))
    }

    @Test
    fun `the exclusivity hold is visible in the shader status`() {
        val flow = object : com.hfrc.ottnavigator.uhdextreme.module.shaders.VideoEffectsSink {
            val applied = mutableListOf<List<androidx.media3.common.Effect>>()
            override fun apply(effects: List<androidx.media3.common.Effect>) {
                applied += effects
            }
        }
        val controller = PlaybackShaderController(
            sink = flow,
            supportProvider = { GlesSupport(true, null) },
            planProvider = { _, _, _, _ ->
                GlesEffectPlan(emptyList(), supported = true, reason = null, passthroughPasses = emptyList())
            },
        )
        controller.setProfile(TestFacts.twoGigabyteProfile())
        controller.onVideoSizeChanged(1920, 1080)
        assertEquals(ShaderMode.ACTIVE, controller.status().mode)

        controller.disableForTunnel("TUNNEL active: GL chain disabled by exclusivity")

        assertEquals(ShaderMode.HOLD_NATIVE, controller.status().mode)
        assertTrue(controller.status().reason!!.contains("TUNNEL active"))
        assertTrue(flow.applied.last().isEmpty())
    }
}
