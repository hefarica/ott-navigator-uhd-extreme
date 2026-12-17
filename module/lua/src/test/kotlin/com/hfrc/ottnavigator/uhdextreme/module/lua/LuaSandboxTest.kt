package com.hfrc.ottnavigator.uhdextreme.module.lua

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The static scan and the generated command wall: denied unless declared, fail closed. */
class LuaSandboxTest {

    @Test
    fun `the static scan rejects each forbidden-API fixture`() {
        val expected = mapOf(
            "io_open" to "io_access",
            "os_execute" to "os_access",
            "dofile_use" to "dofile_call",
            "require_use" to "require_call",
            "loadfile_use" to "loadfile_call",
        )
        for ((id, rule) in expected) {
            val violations = ScriptScanner.scan(LuaFixtures.text(id + ".lua"))
            assertTrue(
                "expected a " + rule + " violation for " + id + ", got " + violations,
                violations.any { it.ruleId == rule },
            )
        }
        assertEquals(emptyList<ScanViolation>(), ScriptScanner.scan(LuaFixtures.text("safe.lua")))
        assertEquals(emptyList<ScanViolation>(), ScriptScanner.scan(LuaFixtures.text("network_allowed.lua")))
        assertTrue(
            ScriptScanner.ruleIds.containsAll(
                listOf("io_access", "os_access", "require_call", "dofile_call", "loadfile_call"),
            ),
        )
    }

    @Test
    fun `the command wall grants and denies network`() {
        val url = listOf("http://127.0.0.1:8080/stream.m3u8")

        assertEquals(
            CommandDecision.Allowed,
            CommandPolicy.evaluate("loadfile", url, ScriptPermissions(network = true)),
        )
        val denied = CommandPolicy.evaluate("loadfile", url, ScriptPermissions.NONE)
        assertTrue(denied is CommandDecision.Denied)
        assertTrue((denied as CommandDecision.Denied).reason.contains("network"))
        assertTrue(CommandPolicy.evaluate("http", listOf("x"), ScriptPermissions.NONE) is CommandDecision.Denied)
        assertTrue(
            CommandPolicy.evaluate("http", listOf("x"), ScriptPermissions(network = true)) is CommandDecision.Allowed,
        )
    }

    @Test
    fun `the command wall grants and denies disk`() {
        val args = listOf("/tmp/shot.png")

        assertTrue(
            CommandPolicy.evaluate("screenshot-to-file", args, ScriptPermissions(disk = true)) is CommandDecision.Allowed,
        )
        val denied = CommandPolicy.evaluate("screenshot-to-file", args, ScriptPermissions.NONE)
        assertTrue(denied is CommandDecision.Denied)
        assertTrue((denied as CommandDecision.Denied).reason.contains("disk"))
        assertTrue(CommandPolicy.evaluate("loadfile", listOf("/tmp/a.mkv"), ScriptPermissions.NONE) is CommandDecision.Denied)
        assertTrue(
            CommandPolicy.evaluate("loadfile", listOf("/tmp/a.mkv"), ScriptPermissions(disk = true)) is CommandDecision.Allowed,
        )
        assertTrue(CommandPolicy.evaluate("playlist-next", emptyList(), ScriptPermissions.NONE) is CommandDecision.Allowed)
    }

    @Test
    fun `the prelude removes the dangerous globals and carries every command rule`() {
        val prelude = LuaSandbox.prelude(ScriptPermissions(network = true, disk = true))

        for (global in LuaSandbox.REMOVED_GLOBALS) {
            assertTrue("global " + global + " must be removed", prelude.contains(global + " = nil"))
        }
        for (rule in CommandPolicy.rules) {
            assertTrue(
                "rule " + rule.command + " must be in the prelude",
                prelude.contains("command = \"" + rule.command + "\""),
            )
            assertTrue(
                "the local permission of " + rule.command + " must be in the prelude",
                prelude.contains("localPermission = \"" + rule.localRequirement.name.lowercase() + "\""),
            )
        }
        assertTrue(prelude.contains("network = true"))
        assertTrue(prelude.contains("mp.command = function"))
        assertTrue(prelude.contains("mp.command_native = function"))
    }

    @Test
    fun `the prelude reflects the declared permissions`() {
        assertTrue(LuaSandbox.prelude(ScriptPermissions.NONE).contains("network = false"))
        assertTrue(LuaSandbox.prelude(ScriptPermissions.NONE).contains("disk = false"))
        assertTrue(LuaSandbox.prelude(ScriptPermissions(disk = true)).contains("disk = true"))
    }

    @Test
    fun `compose puts the prelude before the user script`() {
        val composed = LuaSandbox.compose(ScriptPermissions.NONE, "print('x')")

        assertTrue(composed.startsWith("-- UHD Extreme Lua sandbox prelude"))
        assertTrue(composed.endsWith("print('x')"))
    }
}
