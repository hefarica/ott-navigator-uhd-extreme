package com.hfrc.ottnavigator.uhdextreme.modules

import com.hfrc.ottnavigator.uhdextreme.compat.DeviceProfile
import com.hfrc.ottnavigator.uhdextreme.compat.ModuleAvailabilityFact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The registry contract: per-device verdicts first, then the module's own check, then the
 * persisted flag; a disabled or unavailable module is never started, and every refusal carries a
 * human-readable reason.
 */
class ModuleRegistryTest {

    private val qoe = FakeModule(ModuleId.QOE_API)
    private val shaders = FakeModule(ModuleId.SHADERS)

    private fun registry(
        profile: DeviceProfile = TestProfiles.profile(),
        flavor: Flavor = Flavor.FULL,
        flags: Map<String, Boolean> = emptyMap(),
        modules: List<Module> = listOf(qoe, shaders),
    ): ModuleRegistry = ModuleRegistry.builder(profile, flavor, flags)
        .registerAll(*modules.toTypedArray())
        .build()

    @Test
    fun `every planned module gets a state in module id order`() {
        val states = registry().states()

        assertEquals(ModuleId.entries.toList(), states.keys.toList())
    }

    @Test
    fun `a heavy module is disabled by default with a reason`() {
        val registry = registry()
        val state = registry.state(ModuleId.SHADERS)

        assertTrue(state.available)
        assertFalse(state.enabled)
        assertEquals("heavy module: disabled by default", state.reason)
        assertTrue(registry.start(ModuleId.SHADERS) is ModuleStart.Refused)
        assertEquals("a disabled module must not be started", 0, shaders.startCalls)
    }

    @Test
    fun `a persisted flag switches a heavy module on and the registry starts it`() {
        val registry = registry(flags = mapOf(ModuleId.SHADERS.wire to true))
        val state = registry.state(ModuleId.SHADERS)

        assertTrue(state.available)
        assertTrue(state.enabled)
        assertNull(state.reason)
        assertEquals(ModuleStart.Started(ModuleId.SHADERS), registry.start(ModuleId.SHADERS))
        assertTrue(shaders.running)
        assertEquals(1, shaders.startCalls)
    }

    @Test
    fun `an explicit off flag disables a light module with a settings reason`() {
        val registry = registry(flags = mapOf(ModuleId.QOE_API.wire to false))
        val state = registry.state(ModuleId.QOE_API)

        assertTrue(state.available)
        assertFalse(state.enabled)
        assertEquals("disabled in settings", state.reason)
        assertTrue(registry.start(ModuleId.QOE_API) is ModuleStart.Refused)
        assertEquals(0, qoe.startCalls)
    }

    @Test
    fun `a device verdict makes a module unavailable even when the module itself says available`() {
        val verdict = ModuleAvailabilityFact(
            available = false,
            reason = "GPU SR was blocked by the thermal policy",
        )
        val registry = registry(
            profile = TestProfiles.profile(moduleStates = mapOf(ModuleId.SHADERS.wire to verdict)),
        )

        val state = registry.state(ModuleId.SHADERS)
        assertFalse(state.available)
        assertFalse(state.enabled)
        assertEquals("GPU SR was blocked by the thermal policy", state.reason)

        val refused = registry.start(ModuleId.SHADERS)
        assertTrue(refused is ModuleStart.Refused)
        assertEquals("GPU SR was blocked by the thermal policy", (refused as ModuleStart.Refused).reason)
        assertEquals("a refused module must not be started", 0, shaders.startCalls)
    }

    @Test
    fun `a module that reports itself unavailable is never started`() {
        val vvc = FakeModule(ModuleId.VVC, ModuleAvailability.unavailable("no VVC decoder on this device"))
        val registry = registry(flags = mapOf(ModuleId.VVC.wire to true), modules = listOf(vvc))

        val state = registry.state(ModuleId.VVC)
        assertFalse(state.available)
        assertEquals("no VVC decoder on this device", state.reason)
        assertTrue(registry.start(ModuleId.VVC) is ModuleStart.Refused)
        assertEquals(0, vvc.startCalls)
    }

    @Test
    fun `the base flavor refuses a full-only module even when it is registered`() {
        val mpv = FakeModule(ModuleId.MPV_ENGINE)
        val registry = registry(
            flavor = Flavor.BASE,
            flags = mapOf(ModuleId.MPV_ENGINE.wire to true),
            modules = listOf(mpv),
        )

        val state = registry.state(ModuleId.MPV_ENGINE)
        assertFalse(state.available)
        assertEquals("only compiled into the full flavor", state.reason)
        assertTrue(registry.start(ModuleId.MPV_ENGINE) is ModuleStart.Refused)
        assertEquals(0, mpv.startCalls)
    }

    @Test
    fun `an unregistered module is unavailable, not silently enabled`() {
        val registry = registry(modules = listOf(qoe))

        val state = registry.state(ModuleId.VVC)
        assertFalse(state.available)
        assertEquals("not compiled into this build", state.reason)
        assertFalse(ModuleId.VVC in registry.enabled())
    }

    @Test
    fun `startEnabled starts exactly the available and enabled modules`() {
        val registry = registry(flags = mapOf(ModuleId.SHADERS.wire to true))

        assertEquals(
            listOf(ModuleStart.Started(ModuleId.SHADERS), ModuleStart.Started(ModuleId.QOE_API)),
            registry.startEnabled(),
        )
        assertEquals(setOf(ModuleId.QOE_API, ModuleId.SHADERS), registry.running())
    }

    @Test
    fun `a module whose start throws is reported, not crashed`() {
        val broken = FakeModule(ModuleId.QOE_API, failOnStart = true)
        val registry = registry(modules = listOf(broken))

        val outcome = registry.start(ModuleId.QOE_API)
        assertTrue(outcome is ModuleStart.Failed)
        assertEquals(
            "fake start failure for " + ModuleId.QOE_API.wire,
            (outcome as ModuleStart.Failed).cause,
        )
    }

    @Test
    fun `duplicate registration is refused`() {
        val error = runCatching {
            ModuleRegistry.builder(TestProfiles.profile(), Flavor.FULL)
                .register(FakeModule(ModuleId.QOE_API))
                .register(FakeModule(ModuleId.QOE_API))
        }.exceptionOrNull()

        assertTrue("expected an IllegalArgumentException, got " + error, error is IllegalArgumentException)
    }

    @Test
    fun `stopAll stops every running module`() {
        val registry = registry(flags = mapOf(ModuleId.SHADERS.wire to true))
        registry.startEnabled()

        registry.stopAll()

        assertEquals(emptySet<ModuleId>(), registry.running())
        assertFalse(shaders.running)
        assertFalse(qoe.running)
    }

    @Test
    fun `the registry reads the persisted flags from the profile when none are passed`() {
        val profile = TestProfiles.profile(moduleFlags = mapOf(ModuleId.SHADERS.wire to true))
        val registry = ModuleRegistry.builder(profile, Flavor.FULL).register(shaders).build()

        assertTrue(registry.state(ModuleId.SHADERS).enabled)
    }

    @Test
    fun `modules are asked with the profile and the flavor of the build`() {
        val profile = TestProfiles.profile()
        registry(profile = profile, flavor = Flavor.BASE).states()

        val context = qoe.lastContext
        assertNotNull(context)
        assertEquals(profile, context!!.profile)
        assertEquals(Flavor.BASE, context.flavor)
    }
}
