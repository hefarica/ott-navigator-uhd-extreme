package com.hfrc.ottnavigator.uhdextreme.module.lua

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Architecture guard: the Lua module is pure Kotlin (no Android type, no JNI, no dependency on
 * the mpv player module), so it can ship in the base flavor without leaking an engine; the real
 * host is reported unavailable with the exact reason instead.
 */
class LuaPurityTest {

    private val sourceRoot: File = File("src/main/kotlin")

    @Test
    fun `the module main sources are pure Kotlin with no Android, JNI or mpv-player import`() {
        val files = sourceRoot.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList()
        assertTrue("expected the module sources", files.size >= 8)
        val offenders = files.flatMap { file ->
            file.readLines().withIndex().mapNotNull { (index, line) ->
                val trimmed = line.trim()
                val violation = when {
                    trimmed.startsWith("import android.") -> true
                    trimmed.startsWith("import androidx.") -> true
                    trimmed.startsWith("import com.hfrc.ottnavigator.uhdextreme.player.mpv.") -> true
                    trimmed.contains("System.loadLibrary") -> true
                    Regex("\\bexternal\\s+fun\\b").containsMatchIn(trimmed) -> true
                    else -> false
                }
                if (violation) file.name + ":" + (index + 1) + " " + trimmed else null
            }
        }

        assertEquals(emptyList<String>(), offenders)
    }

    @Test
    fun `the unavailable reason names the missing library and the resume path`() {
        val reason = UnavailableMpvBridge.REASON

        assertTrue("the reason must name libmpv.so", reason.contains("libmpv.so"))
        assertTrue("the reason must point at docs/NATIVE_ENGINE.md", reason.contains("docs/NATIVE_ENGINE.md"))
        assertTrue("the reason must name the resume sections", reason.contains("section 3"))
        assertFalse(UnavailableMpvBridge.availability.available)
        assertFalse(UnavailableMpvBridge.loadScript("safe", "print('x')"))
        assertFalse(UnavailableMpvBridge.isLoaded("safe"))
    }

    @Test
    fun `the sandbox removes every documented global`() {
        assertEquals(
            listOf("io", "os", "require", "dofile", "loadfile", "loadstring", "package", "debug"),
            LuaSandbox.REMOVED_GLOBALS,
        )
    }
}
