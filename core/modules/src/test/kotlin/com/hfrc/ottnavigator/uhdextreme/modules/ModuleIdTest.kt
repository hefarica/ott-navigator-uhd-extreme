package com.hfrc.ottnavigator.uhdextreme.modules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The stable module identity: wire ids, wire lookup, heavy / flavor classification. */
class ModuleIdTest {

    @Test
    fun `the nine planned module ids are stable and in the documented order`() {
        assertEquals(
            listOf("SHADERS", "VVC", "LUA", "LL", "QOE_API", "QOE_OTEL", "QOE_CONVIVA", "MPV_ENGINE", "INGESTION"),
            ModuleId.entries.map { it.name },
        )
    }

    @Test
    fun `every wire id is unique and resolves back to its module`() {
        val wires = ModuleId.entries.map { it.wire }
        assertEquals(wires.size, wires.distinct().size)
        for (id in ModuleId.entries) {
            assertEquals(id, ModuleId.fromWire(id.wire))
        }
        assertNull(ModuleId.fromWire("a-module-from-the-future"))
    }

    @Test
    fun `only the mpv engine and the conviva sink are full-flavor only`() {
        assertEquals(
            listOf(ModuleId.QOE_CONVIVA, ModuleId.MPV_ENGINE),
            ModuleId.entries.filter { it.fullFlavorOnly },
        )
    }

    @Test
    fun `every heavy module defaults to disabled and every light module to enabled`() {
        for (id in ModuleId.entries) {
            assertEquals(id.wire, id.defaultEnabled, !id.heavy)
        }
        assertFalse("shaders must be opt-in", ModuleId.SHADERS.defaultEnabled)
        assertFalse("vvc must be opt-in", ModuleId.VVC.defaultEnabled)
        assertFalse("lua must be opt-in", ModuleId.LUA.defaultEnabled)
        assertFalse("ll must be opt-in", ModuleId.LL.defaultEnabled)
        assertFalse("conviva must be opt-in", ModuleId.QOE_CONVIVA.defaultEnabled)
        assertFalse("mpv must be opt-in", ModuleId.MPV_ENGINE.defaultEnabled)
        assertTrue("the qoe api is not heavy", ModuleId.QOE_API.defaultEnabled)
        assertTrue("otel is not heavy", ModuleId.QOE_OTEL.defaultEnabled)
        assertTrue("ingestion is not heavy", ModuleId.INGESTION.defaultEnabled)
    }

    @Test
    fun `the wire ids match the module ids the Gradle wiring already declares`() {
        assertEquals("module-shaders", ModuleId.SHADERS.wire)
        assertEquals("module-vvc", ModuleId.VVC.wire)
        assertEquals("module-lua", ModuleId.LUA.wire)
        assertEquals("module-ll", ModuleId.LL.wire)
        assertEquals("qoe-api", ModuleId.QOE_API.wire)
        assertEquals("qoe-otel", ModuleId.QOE_OTEL.wire)
        assertEquals("qoe-conviva", ModuleId.QOE_CONVIVA.wire)
        assertEquals("player-mpv", ModuleId.MPV_ENGINE.wire)
        assertEquals("core-net", ModuleId.INGESTION.wire)
    }
}
