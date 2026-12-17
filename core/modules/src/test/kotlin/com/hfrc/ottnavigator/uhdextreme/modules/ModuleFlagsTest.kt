package com.hfrc.ottnavigator.uhdextreme.modules

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream

/**
 * The module-flag persistence contract: heavy modules off by default, defaults filled on read,
 * unknown ids dropped, and a round-trip through both the canonical text form and Java
 * serialization.
 */
class ModuleFlagsTest {

    @Test
    fun `the default map holds every planned module`() {
        val defaults = ModuleFlags.defaults()

        assertEquals(ModuleId.entries.size, defaults.size)
        for (id in ModuleId.entries) {
            assertEquals("default for " + id.wire, id.defaultEnabled, defaults.getValue(id.wire))
        }
    }

    @Test
    fun `resolve fills absent ids with defaults and drops unknown ids`() {
        val resolved = ModuleFlags.resolve(
            mapOf(
                ModuleId.VVC.wire to true,
                ModuleId.LUA.wire to false,
                "a-module-from-the-future" to true,
            ),
        )

        assertEquals(true, resolved.getValue(ModuleId.VVC.wire))
        assertEquals(false, resolved.getValue(ModuleId.LUA.wire))
        assertEquals("absent id keeps its default", true, resolved.getValue(ModuleId.QOE_API.wire))
        assertFalse("unknown ids must be dropped", resolved.containsKey("a-module-from-the-future"))
        assertEquals(ModuleId.entries.size, resolved.size)
    }

    @Test
    fun `the canonical text form round-trips`() {
        val flags = ModuleFlags.resolve(
            mapOf(
                ModuleId.LUA.wire to true,
                ModuleId.QOE_CONVIVA.wire to true,
                ModuleId.SHADERS.wire to false,
            ),
        )

        val encoded = ModuleFlags.encode(flags)
        assertEquals(flags, ModuleFlags.decode(encoded))
        assertEquals(flags, ModuleFlags.resolve(ModuleFlags.decode(encoded)))
    }

    @Test
    fun `an empty text form decodes to an empty map`() {
        assertEquals(emptyMap<String, Boolean>(), ModuleFlags.decode(""))
    }

    @Test
    fun `a malformed text form is refused, not guessed`() {
        assertTrue(
            "a non-boolean value must be refused",
            runCatching { ModuleFlags.decode("module-lua=maybe") }.exceptionOrNull() is IllegalArgumentException,
        )
        assertNotNull(
            "an entry without '=' must be refused",
            runCatching { ModuleFlags.decode("module-lua") }.exceptionOrNull(),
        )
    }

    @Test
    fun `the flag map survives Java serialization`() {
        val flags = ModuleFlags.resolve(mapOf(ModuleId.VVC.wire to true))

        val bytes = ByteArrayOutputStream().use { out ->
            ObjectOutputStream(out).use { it.writeObject(flags) }
            out.toByteArray()
        }
        @Suppress("UNCHECKED_CAST")
        val back = ObjectInputStream(ByteArrayInputStream(bytes)).use { it.readObject() } as Map<String, Boolean>

        assertEquals(flags, back)
    }

    @Test
    fun `a DeviceProfile round-trips the flags through the flag store`() {
        val flags = mapOf(ModuleId.VVC.wire to true, ModuleId.MPV_ENGINE.wire to false)
        val profile = TestProfiles.profile(moduleFlags = flags)
        val store = InMemoryModuleFlagStore()

        store.write(profile.moduleFlags)
        val restored = TestProfiles.profile(moduleFlags = store.read())

        assertEquals(store.read(), restored.moduleFlags)
        assertEquals(true, restored.moduleFlags.getValue(ModuleId.VVC.wire))
        assertEquals(false, restored.moduleFlags.getValue(ModuleId.MPV_ENGINE.wire))
        assertEquals("a heavy module absent from the stored map stays off", false, restored.moduleFlags.getValue(ModuleId.SHADERS.wire))
    }

    @Test
    fun `an empty profile flag map resolves to the defaults`() {
        val resolved = ModuleFlags.resolve(TestProfiles.profile().moduleFlags)

        assertEquals(ModuleFlags.defaults(), resolved)
    }
}
