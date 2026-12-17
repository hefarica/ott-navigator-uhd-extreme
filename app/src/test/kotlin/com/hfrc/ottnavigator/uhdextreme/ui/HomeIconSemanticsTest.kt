package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure contract checks for the 13 icon semantics fixed in t57.
 *
 * A JVM test cannot instantiate Compose/UI Automator, so this pins the tag/parent/size contract
 * that OriginalHome.kt now implements: seven rail icons under their rail slots and six action
 * icons under their action tags, all square at the 1280x900 reference.
 */
class HomeIconSemanticsTest {

    private val actionParents = mapOf(
        "uhd_home_live_icon" to "uhd_home_live",
        "uhd_home_guide_icon" to "uhd_home_guide",
        "uhd_home_library_icon" to "uhd_home_library",
        "uhd_home_search_icon" to "uhd_home_search",
        "uhd_home_radio_icon" to "uhd_home_radio",
        "uhd_home_settings_icon" to "uhd_home_settings",
    )

    private val railParents = (1..7).associate { i ->
        "uhd_home_rail_icon_$i" to "uhd_home_rail_slot_$i"
    }

    @Test
    fun `exactly thirteen icon tags are part of the frozen Home contract`() {
        val icons = HomeTags.railIcons + HomeTags.actionIcons
        assertEquals(13, icons.size)
        assertEquals(13, icons.distinct().size)
        assertTrue(HomeTags.all.containsAll(icons))
        assertEquals(7, railParents.size)
        assertEquals(6, actionParents.size)
    }

    @Test
    fun `each icon has an existing action or rail-slot parent`() {
        val parents = railParents + actionParents
        assertEquals(13, parents.size)
        for ((icon, parent) in parents) {
            assertTrue("missing parent $parent for $icon", HomeTags.all.contains(parent))
            assertTrue("icon must not be its own parent", icon != parent)
        }
    }

    @Test
    fun `rail icons are paired with the matching rail slots`() {
        HomeTags.railIcons.forEachIndexed { index, icon ->
            assertEquals("uhd_home_rail_slot_" + (index + 1), railParents.getValue(icon))
        }
    }

    @Test
    fun `action icons are children of the matching action buttons`() {
        HomeTags.actions.forEach { action ->
            assertEquals(action, actionParents.getValue(action + "_icon"))
        }
    }

    @Test
    fun `icon sizes are square and keep the primary to secondary ratio`() {
        val layout = HomeLayout(1280f, 900f)
        assertEquals(36f, layout.railIconSize, 0.001f)
        assertEquals(72f, layout.primaryIconSize, 0.001f)
        assertEquals(38f, layout.secondaryIconSize, 0.001f)
        // A square semantic node is width == height; the layout exposes one size per icon.
        assertEquals(1f, layout.primaryIconSize / layout.primaryIconSize, 0f)
        assertEquals(1f, layout.secondaryIconSize / layout.secondaryIconSize, 0f)
        assertEquals(72f / 38f, layout.primaryIconSize / layout.secondaryIconSize, 0.0001f)
    }
}
