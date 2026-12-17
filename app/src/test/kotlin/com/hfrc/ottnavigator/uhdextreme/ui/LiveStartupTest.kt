package com.hfrc.ottnavigator.uhdextreme.ui

import com.hfrc.ottnavigator.uhdextreme.ingest.CatalogSnapshot
import com.hfrc.ottnavigator.uhdextreme.net.XtreamCategory
import com.hfrc.ottnavigator.uhdextreme.net.XtreamLiveStream
import com.hfrc.ottnavigator.uhdextreme.playback.LiveReserve
import org.junit.Assert.*
import org.junit.Test

class LiveStartupTest {
    @Test fun cacheAuthenticatesAndExpires() {
        val key = ByteArray(32) { it.toByte() }
        val item = XtreamLiveStream(1,"Fútbol","live",7,"","","","3","",1,"private",2,listOf("2","3"))
        val snapshot = CatalogSnapshot(listOf(XtreamCategory("3","Deporte",0)),listOf(item),500L)
        val large = snapshot.copy(streams = (1..26000).map { item.copy(num=it, streamId=it) })
        val page = large.firstPage()
        assertEquals(96,page.streams.size)
        assertEquals(96,page.streams.last().streamId)
        assertEquals(26000,large.streams.size)
        val bytes = snapshot.encode(key)
        val actual = CatalogSnapshot.decode(bytes,key,1000L)!!
        assertEquals(snapshot.categories,actual.categories)
        assertEquals(item.copy(directSource=""),actual.streams.single())
        assertNull(CatalogSnapshot.decode(bytes,key,100_000_000L))
        assertNull(CatalogSnapshot.decode(bytes,ByteArray(32),1000L))
        bytes[20] = (bytes[20] + 1).toByte()
        assertNull(CatalogSnapshot.decode(bytes,key,1000L))
    }
    @Test fun fillIsIndependentOfPrerollAndReactsToLoss() {
        val b = LiveReserve(30000,15000,10000)
        assertFalse(b.ready(549,false,1000))
        assertTrue(b.ready(550,false,1000))
        assertTrue(b.load(20000,8000))
        assertFalse(b.load(30000,9000))
        assertFalse(b.load(29990,9000))
        assertTrue(b.load(27999,8000))
        assertEquals(LiveReserve.Phase.RECOVER,b.phase)
        assertFalse(b.load(20000,10000))
        assertFalse(b.ready(550,true,1000))
        assertTrue(b.ready(1800,true,1000))
        b.reset()
        assertTrue(b.ready(550,false,1000))
    }
    @Test fun p4UsesCalibratedBufferWhileRespectingTheBudget() {
        val b = LiveReserve(30000,15000,10000)
        b.configure(1500,3000,30000)
        assertFalse(b.ready(1499,false,100))
        assertTrue(b.ready(1500,false,100))
        assertFalse(b.ready(2999,true,100))
        assertTrue(b.ready(3000,true,100))
        assertFalse(b.load(30000,9000))
        assertTrue(b.load(27600,9000))
        assertFalse(b.load(13000,10000))
    }

    @Test fun cadencePreservesResolutionAndAvoidsUnsupportedModes() {
        val modes = listOf(24f,25f,50f,59.94f,60f)
        assertEquals(50f,bestRate(50f,59.94f,modes))
        assertEquals(50f,bestRate(25f,50f,modes))
        assertEquals(59.94f,bestRate(29.97f,59.94f,modes))
        assertNull(bestRate(120f,60f,modes))
        assertEquals(120f,bestRate(120f,60f,modes+120f))
        assertNull(bestRate(Float.NaN,60f,modes))
    }
}
