package com.hfrc.ottnavigator.uhdextreme.mechanics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Keeps the contract honest: the numbers live in Mechanics.kt and nowhere else,
 * and every name is declared exactly once.
 */
class ArchitectureTest {

    private val root: File = File(
        System.getProperty("port.src.root") ?: "core/mechanics/src/main/kotlin")

    private fun mechanicsFile(): File =
        File(root, "com/hfrc/ottnavigator/uhdextreme/mechanics/Mechanics.kt")

    @Test
    fun `the source tree is where we think it is`() {
        assertTrue("missing " + mechanicsFile().absolutePath, mechanicsFile().isFile)
    }

    @Test
    fun `every name is declared once`() {
        val decls = Regex("const val (\\w+):")
            .findAll(mechanicsFile().readText())
            .map { it.groupValues[1] }.toList()
        assertEquals("declaration count", 185, decls.size)
        assertEquals("duplicate names", decls.size, decls.distinct().size)
    }

    @Test
    fun `no mechanics number is repeated outside the contract`() {
        val offenders = mutableListOf<String>()
        val mech = mechanicsFile().canonicalFile
        val literals = listOf("5000", "3400", "2400", "1700", "1200", "1800", "3500", "6500", "9000", "11000", "18000", "24000", "60", "12", "3", "6", "4", "3", "800", "0.85", "1.4", "1.0", "20", "78", "0.55", "6", "0.9", "40", "20", "4", "1.5", "0.6", "30", "0.85", "2", "500", "5", "3.0", "0.35", "50", "2", "120", "24", "5", "8", "1000", "275", "100", "8", "1000", "-1.0", "720", "1080", "1440", "2160", "4320", "215", "1048576", "1024", "10", "1.0", "1", "5", "8", "-1", "-2", "0", "1", "2", "-1", "8", "1", "3", "1", "1920", "1080", "30", "2048", "4096", "32", "48", "64", "90", "30", "15", "4096", "8", "1048576", "90", "1", "15000", "21", "28", "1", "2", "4", "1920", "1080", "60", "7200", "60", "30", "21", "36", "120", "0.95", "0.9", "2500", "9000", "0.97", "1.03", "6000", "250")
        root.walkTopDown().filter { it.isFile && it.name.endsWith(".kt") }
            .filter { it.canonicalFile != mech }.forEach { f ->
                val text = f.readText()
                for (lit in literals) {
                    val rx = Regex("(?<![\\w.])" + Regex.escape(lit) + "(?![\\w.])")
                    if (rx.containsMatchIn(text)) offenders += f.name + " -> " + lit
                }
            }
        assertEquals("literals duplicated outside Mechanics.kt", emptyList<String>(), offenders)
    }
}
