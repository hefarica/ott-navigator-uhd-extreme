package com.hfrc.ottnavigator.uhdextreme.playback

import androidx.media3.common.Effect
import com.hfrc.ottnavigator.uhdextreme.TestFacts
import com.hfrc.ottnavigator.uhdextreme.compat.CompatibilityPolicy
import com.hfrc.ottnavigator.uhdextreme.module.shaders.GlesEffectPlan
import com.hfrc.ottnavigator.uhdextreme.module.shaders.GlesSupport
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderChain
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderChains
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderPassKind
import com.hfrc.ottnavigator.uhdextreme.module.shaders.ShaderProfileId
import com.hfrc.ottnavigator.uhdextreme.module.shaders.VideoEffectsSink
import com.hfrc.ottnavigator.uhdextreme.player.ShaderChain as PlayerShaderChain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The app-level binder: support guard, video-size gate, ordered plan application, fallback
 * hold_native and explicit chain override. The sink and plan are injected, so this is a pure JVM
 * test of the exact logic the real ExoPlayer sink uses.
 */
class PlaybackShaderControllerTest {

    private object MarkerEffect : Effect

    private class RecordingSink(private val throwOnApply: Boolean = false) : VideoEffectsSink {
        val applied: MutableList<List<Effect>> = mutableListOf()

        override fun apply(effects: List<Effect>) {
            if (throwOnApply) throw IllegalStateException("player refused effects")
            applied += effects
        }

        fun last(): List<Effect> = applied.lastOrNull().orEmpty()
    }

    private fun goodPlan(chain: ShaderChain): GlesEffectPlan = GlesEffectPlan(
        effects = listOf(MarkerEffect),
        supported = true,
        reason = null,
        passthroughPasses = emptyList(),
    )

    private fun controller(
        sink: VideoEffectsSink = RecordingSink(),
        support: GlesSupport = GlesSupport(supported = true, reason = null),
        plan: (ShaderChain) -> GlesEffectPlan = ::goodPlan,
        log: MutableList<String> = mutableListOf(),
    ): Pair<PlaybackShaderController, MutableList<String>> {
        val controller = PlaybackShaderController(
            sink = sink,
            supportProvider = { support },
            planProvider = { chain, _, _, _ -> plan(chain) },
            log = { line -> log += line },
        )
        return controller to log
    }

    @Test
    fun `without a profile the player is left on native`() {
        val sink = RecordingSink()
        val (controller, _) = controller(sink = sink)

        assertEquals(ShaderMode.HOLD_NATIVE, controller.status().mode)
        assertTrue(controller.status().reason!!.contains("no device profile"))
        assertTrue(sink.applied.isEmpty())
    }

    @Test
    fun `an unsupported GPU holds native with the GLES reason`() {
        val sink = RecordingSink()
        val (controller, log) = controller(
            sink = sink,
            support = GlesSupport(supported = false, reason = "GLES 2.0 missing"),
        )
        controller.setProfile(TestFacts.twoGigabyteProfile())
        controller.onVideoSizeChanged(1920, 1080)

        assertEquals(ShaderMode.HOLD_NATIVE, controller.status().mode)
        assertTrue(controller.status().reason!!.contains("GLES"))
        assertTrue(sink.last().isEmpty())
        assertTrue(log.any { it.contains("HOLD_NATIVE") })
    }

    @Test
    fun `without the decoded size the binder waits, then installs the ordered plan`() {
        val sink = RecordingSink()
        val (controller, _) = controller(sink = sink)
        controller.setProfile(TestFacts.twoGigabyteProfile())

        assertEquals(ShaderMode.HOLD_NATIVE, controller.status().mode)
        assertTrue(controller.status().reason!!.contains("video size"))

        controller.onVideoSizeChanged(1920, 1080)

        val status = controller.status()
        assertEquals(ShaderMode.ACTIVE, status.mode)
        assertEquals("tier-1080p", status.chainId)
        assertEquals(1, status.effects)
        assertEquals(listOf(MarkerEffect), sink.last())
    }

    @Test
    fun `a refused plan holds native instead of installing a partial chain`() {
        val sink = RecordingSink()
        val (controller, _) = controller(
            sink = sink,
            plan = { GlesEffectPlan(emptyList(), supported = false, reason = "no GLES 3 FBO", passthroughPasses = emptyList()) },
        )
        controller.setProfile(TestFacts.twoGigabyteProfile())
        controller.onVideoSizeChanged(1920, 1080)

        assertEquals(ShaderMode.HOLD_NATIVE, controller.status().mode)
        assertTrue(controller.status().reason!!.contains("plan refused"))
        assertTrue(sink.last().isEmpty())
    }

    @Test
    fun `an explicit player chain overrides the profile and clearing restores it`() {
        val sink = RecordingSink()
        val planned = mutableListOf<String>()
        val (controller, _) = controller(
            sink = sink,
            plan = { chain ->
                planned += chain.profile.wire
                goodPlan(chain)
            },
        )
        controller.setProfile(TestFacts.twoGigabyteProfile())
        controller.onVideoSizeChanged(1920, 1080)
        assertEquals("tier-1080p", controller.status().chainId)

        val explicit = ShaderChains.forProfile(ShaderProfileId.TIER_2160P).toPlayerChain()
        controller.setChain(explicit)
        assertEquals("tier-2160p", controller.status().chainId)
        assertEquals(listOf("tier-1080p", "tier-2160p"), planned)

        controller.setChain(null)
        assertEquals("tier-1080p", controller.status().chainId)
    }

    @Test
    fun `an unknown explicit chain id holds native instead of guessing`() {
        val (controller, _) = controller()
        controller.setProfile(TestFacts.twoGigabyteProfile())
        controller.onVideoSizeChanged(1920, 1080)

        controller.setChain(PlayerShaderChain("tier-unknown", emptyList()))

        assertEquals(ShaderMode.HOLD_NATIVE, controller.status().mode)
        assertTrue(controller.status().reason!!.contains("not a known tier"))
    }

    @Test
    fun `a non-coherent profile applies only the conservative sharpen passes`() {
        val planned = mutableListOf<List<ShaderPassKind>>()
        val (controller, _) = controller(
            plan = { chain ->
                planned += chain.passes.map { it.kind }
                goodPlan(chain)
            },
        )
        controller.setProfile(CompatibilityPolicy.conservativeProfile(TestFacts.twoGigabyteFacts()))
        controller.onVideoSizeChanged(320, 180)

        assertEquals(ShaderMode.ACTIVE, controller.status().mode)
        assertEquals("tier-1080p", controller.status().chainId)
        assertEquals(
            listOf(ShaderPassKind.SHARPEN_CAS, ShaderPassKind.SHARPEN_RCAS),
            planned.single(),
        )
    }

    @Test
    fun `an SR pass is dropped when its target would exceed the profile ceiling`() {
        val planned = mutableListOf<List<ShaderPassKind>>()
        val (controller, _) = controller(
            plan = { chain ->
                planned += chain.passes.map { it.kind }
                goodPlan(chain)
            },
        )
        controller.setProfile(TestFacts.twoGigabyteProfile())
        // The 2 GB profile ceiling is 1080p; x2 SR on a 1080p frame would target 2160 px.
        controller.onVideoSizeChanged(1920, 1080)

        assertEquals(ShaderMode.ACTIVE, controller.status().mode)
        assertTrue(planned.single().none { it == ShaderPassKind.SR_UPSCALE })
        assertTrue(controller.status().reason!!.contains("SR dropped"))
    }

    @Test
    fun `an SR pass is kept when its target fits the profile ceiling`() {
        val planned = mutableListOf<List<ShaderPassKind>>()
        val (controller, _) = controller(
            plan = { chain ->
                planned += chain.passes.map { it.kind }
                goodPlan(chain)
            },
        )
        controller.setProfile(TestFacts.twoGigabyteProfile())
        controller.onVideoSizeChanged(320, 180)

        assertEquals(ShaderMode.ACTIVE, controller.status().mode)
        assertTrue(planned.single().contains(ShaderPassKind.SR_UPSCALE))
        assertEquals(
            listOf(ShaderPassKind.SR_UPSCALE, ShaderPassKind.SHARPEN_CAS, ShaderPassKind.SHARPEN_RCAS),
            planned.single(),
        )
    }

    @Test
    fun `a player that refuses setVideoEffects falls back to native`() {
        val (controller, log) = controller(sink = RecordingSink(throwOnApply = true))

        controller.setProfile(TestFacts.twoGigabyteProfile())
        controller.onVideoSizeChanged(1920, 1080)

        assertEquals(ShaderMode.HOLD_NATIVE, controller.status().mode)
        assertTrue(controller.status().reason!!.contains("refused"))
        assertTrue(log.any { it.contains("sink failure") })
    }

    @Test
    fun `clear removes the effects and reports cleared`() {
        val sink = RecordingSink()
        val (controller, _) = controller(sink = sink)
        controller.setProfile(TestFacts.twoGigabyteProfile())
        controller.onVideoSizeChanged(1920, 1080)
        assertEquals(ShaderMode.ACTIVE, controller.status().mode)

        controller.clear()

        assertEquals(ShaderMode.CLEARED, controller.status().mode)
        assertTrue(sink.last().isEmpty())
    }

    @Test
    fun `a second size callback with the same size does not rebuild the chain`() {
        val planned = mutableListOf<String>()
        val (controller, _) = controller(
            plan = { chain ->
                planned += chain.profile.wire
                goodPlan(chain)
            },
        )
        controller.setProfile(TestFacts.twoGigabyteProfile())
        controller.onVideoSizeChanged(1920, 1080)
        controller.onVideoSizeChanged(1920, 1080)

        assertEquals(1, planned.size)
        assertEquals(ShaderMode.ACTIVE, controller.status().mode)
        assertFalse(controller.status().effects == 0)
    }

    @Test
    fun directSurvivesProfileAndSizeCallbacksWithoutAnotherGlSubmission() {
        val sink = RecordingSink()
        val (controller, _) = controller(sink = sink)
        controller.setProfile(TestFacts.twoGigabyteProfile())
        controller.onVideoSizeChanged(1280, 720)
        assertEquals(1, controller.submittedEffects)
        controller.useNative("SPORT_NATIVE")
        val calls = sink.applied.size
        controller.onVideoSizeChanged(1920, 1080)
        controller.refresh()
        controller.setProfile(TestFacts.twoGigabyteProfile())
        assertEquals(calls, sink.applied.size)
        assertTrue(sink.last().isEmpty())
        assertEquals(0, controller.submittedEffects)
        assertEquals("SPORT_NATIVE", controller.status().reason)
    }

    @Test
    fun failedRemovalNeverClaimsZeroEffects() {
        val controller = PlaybackShaderController(
            sink = VideoEffectsSink { effects -> check(effects.isNotEmpty()) },
            supportProvider = { GlesSupport(true, null) },
            planProvider = { chain, _, _, _ -> goodPlan(chain) },
        )
        controller.setProfile(TestFacts.twoGigabyteProfile())
        controller.onVideoSizeChanged(1280, 720)
        assertEquals(1, controller.submittedEffects)
        controller.useNative("SPORT_NATIVE")
        assertTrue(controller.submittedEffects == null)
        assertTrue(controller.status().reason!!.contains("unknown"))
    }
}
