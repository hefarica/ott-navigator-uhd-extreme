package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.net.EpgListing
import org.junit.Assert.*
import org.junit.Test

class GuideLogicTest {
    private val now = 1_800_000_000L
    private fun programme(from: Long, to: Long) = EpgListing(
        "$from","guide","Deportes","es","","","","canal",from.toString(),to.toString()
    )
    @Test fun hourPagingIsBoundedAndUsesAbsoluteTime() {
        assertEquals(-12, GuideLogic.hour(-12, -1))
        assertEquals(12, GuideLogic.hour(11, 6))
        assertEquals(now + 43200, GuideLogic.pivot(now, 18))
        assertEquals(now - 3600, GuideLogic.pivot(now, -1))
        assertTrue(GuideLogic.overlap(programme(now-50000, now-43199), now))
        assertFalse(GuideLogic.overlap(programme(now-50000, now-43200), now))
        assertFalse(GuideLogic.overlap(programme(now+43201, now+48000), now))
        assertFalse(GuideLogic.overlap(programme(now, now-1), now))
    }
    @Test fun picksCurrentThenNextAcrossHolesAndEndOfTable() {
        val items = listOf(programme(now-30,now+30), programme(now+180,now+360),programme((now+360)*1000,(now+720)*1000))
        assertEquals(0,GuideLogic.pick(items,now))
        assertEquals(1,GuideLogic.pick(items,now+30))
        assertEquals(2,GuideLogic.pick(items,now+360))
        assertEquals(2,GuideLogic.pick(items,now+999))
        assertEquals(0,GuideLogic.pick(emptyList(),now))
    }
    @Test fun archiveRequiresAdvertisedRightsAndCompletedProgramme() {
        assertNull(GuideLogic.replayError(1,programme(now-120,now),now))
        assertNotNull(GuideLogic.replayError(0,programme(now-120,now),now))
        assertNotNull(GuideLogic.replayError(1,programme(now-120,now+1),now))
        assertNotNull(GuideLogic.replayError(1,programme(now-86401,now-85500),now))
        assertNotNull(GuideLogic.replayError(1,programme(now,now-50),now))
    }
    @Test fun diagnosticsNeverEchoUnknownExceptions() {
        assertFalse(GuideLogic.cause("sensitive detail").contains("sensitive"))
        assertNotEquals(GuideLogic.cause("timeout"),GuideLogic.cause("no_channels"))
        assertEquals("Sin fuente",GuideLogic.source("private location"))
    }
}
