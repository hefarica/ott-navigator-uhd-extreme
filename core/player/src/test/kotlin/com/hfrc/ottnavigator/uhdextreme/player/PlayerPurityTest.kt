package com.hfrc.ottnavigator.uhdextreme.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Architecture guard for the player contract: it must stay plain Kotlin/JVM, and the fallback
 * policy value must live in the mechanics contract instead of being repeated here.
 */
class PlayerPurityTest {

    private val sourceRoot: File = File("src/main/kotlin")

    private fun sources(): List<File> {
        assertTrue("missing " + sourceRoot.absolutePath, sourceRoot.isDirectory)
        return sourceRoot.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }.toList()
    }

    @Test
    fun `the player contract imports no Android type`() {
        val offenders = sources().flatMap { file ->
            file.readLines().withIndex().mapNotNull { (index, line) ->
                val trimmed = line.trim()
                val androidImport = trimmed.startsWith("import android.") ||
                    trimmed.startsWith("import androidx.") ||
                    trimmed.startsWith("import com.google.android.")
                if (androidImport) file.name + ":" + (index + 1) + " " + trimmed else null
            }
        }

        assertEquals(emptyList<String>(), offenders)
    }

    @Test
    fun `the fallback policy value is not repeated outside the mechanics contract`() {
        val threshold = com.hfrc.ottnavigator.uhdextreme.mechanics.Mechanics.Player.engine_fallback_failures
        val literal = Regex("(?<![\\w.])" + threshold + "(?![\\w.])")
        val offenders = sources().flatMap { file ->
            file.readLines().withIndex().mapNotNull { (index, line) ->
                if (literal.containsMatchIn(line)) file.name + ":" + (index + 1) + " " + line.trim() else null
            }
        }

        assertEquals("the threshold must come from Mechanics", emptyList<String>(), offenders)
    }
}
