package com.hfrc.ottnavigator.uhdextreme.mechanics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The no-regression guard: one test per screen, per settings section, per row and per
 * setting, all of it taken from [FeatureInventory], which `tools/gen_inventory.py`
 * generates by reading the running prototype.
 *
 * This file is deliberately NOT generated. The inventory says what exists; this says what
 * "still works" has to mean, and those are different questions. If a screen, a section, a
 * row or a setting disappears from the prototype, the generated inventory shrinks and the
 * counts asserted below stop matching, which fails here.
 *
 * A passing suite means the shape survived. It does not mean behaviour survived: that is
 * what the five screenshots in `shots/` are for.
 */
class FeatureInventoryTest {

    private val expectedScreens = 5
    private val expectedSections = 14
    private val expectedSettings = 63
    private val expectedRows = 70

    // ------------------------------------------------------------------ screens

    @Test
    fun `the five screens are present and in the order the baseline recorded`() {
        assertEquals("screens", expectedScreens, FeatureInventory.screens.size)
        assertEquals(
            "screen order",
            listOf("channels", "guide", "player", "settings", "director"),
            FeatureInventory.screens,
        )
    }

    @Test
    fun `every screen has a name the launcher accepts`() {
        val bad = FeatureInventory.screens.filter { it.isBlank() || it != it.trim().lowercase() }
        assertEquals("screens that are not plain lowercase names", emptyList<String>(), bad)
    }

    @Test
    fun `no screen is listed twice`() {
        assertEquals(
            "duplicate screens",
            FeatureInventory.screens.size,
            FeatureInventory.screens.distinct().size,
        )
    }

    // ------------------------------------------------------------------ sections

    @Test
    fun `the settings sections are present and in order`() {
        assertEquals("sections", expectedSections, FeatureInventory.sections.size)
        // Append-only: the original six keep their places, the block-1 sections follow.
        assertEquals(
            "section order",
            listOf(
                "Player",
                "Lists & categories",
                "Guide",
                "Quality engine (MAXQ)",
                "Quality director",
                "Device & about",
                "Provider",
                "Home screen",
                "Visual style",
                "Controls",
                "Media library",
                "Parental",
                "Provider data",
                "Recordings",
            ),
            FeatureInventory.sections.map { it.name },
        )
    }

    @Test
    fun `no section is empty, so no submenu is a dead end`() {
        val empty = FeatureInventory.sections.filter { it.rows.isEmpty() }.map { it.name }
        assertEquals("sections with no rows", emptyList<String>(), empty)
    }

    @Test
    fun `the rows add up to the number the baseline counted`() {
        assertEquals("rows", expectedRows, FeatureInventory.sections.sumOf { it.rows.size })
    }

    @Test
    fun `no two rows in a section share a label`() {
        for (section in FeatureInventory.sections) {
            assertEquals(
                "duplicate rows in " + section.name,
                section.rows.size,
                section.rows.distinct().size,
            )
        }
    }

    // ------------------------------------------------------------------ settings

    @Test
    fun `every setting from the prototype is in the inventory`() {
        assertEquals("settings", expectedSettings, FeatureInventory.settings.size)
        val bad = FeatureInventory.settings.filter { it.name.isBlank() }.map { it.name }
        assertEquals("settings with no name", emptyList<String>(), bad)
    }

    @Test
    fun `no setting is declared twice`() {
        assertEquals(
            "duplicate settings",
            FeatureInventory.settings.size,
            FeatureInventory.settings.map { it.name }.distinct().size,
        )
    }

    @Test
    fun `every setting name is lower snake case`() {
        val pattern = Regex("^[a-z][a-z0-9_]*$")
        val bad = FeatureInventory.settings.map { it.name }.filter { !pattern.matches(it) }
        assertEquals("settings not in snake case", emptyList<String>(), bad)
    }

    @Test
    fun `every setting type is one we know how to validate`() {
        val known = setOf("bool", "int", "float", "text", "list")
        val bad = FeatureInventory.settings
            .filter { it.type !in known }
            .map { it.name + " -> " + it.type }
        assertEquals("settings with an unknown type", emptyList<String>(), bad)
    }

    @Test
    fun `every default really has the type it claims`() {
        val bad = mutableListOf<String>()
        for (setting in FeatureInventory.settings) {
            val ok = when (setting.type) {
                "bool" -> setting.default == "true" || setting.default == "false"
                "int" -> setting.default.toIntOrNull() != null
                "float" -> setting.default.toDoubleOrNull() != null
                "list" -> setting.default.isNotBlank()
                else -> setting.default.isNotBlank()
            }
            if (!ok) bad += setting.name + " claims " + setting.type + " but holds '" + setting.default + "'"
        }
        assertEquals("defaults of the wrong type", emptyList<String>(), bad)
    }

    @Test
    fun `every setting has a default, so none starts undefined`() {
        val empty = FeatureInventory.settings.filter { it.default.isEmpty() }.map { it.name }
        assertEquals("settings with no default", emptyList<String>(), empty)
    }

    // ------------------------------------------------------------------ coverage

    @Test
    fun `the inventory covers more rows than settings, because actions are rows too`() {
        // Rows are what a person can press; settings are what gets stored. The extra rows
        // are the one-shot actions (reset, about, provider login) that persist nothing.
        val rows = FeatureInventory.sections.sumOf { it.rows.size }
        assertTrue(
            "expected more rows ($rows) than settings (" + FeatureInventory.settings.size + ")",
            rows > FeatureInventory.settings.size,
        )
    }
}
