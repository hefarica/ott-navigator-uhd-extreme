package com.hfrc.ottnavigator.uhdextreme.ui
import com.hfrc.ottnavigator.uhdextreme.net.*
import org.junit.Assert.*
import org.junit.Test

class CrystalCatalogTest {
    private fun channel(id: Int) = XtreamLiveStream(id,"Canal $id","live",id,"","","","51","",0,"",0,listOf("2","51"))
    @Test fun preservesCompleteLineupAndSecondaryMembership() {
        val input = (1..26169).map(::channel)
        val catalog = CrystalCatalog((1..60).map { XtreamCategory(it.toString(),"Grupo $it",0) },input + input[0])
        assertEquals(26169,catalog.all.size)
        assertEquals(2,catalog.groups.size)
        assertTrue(catalog.groups.all { it.streams.size==26169 })
        assertEquals(26169,catalog.groups.last().streams.last().streamId)
        assertEquals(listOf(20,1),catalog.resolve(listOf(20,30000,1)).map { it.streamId })
    }
    @Test fun cannotWalkOutOfVisibleWindow() {
        assertTrue(indexWindow(0,0,10).isEmpty())
        assertEquals(0..9,indexWindow(0,100,10))
        assertEquals(90..99,indexWindow(99,100,10))
        assertTrue(14005 in indexWindow(14005,26169,10))
    }
    @Test fun epgUsesRealProgramDates() {
        val e=EpgListing("1","1","Fútbol","es","","","","1","1797168000","1797172000")
        assertTrue(e.isCurrent(1797168010))
        assertTrue(e.recentlyStarted(1797168010))
        assertFalse(e.recentlyStarted(1797170001))
        assertFalse(e.isCurrent(1797172000))
        assertFalse(e.copy(startTimestamp="").isCurrent(1797168010))
        assertEquals(1797168000L,epgSeconds("1797168000000"))
    }
}
