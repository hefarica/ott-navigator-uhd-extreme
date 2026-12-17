package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.common.Effect
import com.hfrc.ottnavigator.uhdextreme.TestFacts
import com.hfrc.ottnavigator.uhdextreme.module.shaders.GlesSupport
import com.hfrc.ottnavigator.uhdextreme.module.shaders.VideoEffectsSink
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.ColorClass
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.SourceBand
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPolicyInput
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPath
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresentationPolicy
import com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPresented
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackUhdRoutingTest {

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

    private fun glDecision(width: Int, height: Int, hdr: Boolean) = UhdPresentationPolicy.decide(
        UhdPolicyInput(
            presented = UhdPresented(width, height),
            band = bandFor(height),
            color = if (hdr) ColorClass.HDR else ColorClass.SDR,
            tunnelSupported = false,
            pressure = com.hfrc.ottnavigator.uhdextreme.uhd.policy.UhdPressure.NONE,
        ),
    )

    private fun bandFor(height: Int): SourceBand = when {
        height >= 2160 -> SourceBand.GE2160
        height >= 1440 -> SourceBand.B1440
        height >= 1080 -> SourceBand.B1080
        height >= 720 -> SourceBand.B720
        height >= 576 -> SourceBand.B576
        else -> SourceBand.B480
    }

    @Test
    fun `policy GL route builds a resolver chain, not the legacy tier`() {
        val sink = Sink()
        val controller = controller(sink)
        val decision = glDecision(1280, 720, hdr = false)
        assertEquals(UhdPresentationPath.GL_CHAIN, decision.path)

        controller.onUhdRoute(decision, 1280, 720, hdr = false)

        val status = controller.status()
        assertEquals(ShaderMode.ACTIVE, status.mode)
        assertEquals("uhd-P3-2s", status.chainId)
        assertEquals(5, status.effects)
        assertEquals(5, sink.effects.size)
        assertTrue(status.reason!!.contains("CAS after scale"))
    }

    @Test
    fun `480p GL route has at least two stages and keeps 4K canvas`() {
        val sink = Sink()
        val controller = controller(sink)
        val decision = glDecision(854, 480, hdr = false)
        controller.onUhdRoute(decision, 854, 480, hdr = false)

        assertEquals("uhd-P5-3s", controller.status().chainId)
        assertEquals(6, controller.status().effects)
        assertEquals(6, sink.effects.size)
    }

    @Test
    fun `HDR stays on the same GL resolver chain`() {
        val sink = Sink()
        val controller = controller(sink)
        val decision = glDecision(1280, 720, hdr = true)
        controller.onUhdRoute(decision, 1280, 720, hdr = true)
        assertEquals(ShaderMode.ACTIVE, controller.status().mode)
        assertEquals("uhd-P3-2s", controller.status().chainId)
    }

    @Test
    fun `TUNNEL keeps HOLD_NATIVE and installs no GL effect`() {
        val sink = Sink()
        val controller = controller(sink)
        val decision = UhdPresentationPolicy.decide(
            UhdPolicyInput(
                presented = UhdPresented(1920, 1080),
                band = SourceBand.B1080,
                color = ColorClass.SDR,
                tunnelSupported = true,
            ),
        )
        assertEquals(UhdPresentationPath.TUNNEL, decision.path)
        controller.onUhdRoute(decision, 1920, 1080, hdr = false)

        assertEquals(ShaderMode.HOLD_NATIVE, controller.status().mode)
        assertTrue(sink.effects.isEmpty())
        assertTrue(controller.status().reason!!.contains("TUNNEL"))
    }
}
