package com.hfrc.ottnavigator.uhdextreme.module.lua

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The host: whitelist + hash verification before anything reaches the bridge; rejection is
 * logged and the script is never executed (the fake bridge records every load attempt).
 */
class LuaScriptHostTest {

    private fun host(
        bridge: LuaBridge = FakeMpvBridge(),
        repository: ScriptRepository = LuaFixtures.repository(),
        watchdog: LuaWatchdog = LuaWatchdog(),
        log: MutableList<String> = mutableListOf(),
    ): LuaScriptHost = LuaScriptHost(repository, bridge, watchdog, log::add)

    @Test
    fun `the safe script loads with the sandbox prelude composed in front`() {
        val bridge = FakeMpvBridge()
        val logs = mutableListOf<String>()
        val host = host(bridge = bridge, log = logs)

        val result = host.load("safe")

        assertEquals(ScriptLoadResult.Loaded("safe"), result)
        val source = bridge.loaded.getValue("safe")
        assertTrue("the prelude must come first", source.startsWith("-- UHD Extreme Lua sandbox prelude"))
        assertTrue(source.contains("io = nil"))
        assertTrue(source.contains("mp.command = function"))
        assertTrue("the user script must follow the prelude", source.contains("mp.observe_property"))
        assertEquals(ScriptState.LOADED, host.status("safe")?.state)
        assertTrue(logs.any { it.contains("loaded 'safe'") })
    }

    @Test
    fun `every malicious fixture is rejected by the static scan before the bridge`() {
        val bridge = FakeMpvBridge()
        val logs = mutableListOf<String>()
        val host = host(bridge = bridge, log = logs)

        for (id in listOf("io_open", "os_execute", "dofile_use", "require_use", "loadfile_use")) {
            val result = host.load(id)
            assertTrue("expected a rejection for " + id, result is ScriptLoadResult.Rejected)
            assertTrue(
                "the rejection of " + id + " must name the static scan: " + result,
                (result as ScriptLoadResult.Rejected).reason.contains("static scan rejected"),
            )
            assertEquals("script " + id + " must not reach the bridge", ScriptState.REJECTED, host.status(id)?.state)
        }
        assertTrue("the bridge must not receive any malicious script", bridge.loaded.isEmpty())
        assertTrue(logs.any { it.contains("rejected 'io_open'") })
    }

    @Test
    fun `a missing script file is rejected and logged`() {
        val bridge = FakeMpvBridge()
        val logs = mutableListOf<String>()
        val host = host(bridge = bridge, log = logs)

        val result = host.load("missing")

        assertTrue(result is ScriptLoadResult.Rejected)
        assertTrue((result as ScriptLoadResult.Rejected).reason.contains("missing script file"))
        assertTrue(bridge.loaded.isEmpty())
        assertTrue(logs.any { it.contains("missing script file") })
    }

    @Test
    fun `an unknown id is rejected`() {
        val result = host().load("not-in-the-manifest")
        assertTrue(result is ScriptLoadResult.Rejected)
        assertTrue((result as ScriptLoadResult.Rejected).reason.contains("not listed"))
    }

    @Test
    fun `a hash mismatch is rejected and the script is never executed`() {
        val temp = LuaFixtures.copyToTemp()
        File(temp, "safe.lua").appendText("\n-- tampered after the manifest was written\n")
        val bridge = FakeMpvBridge()
        val logs = mutableListOf<String>()
        val host = LuaScriptHost(DirectoryScriptRepository(temp), bridge, LuaWatchdog(), logs::add)

        val result = host.load("safe")

        assertTrue(result is ScriptLoadResult.Rejected)
        val reason = (result as ScriptLoadResult.Rejected).reason
        assertTrue("the reason must name the hash mismatch: " + reason, reason.contains("sha256 mismatch"))
        assertTrue(bridge.loaded.isEmpty())
        assertTrue(logs.any { it.contains("sha256 mismatch") })
    }

    @Test
    fun `a bridge refusal is rejected`() {
        val result = host(bridge = FakeMpvBridge(acceptLoads = false)).load("safe")
        assertTrue(result is ScriptLoadResult.Rejected)
        assertTrue((result as ScriptLoadResult.Rejected).reason.contains("bridge refused"))
    }

    @Test
    fun `the unavailable real bridge reports the libmpv reason and loads nothing`() {
        val host = host(bridge = UnavailableMpvBridge)

        val result = host.load("safe")

        assertTrue(result is ScriptLoadResult.Unavailable)
        val reason = (result as ScriptLoadResult.Unavailable).reason
        assertTrue("the reason must name libmpv.so: " + reason, reason.contains("libmpv.so"))
        assertTrue("the reason must point at NATIVE_ENGINE.md", reason.contains("NATIVE_ENGINE.md"))
        assertFalse(host.isLoaded("safe"))
    }

    @Test
    fun `unload and reload transition through the documented states`() {
        val bridge = FakeMpvBridge()
        val host = host(bridge = bridge)
        host.load("safe")

        host.unload("safe")
        assertEquals(ScriptState.UNLOADED, host.status("safe")?.state)
        assertFalse(host.isLoaded("safe"))
        assertTrue(bridge.loaded.isEmpty())

        assertEquals(ScriptLoadResult.Loaded("safe"), host.reload("safe"))
        assertEquals(ScriptState.LOADED, host.status("safe")?.state)
        assertTrue(bridge.isLoaded("safe"))
    }

    @Test
    fun `a bad manifest is refused and nothing is listed`() {
        val badRepository = object : ScriptRepository {
            override fun manifest(): String = "{\"schema\":1}"
            override fun read(relativeFile: String): ByteArray? = null
        }
        val logs = mutableListOf<String>()
        val host = LuaScriptHost(badRepository, FakeMpvBridge(), LuaWatchdog(), logs::add)

        assertTrue(host.manifestEntries().isEmpty())
        assertTrue("the manifest error must be recorded", !host.manifestError.isNullOrBlank())
        assertTrue(host.load("safe") is ScriptLoadResult.Rejected)
        assertTrue(logs.any { it.contains("invalid scripts/index.json") })
    }

    @Test
    fun `reloading the manifest unloads what was loaded`() {
        val bridge = FakeMpvBridge()
        val host = host(bridge = bridge)
        host.load("safe")

        host.reloadManifest()

        assertTrue(bridge.loaded.isEmpty())
        assertEquals(ScriptState.DISCOVERED, host.status("safe")?.state)
    }

    @Test
    fun `runGuarded refuses to run a script that is not loaded`() {
        val result = host().runGuarded("safe") { }

        assertTrue(result is GuardedCallbackResult.NotLoaded)
    }
}
