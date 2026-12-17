package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.common.Effect
import com.hfrc.ottnavigator.uhdextreme.TestFacts
import com.hfrc.ottnavigator.uhdextreme.module.shaders.GlesSupport
import com.hfrc.ottnavigator.uhdextreme.module.shaders.VideoEffectsSink
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.ColorClass
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.SourceBand
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPolicyInput
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPolicy
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresented
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * t190 oracle: the policy's `presented` is the real surface (1920x1080 on the Xiaomi), never the
 * decoded source size. The resolver still uses the source (and its SAR) for the active region.
 */
class UhdSurfacePolicyTest {

    private class Sink : VideoEffectsSink {
        var effects: List<Effect> = emptyList()
        override fun apply(effects: List<Effect>) {
            this.effects = effects
        }
    }

    private fun controller(sink: Sink) = PlaybackShaderController(
        sink = sink,
        supportProvider = { GlesSupport(true, null) },
    ).also { it.setProfile(TestFacts.twoGigabyteProfile()) }

    private fun policy(band: SourceBand) = UhdPresentationPolicy.decide(
        UhdPolicyInput(
            presented = UhdPresented(1920, 1080),
            band = band,
            color = ColorClass.SDR,
            tunnelSupported = false,
        ),
    )

    @Test
    fun `policy canvas comes from the 1920x1080 surface, not the 1280x720 source`() {
        val decision = policy(SourceBand.B720)
        assertEquals(3840, decision.canvasWidth)
        assertEquals(2160, decision.canvasHeight)
        assertFalse(decision.canvasLimited)

        val sink = Sink()
        val controller = controller(sink)
        controller.onVideoSizeChanged(1280, 720, 1f)
        controller.onUhdRoute(decision, 1280, 720, hdr = false)

        val status = controller.status()
        assertEquals(ShaderMode.ACTIVE, status.mode)
        assertEquals("uhd-P3-2s", status.chainId)
        assertEquals(3840, status.canvasWidth)
        assertEquals(2160, status.canvasHeight)
        assertEquals(3840, status.activeWidth)
        assertEquals(2160, status.activeHeight)
        assertEquals(0, status.pillarboxPx)
    }

    @Test
    fun `720x480 SAR8 by 9 is 2880x2160 active with 480 pillarbox and 3 stages`() {
        val decision = policy(SourceBand.B480)
        assertFalse(decision.canvasLimited)
        val sink = Sink()
        val controller = controller(sink)
        controller.onVideoSizeChanged(720, 480, 8f / 9f)
        controller.onUhdRoute(decision, 720, 480, hdr = false)

        val status = controller.status()
        assertEquals("uhd-P5-3s", status.chainId)
        assertEquals(3840, status.canvasWidth)
        assertEquals(2160, status.canvasHeight)
        assertEquals(2880, status.activeWidth)
        assertEquals(2160, status.activeHeight)
        assertEquals(480, status.pillarboxPx)
        assertEquals(6, status.effects)
    }

    @Test
    fun `854x480 snaps to 3840 active with 3 stages`() {
        val decision = policy(SourceBand.B480)
        val sink = Sink()
        val controller = controller(sink)
        controller.onVideoSizeChanged(854, 480, 1f)
        controller.onUhdRoute(decision, 854, 480, hdr = false)

        val status = controller.status()
        assertEquals("uhd-P5-3s", status.chainId)
        assertEquals(3840, status.activeWidth)
        assertEquals(2160, status.activeHeight)
        assertEquals(0, status.pillarboxPx)
    }

    @Test
    fun `1920x1080 source is one stage on the 4K surface canvas`() {
        val decision = policy(SourceBand.B1080)
        val sink = Sink()
        val controller = controller(sink)
        controller.onVideoSizeChanged(1920, 1080, 1f)
        controller.onUhdRoute(decision, 1920, 1080, hdr = false)

        val status = controller.status()
        assertEquals("uhd-P2-1s", status.chainId)
        assertEquals(3840, status.activeWidth)
        assertEquals(0, status.pillarboxPx)
        assertEquals(4, status.effects)
    }

    @Test
    fun `no surface size is N_D, never a source-size fallback`() {
        val sink = Sink()
        val controller = controller(sink)
        controller.onSurfaceUnavailable("surface size not known (surfaceChanged pending); N_D")
        assertEquals(ShaderMode.HOLD_NATIVE, controller.status().mode)
        assertTrue(controller.status().reason!!.contains("N_D"))
        assertTrue(sink.effects.isEmpty())
    }

    @Test
    fun `a measured texture limit below 3840 caps the GL canvas and records the cause`() {
        val decision = UhdPresentationPolicy.decide(
            UhdPolicyInput(
                presented = UhdPresented(1920, 1080),
                band = SourceBand.B720,
                color = ColorClass.SDR,
                tunnelSupported = false,
                maxTextureSize = 2048,
            ),
        )
        assertEquals(2048, decision.canvasWidth)
        assertEquals(2048, decision.canvasHeight)
        assertTrue(decision.canvasLimited)
        assertEquals(
            UhdPresentationPolicy.CAUSE_MAX_TEXTURE_BELOW_4K,
            decision.canvasLimitedCause,
        )
    }

    @Test
    fun `a measured texture limit at or above 3840 keeps the 4K canvas`() {
        val decision = UhdPresentationPolicy.decide(
            UhdPolicyInput(
                presented = UhdPresented(1920, 1080),
                band = SourceBand.B720,
                color = ColorClass.SDR,
                tunnelSupported = false,
                maxTextureSize = 16384,
            ),
        )
        assertEquals(3840, decision.canvasWidth)
        assertEquals(2160, decision.canvasHeight)
        assertFalse(decision.canvasLimited)
    }
}
