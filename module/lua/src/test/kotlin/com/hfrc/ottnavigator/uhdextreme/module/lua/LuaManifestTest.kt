package com.hfrc.ottnavigator.uhdextreme.module.lua

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The whitelist manifest schema and its fail-closed validation. */
class LuaManifestTest {

    @Test
    fun `the fixture manifest lists every script with a sha256 and declared permissions`() {
        val entries = LuaFixtures.entries()
        val byId = entries.associateBy { it.id }

        assertEquals(12, entries.size)
        assertEquals(entries.size, entries.map { it.id }.distinct().size)
        assertTrue(byId.getValue("network_allowed").permissions.network)
        assertFalse(byId.getValue("network_denied").permissions.network)
        assertTrue(byId.getValue("disk_allowed").permissions.disk)
        assertFalse(byId.getValue("disk_denied").permissions.disk)
        for (entry in entries) {
            assertTrue("sha256 of " + entry.id, Regex("[0-9a-f]{64}").matches(entry.sha256))
            assertTrue("relative file of " + entry.id, !entry.file.startsWith("/") && !entry.file.contains(".."))
        }
    }

    @Test
    fun `a manifest without a scripts array is refused`() {
        val error = runCatching { LuaManifest.parse("{\"schema\":1}") }.exceptionOrNull()
        assertTrue("expected IllegalArgumentException, got " + error, error is IllegalArgumentException)
    }

    @Test
    fun `a duplicate id is refused`() {
        val error = runCatching { LuaManifest.parse(manifest(entry("dup") + "," + entry("dup"))) }
            .exceptionOrNull()
        assertTrue("expected IllegalArgumentException, got " + error, error is IllegalArgumentException)
    }

    @Test
    fun `an unsafe file path is refused`() {
        val error = runCatching { LuaManifest.parse(manifest(entry("bad", file = "../evil.lua"))) }
            .exceptionOrNull()
        assertTrue("expected IllegalArgumentException, got " + error, error is IllegalArgumentException)
    }

    @Test
    fun `an invalid sha256 is refused`() {
        val error = runCatching { LuaManifest.parse(manifest(entry("bad", sha = "abc"))) }
            .exceptionOrNull()
        assertTrue("expected IllegalArgumentException, got " + error, error is IllegalArgumentException)
    }

    @Test
    fun `malformed JSON is refused`() {
        val error = runCatching { LuaManifest.parse("{") }.exceptionOrNull()
        assertTrue("expected IllegalArgumentException, got " + error, error is IllegalArgumentException)
    }

    private fun manifest(vararg entries: String): String =
        "{\"schema\":1,\"scripts\":[" + entries.joinToString(",") + "]}"

    private fun entry(
        id: String,
        file: String = id + ".lua",
        sha: String = "a".repeat(64),
    ): String = "{\"id\":\"" + id + "\",\"file\":\"" + file + "\",\"sha256\":\"" + sha + "\"," +
        "\"permissions\":{\"network\":false,\"disk\":false}}"
}
