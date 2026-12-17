package com.hfrc.ottnavigator.uhdextreme.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFocusTest {

    @Test
    fun `initial focus is deterministic and the graph has the thirteen nodes`() {
        assertEquals(HomeTags.LIVE, HomeFocusPolicy.INITIAL)
        assertEquals(13, HomeFocusPolicy.FOCUSABLE.size)
        assertEquals(13, HomeFocusPolicy.FOCUSABLE.distinct().size)
        assertTrue(HomeFocusPolicy.FOCUSABLE.containsAll(HomeTags.railSlots))
        assertTrue(HomeFocusPolicy.FOCUSABLE.containsAll(HomeTags.actions))
    }

    @Test
    fun `rail clamps at the edges and Home DOWN never jumps to main Live`() {
        assertNull(HomeFocusPolicy.next(HomeTags.railSlots[6], HomeFocusDirection.DOWN))
        assertNull(HomeFocusPolicy.next(HomeTags.railSlots[0], HomeFocusDirection.UP))
        assertEquals(
            HomeTags.railSlots[6],
            HomeFocusPolicy.next(HomeTags.railSlots[5], HomeFocusDirection.DOWN),
        )
        assertEquals(
            HomeTags.railSlots[5],
            HomeFocusPolicy.next(HomeTags.railSlots[6], HomeFocusDirection.UP),
        )
    }

    @Test
    fun `secondary edges are explicit no-ops and Radio DOWN has a defined target`() {
        assertNull(HomeFocusPolicy.next(HomeTags.SEARCH, HomeFocusDirection.LEFT))
        assertNull(HomeFocusPolicy.next(HomeTags.SETTINGS, HomeFocusDirection.RIGHT))
        assertEquals(HomeTags.GUIDE, HomeFocusPolicy.next(HomeTags.RADIO, HomeFocusDirection.DOWN))
        assertEquals(HomeTags.RADIO, HomeFocusPolicy.next(HomeTags.SEARCH, HomeFocusDirection.RIGHT))
        assertEquals(HomeTags.SETTINGS, HomeFocusPolicy.next(HomeTags.RADIO, HomeFocusDirection.RIGHT))
        assertEquals(HomeTags.SEARCH, HomeFocusPolicy.next(HomeTags.RADIO, HomeFocusDirection.LEFT))
    }

    @Test
    fun `main row and secondary row map by semantic column without accidental jumps`() {
        assertEquals(HomeTags.GUIDE, HomeFocusPolicy.next(HomeTags.LIVE, HomeFocusDirection.RIGHT))
        assertEquals(HomeTags.LIBRARY, HomeFocusPolicy.next(HomeTags.GUIDE, HomeFocusDirection.RIGHT))
        assertNull(HomeFocusPolicy.next(HomeTags.LIBRARY, HomeFocusDirection.RIGHT))
        assertEquals(HomeTags.SEARCH, HomeFocusPolicy.next(HomeTags.LIVE, HomeFocusDirection.DOWN))
        assertEquals(HomeTags.RADIO, HomeFocusPolicy.next(HomeTags.GUIDE, HomeFocusDirection.DOWN))
        assertEquals(HomeTags.SETTINGS, HomeFocusPolicy.next(HomeTags.LIBRARY, HomeFocusDirection.DOWN))
        assertEquals(HomeTags.LIVE, HomeFocusPolicy.next(HomeTags.SEARCH, HomeFocusDirection.UP))
        assertEquals(HomeTags.GUIDE, HomeFocusPolicy.next(HomeTags.RADIO, HomeFocusDirection.UP))
        assertEquals(HomeTags.LIBRARY, HomeFocusPolicy.next(HomeTags.SETTINGS, HomeFocusDirection.UP))
        assertEquals(HomeTags.railSlots[6], HomeFocusPolicy.next(HomeTags.LIVE, HomeFocusDirection.LEFT))
    }

    @Test
    fun `every edge target is a known node and every node is reachable from initial`() {
        val start = HomeFocusPolicy.INITIAL
        val reached = linkedSetOf(start)
        val queue = ArrayDeque<String>()
        queue.add(start)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for (direction in HomeFocusDirection.entries) {
                val next = HomeFocusPolicy.next(current, direction)
                if (next != null) {
                    assertTrue("edge from $current to $next must be known", next in HomeFocusPolicy.FOCUSABLE)
                    if (reached.add(next)) queue.add(next)
                }
            }
        }
        assertEquals(HomeFocusPolicy.FOCUSABLE.toSet(), reached)
    }

    @Test
    fun `BACK at Home never exits and restores only an available logical id`() {
        assertFalse(HomeFocusPolicy.BACK_AT_HOME_EXITS)
        assertEquals(HomeTags.GUIDE, HomeFocusPolicy.restoreTarget(HomeTags.GUIDE))
        assertEquals(HomeFocusPolicy.INITIAL, HomeFocusPolicy.restoreTarget("missing"))
        assertEquals(HomeFocusPolicy.INITIAL, HomeFocusPolicy.restoreTarget(null))
        assertEquals(
            HomeFocusPolicy.INITIAL,
            HomeFocusPolicy.restoreTarget(HomeTags.GUIDE, setOf(HomeTags.LIVE)),
        )
    }
}
