package com.hfrc.ottnavigator.uhdextreme.player

import com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The deterministic fallback policy: primary first, one fallback after exactly
 * [Mechanics.Player.engine_fallback_failures] consecutive failures, a success resets the counter,
 * and the last candidate is kept instead of inventing another engine.
 */
class FallbackEngineSelectorTest {

    private val media3 = EngineId.MEDIA3
    private val mpv = EngineId.MPV

    @Test
    fun `the primary engine is used first and the threshold comes from Mechanics`() {
        val selector = FallbackEngineSelector(listOf(media3, mpv))

        assertEquals(media3, selector.current())
        assertEquals(Mechanics.Player.engine_fallback_failures, selector.failureThreshold)
        assertEquals(emptyList<EngineSwitch>(), selector.switches())
    }

    @Test
    fun `the fallback happens only after the recorded threshold of consecutive failures`() {
        val selector = FallbackEngineSelector(listOf(media3, mpv))
        val threshold = selector.failureThreshold

        repeat(threshold - 1) { assertEquals(media3, selector.recordFailure()) }
        assertEquals("threshold minus one failures keep the primary", media3, selector.current())
        assertEquals("the threshold-th failure switches", mpv, selector.recordFailure())
        assertEquals("the engine after the switch is the fallback", mpv, selector.current())
        assertEquals(listOf(EngineSwitch(media3, mpv)), selector.switches())
    }

    @Test
    fun `a success resets the consecutive counter without moving back`() {
        val selector = FallbackEngineSelector(listOf(media3, mpv))
        val threshold = selector.failureThreshold

        repeat(threshold - 1) { selector.recordFailure() }
        selector.recordSuccess()
        assertEquals(0, selector.consecutiveFailures())
        repeat(threshold - 1) { assertEquals(media3, selector.recordFailure()) }
        assertEquals("the primary is still in use", media3, selector.current())

        repeat(threshold) { selector.recordFailure() }
        assertEquals(mpv, selector.current())
        selector.recordSuccess()
        assertEquals("a success on the fallback keeps the fallback", mpv, selector.current())
    }

    @Test
    fun `the last candidate is kept when it also fails`() {
        val selector = FallbackEngineSelector(listOf(media3, mpv))
        val threshold = selector.failureThreshold

        repeat(threshold) { selector.recordFailure() }
        assertEquals(mpv, selector.current())
        repeat(threshold) { assertEquals(mpv, selector.recordFailure()) }

        assertEquals(mpv, selector.current())
        assertEquals("no second switch exists", 1, selector.switches().size)
    }

    @Test
    fun `a single candidate is never replaced`() {
        val selector = FallbackEngineSelector(listOf(media3))

        repeat(selector.failureThreshold) { assertEquals(media3, selector.recordFailure()) }

        assertEquals(media3, selector.current())
        assertEquals(emptyList<EngineSwitch>(), selector.switches())
    }

    @Test
    fun `no candidates means no engine`() {
        val selector = FallbackEngineSelector(emptyList())

        assertNull(selector.current())
        assertNull(selector.recordFailure())
        assertEquals(0, selector.consecutiveFailures())
        assertEquals(emptyList<EngineSwitch>(), selector.switches())
    }

    @Test
    fun `reset returns to the primary and clears the history`() {
        val selector = FallbackEngineSelector(listOf(media3, mpv))
        repeat(selector.failureThreshold) { selector.recordFailure() }
        assertEquals(mpv, selector.current())

        selector.reset()

        assertEquals(media3, selector.current())
        assertEquals(0, selector.consecutiveFailures())
        assertEquals(emptyList<EngineSwitch>(), selector.switches())
    }

    @Test
    fun `the same failure sequence always produces the same engine sequence`() {
        assertEquals(engineSequence(), engineSequence())
    }

    private fun engineSequence(): List<EngineId?> {
        val selector = FallbackEngineSelector(listOf(media3, mpv))
        val sequence = mutableListOf<EngineId?>()
        repeat(selector.failureThreshold * 2) { sequence += selector.recordFailure() }
        return sequence
    }
}
