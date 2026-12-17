package com.hfrc.ottnavigator.uhdextreme.module.shaders

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The frame-budget policy: p95 of a rolling [Mechanics.Shader.frame_window_frames] window
 * against [Mechanics.Shader.frame_budget_ratio] of the nominal frame interval; one revert, one
 * clean-window recovery, hysteresis, and no throw on any timing.
 */
class FrameBudgetControllerTest {

    private val chain = ShaderChains.forProfile(ShaderProfileId.TIER_1080P)
    private val nominalNanos = 16_666_667L

    private fun controller(log: (String) -> Unit = {}): FrameBudgetController =
        FrameBudgetController(
            chain = chain,
            nominalFrameIntervalNanos = nominalNanos,
            clock = FrameClock { 1_000L },
            log = log,
        )

    @Test
    fun `the policy comes from the mechanics contract`() {
        val controller = controller()

        assertEquals(Mechanics.Shader.frame_window_frames, controller.windowFrames)
        assertEquals(Mechanics.Shader.frame_p95_quantile, controller.p95Quantile, 0.0)
        assertEquals(Mechanics.Shader.frame_budget_ratio, controller.budgetRatio, 0.0)
        assertEquals((nominalNanos * Mechanics.Shader.frame_budget_ratio).toLong(), controller.budgetNanos)
        assertEquals(chain, controller.current)
        assertFalse(controller.reverted)
    }

    @Test
    fun `a window below budget never reverts`() {
        val controller = controller()
        val fast = controller.budgetNanos / 2

        repeat(controller.windowFrames) { controller.recordFrame(fast) }

        assertEquals(emptyList<FrameBudgetEvent>(), controller.events)
        assertFalse(controller.reverted)
        assertEquals(chain, controller.current)
    }

    @Test
    fun `an over-budget window disables the last appended pass, emits and logs`() {
        val logs = mutableListOf<String>()
        val controller = controller(log = { logs += it })
        val slow = controller.budgetNanos * 2

        repeat(controller.windowFrames) { controller.recordFrame(slow) }

        assertEquals(1, controller.events.size)
        val event = controller.events.single() as FrameBudgetEvent.Reverted
        assertEquals(chain.passes.last(), event.disabledPass)
        assertEquals(controller.budgetNanos, event.budgetNanos)
        assertTrue(event.p95Nanos > controller.budgetNanos)
        assertTrue(controller.reverted)
        assertEquals(chain.passes.size - 1, controller.current.passes.size)
        assertTrue("the revert must be logged", logs.any { it.contains("reverted") && it.contains(event.disabledPass.id) })
    }

    @Test
    fun `while reverted a further slow window does not revert again`() {
        val controller = controller()
        val slow = controller.budgetNanos * 2
        repeat(controller.windowFrames) { controller.recordFrame(slow) }

        repeat(controller.windowFrames * 2) { controller.recordFrame(slow) }

        assertEquals("one pass at a time", 1, controller.events.size)
    }

    @Test
    fun `recovery needs a full clean window and restores the pass`() {
        val logs = mutableListOf<String>()
        val controller = controller(log = { logs += it })
        val slow = controller.budgetNanos * 2
        val fast = controller.budgetNanos / 2
        repeat(controller.windowFrames) { controller.recordFrame(slow) }

        repeat(controller.windowFrames - 1) { controller.recordFrame(fast) }
        assertEquals("a partial clean window must not recover", 1, controller.events.size)

        controller.recordFrame(fast)
        assertEquals(2, controller.events.size)
        val recovered = controller.events[1] as FrameBudgetEvent.Recovered
        assertEquals(chain.passes.last(), recovered.restoredPass)
        assertFalse(controller.reverted)
        assertEquals(chain, controller.current)
        assertTrue("the recovery must be logged", logs.any { it.contains("recovered") })
    }

    @Test
    fun `one bad frame after recovery is not enough to revert again, a full slow window is`() {
        val controller = controller()
        val slow = controller.budgetNanos * 2
        val fast = controller.budgetNanos / 2
        repeat(controller.windowFrames) { controller.recordFrame(slow) }
        repeat(controller.windowFrames) { controller.recordFrame(fast) }
        assertEquals(2, controller.events.size)

        // The p95 of a 120-sample window needs 5% over-budget samples to move, so one frame
        // does not trigger; the full slow window does.
        controller.recordFrame(slow)
        assertEquals("a single spike must not re-revert", 2, controller.events.size)
        repeat(controller.windowFrames) { controller.recordFrame(slow) }
        assertEquals(3, controller.events.size)
    }

    @Test
    fun `an empty chain is left alone and never throws`() {
        val empty = ShaderChain(profile = ShaderProfileId.TIER_1080P, passes = emptyList())
        val controller = FrameBudgetController(empty, nominalNanos)

        repeat(controller.windowFrames * 2) { controller.recordFrame(Long.MAX_VALUE) }

        assertEquals(emptyList<FrameBudgetEvent>(), controller.events)
        assertFalse(controller.reverted)
        assertEquals(empty, controller.current)
    }

    @Test
    fun `a revert never throws on a pathological timing`() {
        val controller = controller()
        controller.recordFrame(Long.MAX_VALUE)
        repeat(controller.windowFrames) { controller.recordFrame(Long.MAX_VALUE) }
        controller.recordFrame(-1L)

        assertEquals(1, controller.events.size)
        assertTrue(controller.reverted)
    }

    @Test
    fun `reset returns the original chain and clears the history`() {
        val controller = controller()
        repeat(controller.windowFrames) { controller.recordFrame(controller.budgetNanos * 2) }
        assertTrue(controller.reverted)

        controller.reset()

        assertFalse(controller.reverted)
        assertNull(controller.disabledPass)
        assertEquals(emptyList<FrameBudgetEvent>(), controller.events)
        assertEquals(chain, controller.current)
    }

    @Test
    fun `forFps derives the interval and rejects an invalid rate`() {
        val controller = FrameBudgetController.forFps(chain, 60)

        assertEquals(
            (FrameBudgetController.NANOS_PER_SECOND / 60 * Mechanics.Shader.frame_budget_ratio).toLong(),
            controller.budgetNanos,
        )
        assertNotNull(runCatching { FrameBudgetController.forFps(chain, 0) }.exceptionOrNull())
    }
}
