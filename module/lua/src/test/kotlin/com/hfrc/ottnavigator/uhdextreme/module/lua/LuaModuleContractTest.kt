package com.hfrc.ottnavigator.uhdextreme.module.lua

import com.hfrc.ottnavigator.uhdextreme.modules.Flavor
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleAvailability
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleContext
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleContract
import com.hfrc.ottnavigator.uhdextreme.modules.ModuleId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shared Module contract, availability truth and flavor gating. */
class LuaModuleContractTest {

    private class FakeEngine(var available: Boolean = true) : LuaEngine {
        var startCalls = 0
        var stopCalls = 0

        override fun availability(context: ModuleContext): ModuleAvailability = if (available) {
            ModuleAvailability.available()
        } else {
            ModuleAvailability.unavailable("test engine unavailable")
        }

        override fun start(context: ModuleContext) {
            startCalls++
        }

        override fun stop() {
            stopCalls++
        }
    }

    @Test
    fun `the module passes the shared contract template`() {
        val engine = FakeEngine()
        val module = LuaModule(engine)
        val context = LuaTestProfiles.context()

        assertEquals(emptyList<String>(), ModuleContract.verify(module, context))
        assertFalse(module.running)
        assertEquals(ModuleId.LUA, module.id)
        assertEquals("module-lua", LuaModule.MODULE_ID)
    }

    @Test
    fun `start and stop are idempotent through the engine`() {
        val engine = FakeEngine()
        val module = LuaModule(engine)
        val context = LuaTestProfiles.context()

        module.start(context)
        assertTrue(module.running)
        assertEquals(1, engine.startCalls)
        module.start(context)
        assertEquals("a second start is a no-op", 1, engine.startCalls)

        module.stop()
        assertFalse(module.running)
        assertEquals(1, engine.stopCalls)
        module.stop()
        assertEquals("a second stop is a no-op", 1, engine.stopCalls)
    }

    @Test
    fun `an unavailable engine is reported, never silently started`() {
        val engine = FakeEngine(available = false)
        val module = LuaModule(engine)
        val context = LuaTestProfiles.context()

        val availability = module.availability(context)
        assertFalse(availability.available)
        assertEquals("test engine unavailable", availability.reason)
        module.start(context)
        assertFalse(module.running)
        assertEquals(0, engine.startCalls)
        assertEquals(emptyList<String>(), ModuleContract.verify(module, context))
    }

    @Test
    fun `the real engine reports the libmpv reason`() {
        val module = LuaModule(UnavailableLuaEngine)

        val availability = module.availability(LuaTestProfiles.context())

        assertFalse(availability.available)
        val reason = availability.reason!!
        assertTrue("the reason must name libmpv.so: " + reason, reason.contains("libmpv.so"))
        assertTrue("the reason must point at the resume document", reason.contains("docs/NATIVE_ENGINE.md"))
        assertFalse(module.running)
    }

    @Test
    fun `the host reports full-flavor-only in the base flavor and available in full`() {
        val host = LuaScriptHost(LuaFixtures.repository(), FakeMpvBridge())

        val base = host.availability(LuaTestProfiles.context(Flavor.BASE))
        assertFalse(base.available)
        assertTrue("the base reason must mention the full flavor: " + base.reason, base.reason!!.contains("full flavor"))

        val full = host.availability(LuaTestProfiles.context(Flavor.FULL))
        assertTrue(full.available)
    }

    @Test
    fun `a host with the unavailable bridge stays unavailable in the full flavor`() {
        val host = LuaScriptHost(LuaFixtures.repository(), UnavailableMpvBridge)
        val full = host.availability(LuaTestProfiles.context(Flavor.FULL))

        assertFalse(full.available)
        assertTrue(full.reason!!.contains("libmpv.so"))
        val module = LuaModule(host)
        assertEquals(emptyList<String>(), ModuleContract.verify(module, LuaTestProfiles.context(Flavor.FULL)))
    }
}
