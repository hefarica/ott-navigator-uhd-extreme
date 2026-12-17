package com.hfrc.ottnavigator.uhdextreme.modules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The reusable contract template: a conforming module must pass with no violations, and a
 * deliberately broken module must fail it. This is what every module's own test suite calls.
 */
class ModuleContractTest {

    private val context = ModuleContext(TestProfiles.profile(), Flavor.FULL)

    @Test
    fun `a conforming fake module passes the contract template`() {
        val module = FakeModule(ModuleId.QOE_API)

        assertEquals(emptyList<String>(), ModuleContract.verify(module, context))
        assertFalse("the template must leave the module stopped", module.running)
    }

    @Test
    fun `an unavailable module with a reason passes and is never started`() {
        val module = FakeModule(ModuleId.VVC, ModuleAvailability.unavailable("no VVC decoder on this device"))

        assertEquals(emptyList<String>(), ModuleContract.verify(module, context))
        assertEquals("an unavailable module must not be started", 0, module.startCalls)
    }

    @Test
    fun `a module whose start does nothing fails the template`() {
        val violations = ModuleContract.verify(BrokenStartModule(ModuleId.SHADERS), context)

        assertTrue(
            "expected a start violation, got " + violations,
            violations.any { it.contains("start() did not start") },
        )
    }

    @Test
    fun `a module whose stop does nothing fails the template`() {
        val violations = ModuleContract.verify(StickyModule(ModuleId.LUA), context)

        assertTrue(
            "expected a stop violation, got " + violations,
            violations.any { it.contains("did not stop") },
        )
    }

    @Test
    fun `an unavailable module cannot even be constructed without a reason`() {
        val error = runCatching { ModuleAvailability(false) }.exceptionOrNull()

        assertTrue("expected an IllegalArgumentException, got " + error, error is IllegalArgumentException)
    }

    /** Deliberately broken: reports itself available but start() never starts. */
    private class BrokenStartModule(override val id: ModuleId) : Module {
        override var running: Boolean = false
            private set

        override fun availability(context: ModuleContext): ModuleAvailability = ModuleAvailability.available()

        override fun start(context: ModuleContext) = Unit

        override fun stop() {
            running = false
        }
    }

    /** Deliberately broken: reports itself available and refuses to stop. */
    private class StickyModule(override val id: ModuleId) : Module {
        override var running: Boolean = true
            private set

        override fun availability(context: ModuleContext): ModuleAvailability = ModuleAvailability.available()

        override fun start(context: ModuleContext) {
            running = true
        }

        override fun stop() = Unit
    }
}
