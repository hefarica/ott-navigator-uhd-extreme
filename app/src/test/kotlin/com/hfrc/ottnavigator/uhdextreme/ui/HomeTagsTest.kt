package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeTagsTest {

    @Test
    fun `contract exposes exactly the 38 measured tags`() {
        assertEquals(38, HomeTags.all.size)
        assertEquals(38, HomeTags.all.distinct().size)
    }

    @Test
    fun `six actions keep their measured order and labels`() {
        assertEquals(
            listOf(
                "uhd_home_live",
                "uhd_home_guide",
                "uhd_home_library",
                "uhd_home_search",
                "uhd_home_radio",
                "uhd_home_settings",
            ),
            HomeTags.actions,
        )
    }

    @Test
    fun `rail slots and icons are paired one to seven`() {
        assertEquals(7, HomeTags.railSlots.size)
        assertEquals(7, HomeTags.railIcons.size)
        (1..7).forEach { i ->
            assertTrue(HomeTags.railSlots.contains("uhd_home_rail_slot_$i"))
            assertTrue(HomeTags.railIcons.contains("uhd_home_rail_icon_$i"))
        }
    }

    @Test
    fun `each action has exactly one label and one icon tag`() {
        assertEquals(6, HomeTags.actionLabels.size)
        assertEquals(6, HomeTags.actionIcons.size)
        HomeTags.actions.forEach { action ->
            assertTrue(HomeTags.actionLabels.contains("${action}_label"))
            assertTrue(HomeTags.actionIcons.contains("${action}_icon"))
        }
    }
}
